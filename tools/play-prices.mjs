#!/usr/bin/env node
/**
 * node android/tools/play-prices.mjs [--set]
 *
 * Puts Pro's regional price (apps/app/src/lib/regional-prices.ts: one price, the same countries as on the site and in
 * the App Store) on both base plans in Google Play. Google itself turns the dollar price into each country's currency,
 * with its tax and its usual endings. Every other country keeps the price it has. Without --set it only shows what it
 * would change; with it, the subscription is read back afterwards and compared.
 * The key is HUMANOME_PLAY_KEY in apps/app/.env, the server's own.
 */
import { createSign } from "node:crypto";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { APP } from "../../ios/tools/site-modules.mjs";

const { REGION_TIERS, regionTierOfCountry } = await import(join(APP, "src/lib/regional-prices.ts"));
const { yearlyCentsOf } = await import(join(APP, "src/lib/pro.ts")).catch(() => ({}));
const MONTH = REGION_TIERS[0].monthlyCents;
/** A year is ten months (src/lib/pro.ts), ending in .99 as every store price does. */
const CENTS = { monthly: MONTH, yearly: yearlyCentsOf?.(MONTH) ?? Math.round((MONTH * 10) / 100) * 100 - 1 };
const BASE = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/co.humanome.app";

const raw = readFileSync(join(APP, ".env"), "utf8").match(/^HUMANOME_PLAY_KEY="?([^"\n]+)/m)?.[1];
if (!raw) throw new Error("no HUMANOME_PLAY_KEY in apps/app/.env");
const key = JSON.parse(Buffer.from(raw, "base64").toString("utf8"));
const now = Math.floor(Date.now() / 1000);
const part = (v) => Buffer.from(JSON.stringify(v)).toString("base64url");
const claim = `${part({ alg: "RS256", typ: "JWT" })}.${part({ iss: key.client_email, scope: "https://www.googleapis.com/auth/androidpublisher", aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 600 })}`;
const pass = await (await fetch("https://oauth2.googleapis.com/token", { method: "POST", body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${claim}.${createSign("RSA-SHA256").update(claim).sign(key.private_key, "base64url")}` }) })).json();

async function google(method, path, body) {
  const res = await fetch(BASE + path, { method, headers: { Authorization: `Bearer ${pass.access_token}`, "Content-Type": "application/json" }, body: body && JSON.stringify(body), signal: AbortSignal.timeout(40000) });
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${path}: ${res.status} ${text.slice(0, 1200)}`);
  return JSON.parse(text);
}
const amount = (m) => Number((Number(m.units ?? 0) + (m.nanos ?? 0) / 1e9).toFixed(2));
const shown = (m) => `${m.currencyCode} ${amount(m)}`;

const before = await google("GET", "/subscriptions/pro");
const want = {};
let version;
for (const [plan, cents] of Object.entries(CENTS)) {
  const c = await google("POST", "/pricing:convertRegionPrices", { price: { currencyCode: "USD", units: String(Math.floor(cents / 100)), nanos: (cents % 100) * 1e7 } });
  want[plan] = c.convertedRegionPrices;
  version = c.regionVersion.version;
}

let changed = 0;
const lines = {};
for (const plan of before.basePlans) {
  if (!want[plan.basePlanId]) continue;
  for (const r of plan.regionalConfigs) {
    if (!regionTierOfCountry(r.regionCode)) continue;
    const price = want[plan.basePlanId][r.regionCode]?.price;
    if (!price) { console.log("Google has no price for", r.regionCode); continue; }
    (lines[r.regionCode] ??= {})[plan.basePlanId] = `${shown(r.price)} -> ${shown(price)}`;
    if (shown(r.price) !== shown(price)) { r.price = price; changed++; }
  }
}
for (const [code, l] of Object.entries(lines)) console.log(code, "| month", l.monthly, "| year", l.yearly);
console.log(`${Object.keys(lines).length} countries, ${changed} prices to change, region version ${version}`);
if (!process.argv.includes("--set") || !changed) process.exit(0);

await google("PATCH", `/subscriptions/pro?updateMask=basePlans&regionsVersion.version=${encodeURIComponent(version)}`, before);
const after = await google("GET", "/subscriptions/pro");
let wrong = 0;
for (const plan of after.basePlans) for (const r of plan.regionalConfigs) {
  const should = regionTierOfCountry(r.regionCode) ? want[plan.basePlanId]?.[r.regionCode]?.price : before.basePlans.find((p) => p.basePlanId === plan.basePlanId).regionalConfigs.find((x) => x.regionCode === r.regionCode).price;
  if (!should || shown(should) !== shown(r.price)) { wrong++; console.log("NOT as set:", plan.basePlanId, r.regionCode, shown(r.price)); }
}
console.log("read back:", after.basePlans.map((p) => `${p.basePlanId} ${p.state} ${p.regionalConfigs.length} regions, US ${shown(p.regionalConfigs.find((r) => r.regionCode === "US").price)}`).join("; "), `| ${wrong} not as set`);
