/**
 * The app's 3D body: the iPhone app's geometry (ios/Generated/Models/*.hmn, made from the site's own models by
 * ios/tools/export-geometry.mjs) packed for one draw call per layer, and thinned where no eye can see it, because Android
 * phones range far below the iPhone's graphics.
 *
 * FORMAT (little endian)
 *   "HMB1", uint32 header length, header JSON (utf8, padded to 4), then the two streams.
 *   header = { system, lo: [3], hi: [3], v: vertices, n: indices, vo, io: offsets from the end of the header,
 *              parts: [{ i: index in atlas.json, c: colour, b: [lo, hi] metres, f: first index, n: index count, e?: 1 sheet }] }
 *   vertex, 12 bytes: position uint16 x3 (quantised to lo..hi) | part uint16 | normal int8 x3 + pad
 *   index: uint32
 *
 * Run: node android/tools/export-body.mjs [assets dir]
 */
import { createRequire } from "node:module";
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, "../..");
const require = createRequire(join(root, "apps/app/package.json"));
const { MeshoptSimplifier, MeshoptEncoder } = await import(pathToFileURL(require.resolve("meshoptimizer")).href);
await MeshoptSimplifier.ready;
await MeshoptEncoder.ready;

const out = resolve(process.argv[2] ?? join(here, "../app/src/main/assets"));
mkdirSync(join(out, "models"), { recursive: true });
const atlas = JSON.parse(readFileSync(join(root, "ios/Generated/Data/atlas.json"), "utf8"));
const indexOf = new Map(atlas.parts.map((p, i) => [p.k, i]));
/** How far a thinned surface may lie from the full one, in metres: a fifth of a millimetre on a body of 1.7 m. */
const ERROR = 0.0002;

let before = 0, after = 0;
for (const system of ["skeleton", "organs", "muscular", "cardiovascular", "nervous", "skin"]) {
  const data = readFileSync(join(root, `ios/Generated/Models/${system}.hmn`));
  const length = data.readUInt32LE(4);
  const head = JSON.parse(data.subarray(8, 8 + length).toString("utf8"));
  const base = 8 + length;
  const lo = [0, 1, 2].map((a) => Math.min(...head.parts.map((p) => p.b[a])));
  const hi = [0, 1, 2].map((a) => Math.max(...head.parts.map((p) => p.b[a + 3])));
  const vertices = [], indices = [], parts = [];
  let v0 = 0, f = 0;
  for (const p of head.parts) {
    const i = indexOf.get(p.k);
    if (i === undefined) throw new Error(`no part ${p.k}`);
    const at = base + p.o, nat = at + ((p.v * 6 + 3) & ~3), iat = nat + p.v * 4;
    const pos = new Float32Array(p.v * 3);
    for (let v = 0; v < p.v; v++) for (let a = 0; a < 3; a++) pos[v * 3 + a] = p.b[a] + (data.readUInt16LE(at + v * 6 + a * 2) * (p.b[a + 3] - p.b[a])) / 65535;
    const idx = new Uint32Array(p.n);
    for (let k = 0; k < p.n; k++) idx[k] = p.w === 2 ? data.readUInt16LE(iat + k * 2) : data.readUInt32LE(iat + k * 4);
    const [thin] = MeshoptSimplifier.simplify(idx, pos, 3, Math.max(36, Math.floor(p.n * 0.3 / 3) * 3), ERROR, ["ErrorAbsolute"]);
    const use = thin.length ? thin : idx;
    before += p.n / 3;
    after += use.length / 3;
    // Only the vertices still used, in the order the triangles use them.
    const [remap, unique] = MeshoptEncoder.reorderMesh(use, true, true);
    const buf = Buffer.alloc(unique * 12);
    for (let v = 0; v < p.v; v++) {
      const to = remap[v];
      if (to === undefined || to === 0xffffffff) continue;
      for (let a = 0; a < 3; a++) buf.writeUInt16LE(Math.max(0, Math.min(65535, Math.round(((pos[v * 3 + a] - lo[a]) / (hi[a] - lo[a])) * 65535))), to * 12 + a * 2);
      buf.writeUInt16LE(i, to * 12 + 6);
      for (let a = 0; a < 3; a++) buf.writeInt8(data.readInt8(nat + v * 4 + a), to * 12 + 8 + a);
    }
    vertices.push(buf);
    const ib = Buffer.alloc(use.length * 4);
    for (let k = 0; k < use.length; k++) ib.writeUInt32LE(use[k] + v0, k * 4);
    indices.push(ib);
    parts.push({ i, c: p.c, b: p.b, f, n: use.length, ...(p.e ? { e: 1 } : {}) });
    v0 += unique;
    f += use.length;
  }
  const vb = Buffer.concat(vertices), ib = Buffer.concat(indices);
  let json = JSON.stringify({ system, lo, hi, v: v0, n: f, vo: 0, io: vb.length, parts });
  while (Buffer.byteLength(json) % 4) json += " ";
  const top = Buffer.alloc(8);
  top.write("HMB1");
  top.writeUInt32LE(Buffer.byteLength(json), 4);
  const file = Buffer.concat([top, Buffer.from(json), vb, ib]);
  writeFileSync(join(out, `models/${system}.hmb`), file);
  console.log(system, parts.length, "parts", v0, "vertices", f / 3, "triangles", (file.length / 1e6).toFixed(1), "MB");
}
copyFileSync(join(root, "ios/Generated/Data/atlas.json"), join(out, "atlas.json"));
console.log("triangles", before, "to", after);
