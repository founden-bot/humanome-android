/**
 * The app's icons as Android drawables, from the site's own icon set (lucide), and the launcher icon from the brand mark.
 * Run: node android/tools/icons.mjs
 */
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, "../..");
const res = join(here, "../app/src/main/res");
const wanted = {
  search: "search", layers: "layers", close: "x", home: "maximize-2", eye: "eye", eye_off: "eye-off", send: "arrow-up", down: "chevron-down",
  up: "chevron-up", right: "chevron-right", back: "arrow-left", check: "check", ok: "circle-check", wrong: "circle-x", body: "person-standing",
  practice: "square-check-big", library: "library", you: "circle-user-round", focus: "scan-search", go: "arrow-right",
};
const n = (v) => Number(v);
const shape = ([tag, a]) => {
  if (tag === "path") return a.d;
  if (tag === "circle") return `M${n(a.cx) - n(a.r)},${a.cy}a${a.r},${a.r} 0 1,0 ${2 * n(a.r)},0a${a.r},${a.r} 0 1,0 ${-2 * n(a.r)},0`;
  if (tag === "line") return `M${a.x1},${a.y1}L${a.x2},${a.y2}`;
  if (tag === "polyline") return "M" + a.points.trim().split(/\s+/).join("L");
  if (tag === "rect") {
    const [x, y, w, h, r] = [n(a.x ?? 0), n(a.y ?? 0), n(a.width), n(a.height), n(a.rx ?? 0)];
    return `M${x + r},${y}h${w - 2 * r}a${r},${r} 0 0,1 ${r},${r}v${h - 2 * r}a${r},${r} 0 0,1 ${-r},${r}h${-(w - 2 * r)}a${r},${r} 0 0,1 ${-r},${-r}v${-(h - 2 * r)}a${r},${r} 0 0,1 ${r},${-r}z`;
  }
  throw new Error(tag);
};
for (const d of ["drawable", "mipmap-anydpi-v26", "values"]) mkdirSync(join(res, d), { recursive: true });
for (const [name, icon] of Object.entries(wanted)) {
  const src = readFileSync(join(root, `apps/app/node_modules/lucide-react/dist/esm/icons/${icon}.js`), "utf8");
  const list = src.match(/createLucideIcon\("[^"]+", (\[[\s\S]*\])\);/)[1];
  const nodes = Function(`return ${list}`)();
  const paths = nodes.map((x) => `    <path android:pathData="${shape(x)}" android:strokeColor="#000000" android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />`);
  writeFileSync(join(res, `drawable/ic_${name}.xml`),
    `<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n${paths.join("\n")}\n</vector>\n`);
}

// The launcher icon: the brand's hexagon (apps/app/public/brand/icon.svg) on its own colour at 10%, as on iPhone. The
// 128-unit mark is laid over the middle 72 of the icon's 108 dp, which every launcher shape shows.
const mark = readFileSync(join(root, "apps/app/public/brand/icon.svg"), "utf8");
const [, points, fill, width] = mark.match(/<polygon points="([^"]+)" fill="(#\w+)"[^>]*stroke-width="([\d.]+)"/);
const d = "M" + points.trim().split(/\s+/).join("L") + "Z";
const layer = (color) => `<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateX="18" android:translateY="18" android:scaleX="0.5625" android:scaleY="0.5625">
        <path android:pathData="${d}" android:fillColor="${color}" android:strokeColor="${color}" android:strokeWidth="${width}" android:strokeLineJoin="round" />
    </group>
</vector>
`;
writeFileSync(join(res, "drawable/launcher_mark.xml"), layer(fill));
writeFileSync(join(res, "drawable/launcher_mono.xml"), layer("#000000"));
writeFileSync(join(res, "values/launcher.xml"), `<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="launcher_ground">#FCEBED</color>\n</resources>\n`);
writeFileSync(join(res, "mipmap-anydpi-v26/ic_launcher.xml"), `<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/launcher_ground" />
    <foreground android:drawable="@drawable/launcher_mark" />
    <monochrome android:drawable="@drawable/launcher_mono" />
</adaptive-icon>
`);
console.log(Object.keys(wanted).length, "icons");
