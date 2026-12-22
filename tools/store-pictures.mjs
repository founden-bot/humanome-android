/**
 * The Google Play pictures: the app's own screens (taken by WalkTest on Android's own emulators) under one line each, in
 * 9:16 for phones and 16:9 for tablets, which Play takes and can feature; and the 512 px store icon.
 * Usage: node store-pictures.mjs <folder of screens> <phone|tablet|icon> <out folder>
 */
import { createRequire } from "node:module";
import { existsSync, mkdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { APP } from "../../ios/tools/site-modules.mjs";
const sharp = createRequire(join(APP, "package.json"))("sharp");
const [dir, kind, out] = process.argv.slice(2);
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
const n = (x) => x.toLocaleString("en-US");
const wide = kind === "tablet";
const [W, H] = wide ? [2560, 1440] : [1080, 1920];
// What each picture shows, said once above it. Counts come from the app's own data.
const SHOTS = [
  ["store-body", "The human body in 3D", `${n(atlas.parts.length)} named parts to turn, zoom and take apart`],
  ["answer", "Ask, and see the answer", "The organs it talks about light up"],
  ["store-muscles", "Every system, layer by layer", "Muscles, bones, vessels, nerves and organs"],
  ["quiz", "Practice on the body", `${atlas.sets.length} quizzes for the lab practical`],
  ["store-nerves", "Down to single nerves", "Every part has a name you can look up", true],
  ["femur", "Know what you're looking at", "What it is, what it does, what it belongs to"],
  ["condition-body", "See a condition on the body", "The organs it affects light up"],
];
const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;");
const FONT = "-apple-system, Helvetica Neue, Helvetica";
const top = wide ? 250 : 290;
const w = Math.round(W * (wide ? 0.72 : 0.84));
const r = wide ? 36 : 64, b = wide ? 9 : 8;
let k = 0;
for (const [name, title, line, dark] of SHOTS) {
  const file = join(dir, `${name}.png`);
  if (!existsSync(file)) { console.log("missing", name); continue; }
  const shot = await sharp(file).resize({ width: w }).toBuffer({ resolveWithObject: true });
  const h = Math.min(shot.info.height, H - top);
  const mask = Buffer.from(`<svg width="${w}" height="${h}"><path d="M0 ${r}A${r} ${r} 0 0 1 ${r} 0H${w - r}A${r} ${r} 0 0 1 ${w} ${r}V${h}H0Z" fill="#fff"/></svg>`);
  const screen = await sharp(shot.data).extract({ left: 0, top: 0, width: w, height: h }).composite([{ input: mask, blend: "dest-in" }]).png().toBuffer();
  const x = Math.round((W - w) / 2);
  const base = `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}"><rect width="${W}" height="${H}" fill="${dark ? "#05070B" : "#FFFFFF"}"/>
    <text x="${W / 2}" y="${top * 0.5}" font-family="${FONT}" font-weight="600" font-size="${wide ? 88 : 72}" letter-spacing="-1.5" fill="${dark ? "#FFFFFF" : "#14181F"}" text-anchor="middle">${esc(title)}</text>
    <text x="${W / 2}" y="${top * 0.76}" font-family="${FONT}" font-size="${wide ? 44 : 38}" fill="${dark ? "#A3ACBC" : "#566072"}" text-anchor="middle">${esc(line)}</text>
    <path d="M${x - b} ${H}V${top + r}A${r + b} ${r + b} 0 0 1 ${x + r} ${top - b}H${x + w - r}A${r + b} ${r + b} 0 0 1 ${x + w + b} ${top + r}V${H}Z" fill="${dark ? "#2A3040" : "#D5DAE3"}"/></svg>`;
  k += 1;
  await sharp(Buffer.from(base)).composite([{ input: screen, left: x, top }]).flatten({ background: "#FFFFFF" }).removeAlpha().png().toFile(join(out, `${k}-${name}.png`));
}
console.log(kind, k, "pictures", `${W}x${H}`);
