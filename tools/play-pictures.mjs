#!/usr/bin/env node
/**
 * node android/tools/play-pictures.mjs <folder> [--keep]
 *
 * Puts the store pictures of each language at Google Play: <folder>/<store language>/phone/*.png and .../tablet/*.png
 * (store-pictures.mjs makes them), in the order of their names. They replace what that language had. Without --keep it
 * only shows what Google holds and what would go up.
 */
import { readFileSync, readdirSync, existsSync } from "node:fs";
import { join } from "node:path";
import { NAME, google } from "./play.mjs";

const dir = process.argv[2], keep = process.argv.includes("--keep");
const KINDS = { phoneScreenshots: "phone", sevenInchScreenshots: "tablet", tenInchScreenshots: "tablet" };
const edit = await google("POST", "/edits", {});
const at = `/edits/${edit.id}`;
let done = false;
try {
  // What the Console still lacks refuses every edit: better known before the pictures go up.
  if (keep) await google("POST", `${at}:validate`);
  // The languages side by side; within one, in order, since Google shows them in the order they came.
  await Promise.all(readdirSync(dir).filter((l) => existsSync(join(dir, l, "phone"))).map(async (language) => {
    for (const [type, kind] of Object.entries(KINDS)) {
      const files = readdirSync(join(dir, language, kind)).filter((f) => f.endsWith(".png")).sort();
      const have = (await google("GET", `${at}/listings/${language}/${type}`)).images ?? [];
      if (keep) {
        await google("DELETE", `${at}/listings/${language}/${type}`);
        for (const f of files) await google("POST", `https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/${NAME}${at}/listings/${language}/${type}?uploadType=media`, readFileSync(join(dir, language, kind, f)), "image/png");
      }
      console.log(language, type, "had", have.length, keep ? "now" : "would get", files.length);
    }
  }));
  if (keep) { await google("POST", `${at}:validate`); await google("POST", `${at}:commit`); done = true; console.log("kept"); }
} finally {
  if (!done) await google("DELETE", at).catch(() => {});
}
