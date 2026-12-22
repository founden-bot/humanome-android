/**
 * The Google Play pictures: the app's own screens (taken by WalkTest on Android's own emulators) under one line each, in
 * 9:16 for phones and 16:9 for tablets, which Play takes and can feature; and the 512 px store icon.
 * Usage: node store-pictures.mjs <folder of screens> <phone|tablet|icon> <out folder> [<language> [<name,name>]]
 */
import { createRequire } from "node:module";
import { existsSync, mkdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { APP } from "../../ios/tools/site-modules.mjs";
import { captions, fitting } from "../../ios/store/captions.mjs";
const sharp = createRequire(join(APP, "package.json"))("sharp");
const [dir, kind, out, language = "en", only] = process.argv.slice(2);
mkdirSync(out, { recursive: true });
if (kind === "icon") {
  // Square and opaque: Google Play rounds the corners itself.
  const mark = readFileSync(join(APP, "public/brand/icon.svg"), "utf8").match(/<polygon[^>]+>/)[0];
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 128 128"><rect width="128" height="128" fill="#FFFFFF"/><rect width="128" height="128" fill="#E23B4E" fill-opacity="0.1"/>${mark}</svg>`;
  await sharp(Buffer.from(svg)).resize(512, 512).png().toFile(join(out, "icon.png"));
  console.log("icon 512x512");
  process.exit(0);
}
const atlas = JSON.parse(readFileSync(new URL("../../ios/Generated/Data/atlas.json", import.meta.url)));
const wide = kind === "tablet";
const [W, H] = wide ? [2560, 1440] : [1080, 1920];
// What each picture shows, said once above it, in its language. Counts come from the app's own data.
const said = captions(language, atlas);
const SHOTS = [["store-body"], ["answer"], ["store-muscles"], ["quiz"], ["store-nerves", true], ["femur"], ["condition-body"]]
  .map(([name, dark], i) => [name, ...said[i], dark]);
const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;");
const FONT = "-apple-system, Helvetica Neue, Helvetica";
const top = wide ? 250 : 290;
const w = Math.round(W * (wide ? 0.72 : 0.84));
const r = wide ? 36 : 64, b = wide ? 9 : 8;
const big = await fitting(sharp, SHOTS.map((x) => x[1]), FONT, 600, wide ? 88 : 72, W * 0.9);
const small = await fitting(sharp, SHOTS.map((x) => x[2]), FONT, 400, wide ? 44 : 38, W * 0.9);
let k = 0;
for (const [name, title, line, dark] of SHOTS) {
  const file = join(dir, `${name}.png`);
  k += 1;
  if (only && !only.split(",").includes(name)) continue;
  if (!existsSync(file)) { console.log("missing", name); continue; }
  const shot = await sharp(file).resize({ width: w }).toBuffer({ resolveWithObject: true });
  const h = Math.min(shot.info.height, H - top);
  const mask = Buffer.from(`<svg width="${w}" height="${h}"><path d="M0 ${r}A${r} ${r} 0 0 1 ${r} 0H${w - r}A${r} ${r} 0 0 1 ${w} ${r}V${h}H0Z" fill="#fff"/></svg>`);
  const screen = await sharp(shot.data).extract({ left: 0, top: 0, width: w, height: h }).composite([{ input: mask, blend: "dest-in" }]).png().toBuffer();
  const x = Math.round((W - w) / 2);
  const base = `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}"><rect width="${W}" height="${H}" fill="${dark ? "#05070B" : "#FFFFFF"}"/>
    <text x="${W / 2}" y="${top * 0.5}" font-family="${FONT}" font-weight="600" font-size="${big}" letter-spacing="-1.5" fill="${dark ? "#FFFFFF" : "#14181F"}" text-anchor="middle">${esc(title)}</text>
    <text x="${W / 2}" y="${top * 0.76}" font-family="${FONT}" font-size="${small}" fill="${dark ? "#A3ACBC" : "#566072"}" text-anchor="middle">${esc(line)}</text>
    <path d="M${x - b} ${H}V${top + r}A${r + b} ${r + b} 0 0 1 ${x + r} ${top - b}H${x + w - r}A${r + b} ${r + b} 0 0 1 ${x + w + b} ${top + r}V${H}Z" fill="${dark ? "#2A3040" : "#D5DAE3"}"/></svg>`;
  await sharp(Buffer.from(base)).composite([{ input: screen, left: x, top }]).flatten({ background: "#FFFFFF" }).removeAlpha().png().toFile(join(out, `${k}-${name}.png`));
}
console.log(kind, k, "pictures", `${W}x${H}`);
