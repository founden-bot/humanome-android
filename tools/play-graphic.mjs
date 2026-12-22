#!/usr/bin/env node
/**
 * node android/tools/play-graphic.mjs <tablet body screen> <folder>
 *
 * The wide picture above the Google Play page (1024x500), once per store language, as <folder>/<store language>/graphic.png:
 * the mark, the name and the first line of that language's store pictures (ios/store/captions.json) beside the body cut
 * from a tablet's screen, from the skull to the ribs. play-pictures.mjs puts them at Google.
 */
import { createRequire } from "node:module";
import { mkdirSync, readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { join } from "node:path";
import { chromium } from "/Users/yuma/.founden-tools/node_modules/playwright/index.mjs";

const ROOT = fileURLToPath(new URL("../../", import.meta.url)), APP = join(ROOT, "apps/app/");
const sharp = createRequire(join(APP, "package.json"))("sharp");
const [screen, out] = process.argv.slice(2);
const LANGUAGES = { "en-US": "en", "es-419": "es", "es-ES": "es", "pt-BR": "pt", "de-DE": "de", "fr-FR": "fr", "it-IT": "it", "nl-NL": "nl" };
const words = JSON.parse(readFileSync(join(ROOT, "ios/store/captions.json"), "utf8"));
const mark = readFileSync(join(APP, "public/brand/icon.svg"), "utf8").match(/<polygon[^>]+>/)[0];
const font = readFileSync(join(APP, "src/app/font-files/space-grotesk-latin-var.woff2")).toString("base64");

const { width: W, height: H } = await sharp(screen).metadata();
const box = { left: Math.round(W * 0.178), top: Math.round(H * 0.14), width: Math.round(W * 0.402), height: Math.round(H * 0.66) };
const body = await sharp(screen).extract(box).png().toBuffer();
const [r, g, b] = await sharp(body).extract({ left: 2, top: 60, width: 1, height: 1 }).removeAlpha().raw().toBuffer();

const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1024, height: 500 } });
for (const [store, language] of Object.entries(LANGUAGES)) {
  await page.setContent(`<style>@font-face{font-family:SG;src:url(data:font/woff2;base64,${font});font-weight:300 700}*{margin:0}
    body{width:1024px;height:500px;background:rgb(${r},${g},${b});position:relative;overflow:hidden;font-family:SG}
    img{position:absolute;right:8px;top:0;height:500px}.t{position:absolute;left:64px;top:0;height:500px;display:flex;flex-direction:column;justify-content:center;white-space:nowrap}
    h1{font-size:78px;font-weight:700;letter-spacing:-2.5px;color:#14181F;margin-top:20px}p{font-size:31px;font-weight:500;color:#566072;margin-top:8px;letter-spacing:-.4px}</style>
    <img src="data:image/png;base64,${body.toString("base64")}"><div class=t><svg width="84" height="90" viewBox="24 18 80 92">${mark}</svg><h1>Humanome</h1><p>${words[language][0][0]}</p></div>`);
  await page.evaluate(() => document.fonts.ready);
  const wide = await page.evaluate(() => document.querySelector("p").getBoundingClientRect().right);
  mkdirSync(join(out, store), { recursive: true });
  await sharp(await page.screenshot()).removeAlpha().png().toFile(join(out, store, "graphic.png"));
  console.log(store, words[language][0][0], "ends at", Math.round(wide));
}
await browser.close();
