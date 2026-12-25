/**
 * The Play Developer API for co.humanome.app, or for the app PLAY_APP names (co.humanome.pose). The key is HUMANOME_PLAY_KEY in apps/app/.env, the server's own: a service
 * account of this app alone.
 */
import { createSign } from "node:crypto";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { APP } from "../../ios/tools/site-modules.mjs";

export const NAME = process.env.PLAY_APP ?? "co.humanome.app";
const BASE = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${NAME}`;

const raw = readFileSync(join(APP, ".env"), "utf8").match(/^HUMANOME_PLAY_KEY="?([^"\n]+)/m)?.[1];
if (!raw) throw new Error("no HUMANOME_PLAY_KEY in apps/app/.env");
const key = JSON.parse(Buffer.from(raw, "base64").toString("utf8"));
const now = Math.floor(Date.now() / 1000);
const part = (v) => Buffer.from(JSON.stringify(v)).toString("base64url");
const claim = `${part({ alg: "RS256", typ: "JWT" })}.${part({ iss: key.client_email, scope: "https://www.googleapis.com/auth/androidpublisher", aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 600 })}`;
const pass = await (await fetch("https://oauth2.googleapis.com/token", { method: "POST", body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${claim}.${createSign("RSA-SHA256").update(claim).sign(key.private_key, "base64url")}` }) })).json();

/** One call of the Play Developer API for this app. `path` starts with "/", or is a whole address (uploads). */
export async function google(method, path, body, type = "application/json") {
  const res = await fetch(path.startsWith("https:") ? path : BASE + path, { method, headers: { Authorization: `Bearer ${pass.access_token}`, "Content-Type": type }, body: Buffer.isBuffer(body) ? body : body && JSON.stringify(body), signal: AbortSignal.timeout(Buffer.isBuffer(body) ? 300000 : 40000) });
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${path}: ${res.status} ${text.slice(0, 1200)}`);
  return text.trim() ? JSON.parse(text) : null;
}
