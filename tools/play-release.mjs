#!/usr/bin/env node
/**
 * node android/tools/play-release.mjs [<signed.aab> <version> [--send | --draft]]
 *
 * Without arguments: what Google Play holds on every track. With a signed bundle: puts it in the production track with
 * the "What's New" texts of android/store/<version>.json (else ios/store/<version>.json) and the store texts of android/store/listing, all in one edit that
 * Google checks. --send commits it, and then it goes to Google's review by itself; Google takes that only once the app
 * has been published. Until then --draft leaves it as the draft release that somebody rolls out in the Play Console.
 */
import { createHash } from "node:crypto";
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { NAME, google } from "./play.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const [file, version] = process.argv.slice(2).filter((a) => !a.startsWith("--"));
const draft = process.argv.includes("--draft");
const keep = draft || process.argv.includes("--send");
const edit = await google("POST", "/edits", {});
const at = `/edits/${edit.id}`;
const show = async () => {
  for (const t of (await google("GET", `${at}/tracks`)).tracks ?? [])
    for (const r of t.releases ?? []) console.log(t.track, "|", r.name ?? "", "|", r.status, "| versions", (r.versionCodes ?? []).join(","));
};
try {
  await show();
  if (!file) process.exitCode = 0;
  else {
    const bytes = readFileSync(file);
    const b = await google("POST", `https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/${NAME}${at}/bundles?uploadType=media`, bytes, "application/octet-stream");
    const sha = createHash("sha256").update(bytes).digest("hex");
    if (b.sha256 !== sha) throw new Error(`Google read another file: ${b.sha256}, not ${sha}`);
    console.log("bundle", b.versionCode, sha);
    // The words of Android's own release where it has some, else the iPhone's.
    const mine = join(here, `../store/${version}.json`);
    const news = JSON.parse(readFileSync(existsSync(mine) ? mine : join(here, `../../ios/store/${version}.json`), "utf8"));
    const root = join(here, "../store/listing");
    const releaseNotes = [];
    for (const language of readdirSync(root).filter((l) => existsSync(join(root, l, "title.txt")))) {
      const text = (n) => readFileSync(join(root, language, `${n}.txt`), "utf8").trim();
      await google("PUT", `${at}/listings/${language}`, { language, title: text("title"), shortDescription: text("short_description"), fullDescription: text("full_description") });
      const own = news[language] ? language : { "es-419": "es-MX", "it-IT": "it" }[language] ?? (language.startsWith("en-") ? "en-US" : language);
      if (!news[own] || news[own].length > 500) throw new Error(`no usable news for ${language}`);
      releaseNotes.push({ language, text: news[own] });
    }
    await google("PUT", `${at}/tracks/production`, { track: "production", releases: [{ name: version, status: draft ? "draft" : "completed", versionCodes: [String(b.versionCode)], releaseNotes }] });
    await google("POST", `${at}:validate`);
    console.log("Google has no complaint about it");
    if (keep) { await google("POST", `${at}:commit`); console.log(draft ? "kept as the draft release" : "sent for review"); }
  }
} finally {
  if (!keep) await google("DELETE", at).catch(() => {});
}
