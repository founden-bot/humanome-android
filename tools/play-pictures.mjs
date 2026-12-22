#!/usr/bin/env node
/**
 * node android/tools/play-pictures.mjs <folder> [--keep]
 *
 * Puts the store pictures of each language at Google Play: <folder>/<store language>/phone/*.png and .../tablet/*.png
 * (store-pictures.mjs makes them), in the order of their names, and <folder>/<store language>/graphic.png
 * (play-graphic.mjs), the wide one above the page. They replace what that language had; a kind the folder lacks stays as it
 * is. Without --keep it only shows what Google holds and what would go up.
 */
import { readFileSync, readdirSync, existsSync } from "node:fs";
import { join } from "node:path";
import { NAME, google } from "./play.mjs";

const dir = process.argv[2], keep = process.argv.includes("--keep");
/** The files of one kind for one language, in the order they are shown. */
const files = (language, kind) => {
  const at = join(dir, language, kind);
  if (kind.endsWith(".png")) return existsSync(at) ? [at] : [];
  return existsSync(at) ? readdirSync(at).filter((f) => f.endsWith(".png")).sort().map((f) => join(at, f)) : [];
};
const KINDS = { featureGraphic: "graphic.png", phoneScreenshots: "phone", sevenInchScreenshots: "tablet", tenInchScreenshots: "tablet" };
const edit = await google("POST", "/edits", {});
const at = `/edits/${edit.id}`;
let done = false;
try {
  // What the Console still lacks refuses every edit: better known before the pictures go up.
  if (keep) await google("POST", `${at}:validate`);
  // The languages side by side; within one, in order, since Google shows them in the order they came.
  await Promise.all(readdirSync(dir).filter((l) => Object.values(KINDS).some((k) => files(l, k).length)).map(async (language) => {
    for (const [type, kind] of Object.entries(KINDS)) {
      const now = files(language, kind);
      if (!now.length) continue;
      const have = (await google("GET", `${at}/listings/${language}/${type}`)).images ?? [];
      if (keep) {
        await google("DELETE", `${at}/listings/${language}/${type}`);
        for (const f of now) await google("POST", `https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/${NAME}${at}/listings/${language}/${type}?uploadType=media`, readFileSync(f), "image/png");
      }
      console.log(language, type, "had", have.length, keep ? "now" : "would get", now.length);
    }
  }));
  if (keep) { await google("POST", `${at}:validate`); await google("POST", `${at}:commit`); done = true; console.log("kept"); }
} finally {
  if (!done) await google("DELETE", at).catch(() => {});
}
