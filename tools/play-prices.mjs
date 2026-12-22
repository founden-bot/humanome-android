#!/usr/bin/env node
/**
 * node android/tools/play-prices.mjs [--set]
 *
 * Puts Pro's regional price (apps/app/src/lib/regional-prices.ts: one price, the same countries as on the site and in
 * the App Store) on both base plans in Google Play. Google itself turns the dollar price into each country's currency,
 * with its tax and its usual endings. The rates move daily: a price within 5% of today's stays as it is. Every other
 * country keeps the price it has. Without --set it only shows what it
 * would change; with it, the subscription is read back afterwards and compared.
 */
import { join } from "node:path";
import { APP } from "../../ios/tools/site-modules.mjs";
import { google } from "./play.mjs";

const { REGION_TIERS, regionTierOfCountry } = await import(join(APP, "src/lib/regional-prices.ts"));
const { yearlyCentsOf } = await import(join(APP, "src/lib/pro.ts")).catch(() => ({}));
const MONTH = REGION_TIERS[0].monthlyCents;
/** A year is ten months (src/lib/pro.ts), ending in .99 as every store price does. */
const CENTS = { monthly: MONTH, yearly: yearlyCentsOf?.(MONTH) ?? Math.round((MONTH * 10) / 100) * 100 - 1 };

const amount = (m) => Number((Number(m.units ?? 0) + (m.nanos ?? 0) / 1e9).toFixed(2));
const shown = (m) => `${m.currencyCode} ${amount(m)}`;

/** Whether a price is still today's, give or take the exchange rate. */
const holds = (is, should) => is.currencyCode === should.currencyCode && Math.abs(amount(is) - amount(should)) <= 0.05 * amount(should);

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
    if (!holds(r.price, price)) { r.price = price; changed++; }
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
  if (!should || !holds(r.price, should)) { wrong++; console.log("NOT as set:", plan.basePlanId, r.regionCode, shown(r.price)); }
}
console.log("read back:", after.basePlans.map((p) => `${p.basePlanId} ${p.state} ${p.regionalConfigs.length} regions, US ${shown(p.regionalConfigs.find((r) => r.regionCode === "US").price)}`).join("; "), `| ${wrong} not as set`);
