#!/usr/bin/env node
/**
 * node android/tools/play-texts.mjs [--keep]
 *
 * Puts the store texts of android/store/listing at Google Play, a language Google does not hold yet included. Without
 * --keep it only says which would change. A language without pictures of its own shows the American English ones.
 */
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { google } from "./play.mjs";

const root = fileURLToPath(new URL("../store/listing", import.meta.url)), keep = process.argv.includes("--keep");
const edit = await google("POST", "/edits", {});
const at = `/edits/${edit.id}`;
let done = false;
try {
  const held = Object.fromEntries(((await google("GET", `${at}/listings`)).listings ?? []).map((l) => [l.language, l]));
  let changed = 0;
  for (const language of readdirSync(root).filter((l) => existsSync(join(root, l, "title.txt")))) {
    const text = (n) => readFileSync(join(root, language, `${n}.txt`), "utf8").trim();
    const want = { title: text("title"), shortDescription: text("short_description"), fullDescription: text("full_description") };
    if (Object.entries(want).every(([k, v]) => held[language]?.[k] === v)) continue;
    changed++;
    console.log(language, held[language] ? "changes" : "is new");
    if (keep) await google("PUT", `${at}/listings/${language}`, { language, ...want });
  }
  if (!changed) console.log("Google holds these texts already");
  else if (keep) { await google("POST", `${at}:validate`); await google("POST", `${at}:commit`); done = true; console.log("kept"); }
} finally {
  if (!done) await google("DELETE", at).catch(() => {});
}
