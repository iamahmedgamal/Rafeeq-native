const es = require('/usr/lib/node_modules/tsx/node_modules/esbuild'); const fs = require('fs')
let src = fs.readFileSync('/tmp/AnimatedGlyphs.jsx', 'utf8').replace(/export const /g, 'const ').replace(/export function /g, 'function ')
src += '\nmodule.exports = { ANIMATED_SHAPES, AnimatedGlyph }'
const js = es.transformSync(src, { loader: 'jsx', jsxFactory: 'h', jsxFragment: 'Frag', format: 'cjs' }).code
const h = (type, props, ...children) => ({ type, props: props || {}, children: children.flat(Infinity) })
const m = { exports: {} }; new Function('h', 'Frag', 'module', 'exports', js)(h, 'Frag', m, m.exports)
const { ANIMATED_SHAPES, AnimatedGlyph } = m.exports
const out = {}
for (const shape of ANIMATED_SHAPES) {
  const prims = [], clips = [], defs = {}
  const num = v => v === undefined ? undefined : String(v)
  const walk = (n, inh, clip) => {
    if (n == null || n === false || n === true) return
    if (Array.isArray(n)) return n.forEach(c => walk(c, inh, clip))
    if (typeof n === 'string') return
    const { type, props, children } = n
    if (typeof type === 'function') return walk(type({ ...props, children }), inh, clip)
    if (type === 'Frag') return walk(children, inh, clip)
    if (type === 'clipPath') { const sub = []; const save = prims.length; walk(children, {}, null); defs[props.id] = prims.splice(save); return }
    const keys = ['fill', 'stroke', 'strokeWidth', 'strokeLinecap', 'strokeLinejoin', 'strokeOpacity', 'fillOpacity']
    const nx = { ...inh }; for (const k of keys) if (props[k] !== undefined) nx[k] = num(props[k])
    if (props.opacity !== undefined) nx.opacity = String((parseFloat(inh.opacity ?? 1)) * parseFloat(props.opacity))
    if (type === 'g') {
      let c = clip
      if (props.clipPath) { const id = /#([^)]+)/.exec(props.clipPath)[1]; clips.push(defs[id]); c = clips.length - 1 }
      return walk(children, nx, c)
    }
    const a = { ...nx }
    for (const [k, v] of Object.entries(props)) if (!['className', 'key', 'id', 'children', 'clipPath', 'opacity', 'transform'].includes(k) && v !== undefined) a[k] = num(v)
    if (props.opacity !== undefined) a.opacity = String(parseFloat(inh.opacity ?? 1) * parseFloat(props.opacity)); else if (inh.opacity) a.opacity = inh.opacity
    if (props.transform) a.transform = props.transform
    if (clip != null) a.clip = String(clip)
    prims.push({ t: type, ...a })
  }
  walk(AnimatedGlyph({ shape, fg: '@fg', accent: '@accent', still: true }), {}, null)
  // clips from defs are emitted as sub prim lists already (spliced)
  out[shape] = { prims, clips }
}
fs.writeFileSync('anim.json', JSON.stringify(out))
console.log(Object.keys(out).length, Object.values(out).reduce((a, v) => a + v.prims.length, 0), [...new Set(Object.values(out).flatMap(v => v.prims.map(p => p.t)))])
