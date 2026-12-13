export const MUSHAF_CACHE_NAME = 'rafeeq-mushaf-v12_1'
// Pinned to an exact commit of the open-license MushafDatabase repo (folder "SVG V1.01").
// Served from our own fork (iamahmedgamal) so upstream deletion can never break downloads;
// same commit hash, served free via jsDelivr with the raw GitHub URL as fallback.
export const MUSHAF_CDN_REF = 'ae5786ab08597f8123575dec4e774f1eca195e0f'
export const MUSHAF_FOLDER = 'SVG%20V1.01'
export const MUSHAF_CDN_BASE = `https://cdn.jsdelivr.net/gh/iamahmedgamal/MushafDatabase-Ligature-Based-SVG@${MUSHAF_CDN_REF}/${MUSHAF_FOLDER}`
// Fallback if jsDelivr is blocked or refuses a large repo
export const MUSHAF_RAW_BASE = `https://raw.githubusercontent.com/iamahmedgamal/MushafDatabase-Ligature-Based-SVG/${MUSHAF_CDN_REF}/${MUSHAF_FOLDER}`
export const MIN_SVG_BYTES = 400

// The page's shape, and the shape of the frame around it once cropMushafSvg has padded it. The reader sizes its
// frame from this instead of filling the screen height, so the page is never letterboxed inside a taller card.
export const MUSHAF_PAGE_SIZE = { w: 382.68, h: 547.09 }
export const MUSHAF_FRAME_ASPECT = (MUSHAF_PAGE_SIZE.w * (1 + 0.018 * 2)) / (MUSHAF_PAGE_SIZE.h * (1 + 0.015 * 2))

// Official Madinah Mushaf 604-page Juz starting pages
export const JUZ_START_PAGES = [
  1, 22, 42, 62, 82, 102, 121, 142, 162, 182,
  201, 222, 242, 262, 282, 302, 322, 342, 362, 382,
  402, 422, 442, 462, 482, 502, 522, 542, 562, 582
]

export const pad3 = n => String(n).padStart(3, '0')
export const mushafSvgUrl = p => `${MUSHAF_CDN_BASE}/${pad3(p)}.svg`
export const mushafSvgFallbackUrl = p => `${MUSHAF_RAW_BASE}/${pad3(p)}.svg`
export const mushafPngUrl = p => `https://cdn.islamic.network/quran/images/high-resolution/page${pad3(p)}.png`
export const mushafCacheKeyUrl = p => `${MUSHAF_CDN_BASE}/${pad3(p)}.svg?v=170`

// --- Madani Mushaf page images (PNG, quran.com-images / files.quran.app) ---
// The reference app (Quran for Android by Quran.com) downloads Madani page images from
// files.quran.app, edition madani_1441, widths 1024/1260/1280/1920, as one ZIP per edition+width.
// LIVE VERIFICATION 2026-12-09 — the reconstructed ZIP pattern FAILED and must NOT be
// hard-coded as the live path: HEAD/GET on
//   https://files.quran.app/hafs/madani/zips/madani_1441_{1024,1260,1280,1920}.zip
// and on madani_1440 / madani_1439 / madani_1421 at 1260 all returned **404** (BunnyCDN,
// origin 404). Single-page guesses under files.quran.app also 404, the ayahinfo DB guesses
// 404, cdn.islamic.network page images answer 403, and android.quran.com/images/.../001.png
// answers 200 with an HTML page, not a PNG (catch-all). So NO live PNG page URL is verified
// today: the PNG path below is written, probed once per session, and only used when a probe
// returns real PNG bytes (content-type image/png + PNG magic). Until then the SVG path below
// is the live one. To switch on a verified URL later, add its pattern to
// mushafPngPageCandidates() — one line — and the probe enables it by itself.
// Attribution (required by the quran.com-images licence note: link the data source in the
// app): MUSHAF_IMAGE_SOURCE — shown in the Mushaf settings and on the Sources page.
export const MUSHAF_PNG_EDITION = 'madani_1441'
export const MUSHAF_PNG_WIDTHS = [1024, 1260, 1280, 1920]
export const MUSHAF_PNG_DEFAULT_WIDTH = 1260
export const MUSHAF_IMAGE_SOURCE = {
  name: 'quran.com-images',
  url: 'https://github.com/quran/quran.com-images',
  text: 'صور صفحات مصحف المدينة (طبعة 1441هـ) من مشروع quran.com-images — مجمع الملك فهد لطباعة المصحف الشريف'
}
export function mushafPngWidth() {
  try {
    const w = typeof window !== 'undefined' ? window.innerWidth || 0 : 0
    if (w > 0 && w <= 480) return 1024
    if (w > 0 && w <= 900) return 1260
    if (w > 0 && w <= 1400) return 1280
    if (w > 1400) return 1920
  } catch {}
  return MUSHAF_PNG_DEFAULT_WIDTH
}
// Candidate per-page PNG URLs for the probe. The files.quran.app entries are the pattern the
// reference app's ZIP implies for single pages; none of them is verified live (see above),
// so the probe — not this list — decides whether any of them is ever used.
export function mushafPngPageCandidates(page, width = mushafPngWidth()) {
  const p = pad3(page)
  return [
    `https://files.quran.app/hafs/madani/madani_${MUSHAF_PNG_EDITION}/${width}/${p}.png`,
    `https://files.quran.app/hafs/madani/${width}/${p}.png`,
    `https://android.quran.com/images/${MUSHAF_PNG_EDITION}/${width}/${p}.png`
  ]
}
const PNG_MAGIC = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]
async function isRealPngResponse(res) {
  try {
    const ct = (res.headers.get('content-type') || '').toLowerCase()
    if (!ct.includes('image/png')) return null
    const buf = new Uint8Array(await res.clone().arrayBuffer().then(b => b.slice(0, 8)))
    if (buf.length < 8) return null
    for (let i = 0; i < 8; i++) if (buf[i] !== PNG_MAGIC[i]) return null
    return true
  } catch {
    return null
  }
}
// One probe per session: page 1 against every candidate, 5s cap. The result (a working URL
// template, or null) is cached, so a failed probe costs one request and never slows later pages.
let mushafPngProbe = null
export function probeMushafPng() {
  if (mushafPngProbe) return mushafPngProbe
  mushafPngProbe = (async () => {
    if (typeof fetch === 'undefined') return null
    const ctrl = new AbortController()
    const timer = setTimeout(() => { try { ctrl.abort() } catch {} }, 5000)
    try {
      for (const u of mushafPngPageCandidates(1)) {
        try {
          const res = await fetch(u, { signal: ctrl.signal })
          if (res.ok && (await isRealPngResponse(res))) return u.replace('/001.png', '/{page}.png')
        } catch {}
      }
      return null
    } catch {
      return null
    } finally {
      clearTimeout(timer)
    }
  })()
  return mushafPngProbe
}
export function mushafPngPageUrl(page, template, width = mushafPngWidth()) {
  if (!template) return null
  return template.replace('{page}', pad3(page)).replace('{width}', String(width))
}
export const mushafPngCacheKeyUrl = p => `https://files.quran.app/hafs/madani/${MUSHAF_PNG_EDITION}/${pad3(p)}.png`

// First page of each surah in the Madinah Mushaf (index 0 = surah 1)
export const SURAH_START_PAGES = [
  1, 2, 50, 77, 106, 128, 151, 177, 187, 208, 221, 235, 249, 255, 262, 267, 282, 293, 305, 312,
  322, 332, 342, 350, 359, 367, 377, 385, 396, 404, 411, 415, 418, 428, 434, 440, 446, 453, 458, 467,
  477, 483, 489, 496, 499, 502, 507, 511, 515, 518, 520, 523, 526, 528, 531, 534, 537, 542, 545, 549,
  551, 553, 554, 556, 558, 560, 562, 564, 566, 568, 570, 572, 574, 575, 577, 578, 580, 582, 583, 585,
  586, 587, 587, 589, 590, 591, 591, 592, 593, 594, 595, 595, 596, 596, 597, 597, 598, 598, 599, 599,
  600, 600, 601, 601, 601, 602, 602, 602, 603, 603, 603, 604, 604, 604
]
export const surahForPage = p => {
  let n = 1
  for (let i = 0; i < SURAH_START_PAGES.length; i++) if (SURAH_START_PAGES[i] <= p) n = i + 1
  return n
}
export const juzForPage = p => {
  let j = 1
  for (let i = 0; i < JUZ_START_PAGES.length; i++) if (JUZ_START_PAGES[i] <= p) j = i + 1
  return j
}
// The SVG words carry data-surah; the first one is the surah at the top of the page.
export const firstSurahInSvg = text => {
  const m = /data-surah="(\d+)"/.exec(text || '')
  const n = m ? Number(m[1]) : 0
  return n >= 1 && n <= 114 ? n : 0
}

// Where the calligraphy of a page actually sits, in viewBox units.
//
// Every path in this dataset is one "M x,y" followed by relative cubic segments and a close, so the box is the
// union of the move points and the curve control points. A cubic never leaves the hull of its control points, so
// this box is never smaller than the drawn page: a page moved until this box is centred can never lose a letter.
// Anything it does not understand (an arc, a transform) returns null, and the page is then left exactly as it was.
export function mushafInkBox(svgText) {
  if (typeof svgText !== 'string') return null
  const tags = svgText.match(/<path\b[^>]*\sd="[^"]*"/g)
  if (!tags || !tags.length) return null
  let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity
  const point = (x, y) => {
    if (!Number.isFinite(x) || !Number.isFinite(y)) return false
    if (x < minX) minX = x
    if (x > maxX) maxX = x
    if (y < minY) minY = y
    if (y > maxY) maxY = y
    return true
  }
  for (const tag of tags) {
    const d = /\sd="([^"]*)"/.exec(tag)[1]
    const tokens = d.match(/[A-Za-z]|-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?/g)
    if (!tokens) continue
    let i = 0, cx = 0, cy = 0, cmd = ''
    while (i < tokens.length) {
      const token = tokens[i]
      if (/^[A-Za-z]$/.test(token)) { cmd = token; i++; continue }
      if (cmd === 'M' || cmd === 'L') {
        const x = Number(tokens[i]), y = Number(tokens[i + 1])
        if (!point(x, y)) return null
        cx = x; cy = y; i += 2
        cmd = 'L'
      } else if (cmd === 'm' || cmd === 'l') {
        const x = cx + Number(tokens[i]), y = cy + Number(tokens[i + 1])
        if (!point(x, y)) return null
        cx = x; cy = y; i += 2
        cmd = 'l'
      } else if (cmd === 'c' || cmd === 'C') {
        const rel = cmd === 'c'
        const bx = rel ? cx : 0, by = rel ? cy : 0
        const x1 = bx + Number(tokens[i]), y1 = by + Number(tokens[i + 1])
        const x2 = bx + Number(tokens[i + 2]), y2 = by + Number(tokens[i + 3])
        const x3 = bx + Number(tokens[i + 4]), y3 = by + Number(tokens[i + 5])
        if (!point(x1, y1) || !point(x2, y2) || !point(x3, y3)) return null
        cx = x3; cy = y3; i += 6
      } else if (cmd === 'z' || cmd === 'Z') {
        cmd = ''
        i++
      } else {
        return null
      }
    }
  }
  if (!(maxX >= minX) || !(maxY >= minY)) return null
  return { x: minX, y: minY, w: maxX - minX, h: maxY - minY }
}

// The marker a page carries once its viewBox has been set, so a page read back from the cache is never framed
// twice and the frame never creeps.
// The Quran lines of a page. A page file holds three things besides the text: the surah name, the juz name
// («الجزء الأول» and friends) and the page number, each in its own named group. The lines decide where the page's
// text sits, and the three names come back inside the frame at the size the page prints them: Ahmed wants the
// printed frame back («ده اللي بيخلي الصفحة تبان مصحف مش صورة»), small and quiet in the margin, not redrawn.
export const MUSHAF_TEXT_GROUP = 'md-page-inner'

// The three printed names, in the order a page carries them: the surah across the top, the juz beside it, and the
// page number at the foot.
export const MUSHAF_ORNAMENT_GROUPS = [
  'md-non-quranic-header-surah-name',
  'md-non-quranic-header-juz-name',
  'md-non-quranic-page-number'
]

export function mushafTextColumnBox(svgText) {
  if (typeof svgText !== 'string') return null
  const at = svgText.indexOf(`id="${MUSHAF_TEXT_GROUP}"`)
  if (at < 0) return null
  // The line groups are the last thing in the file, so the rest of the document is exactly the Quran text.
  return mushafInkBox(svgText.slice(at))
}

// The drawn box of one named group, found by walking its own <g> to the matching close. A group that is not on this
// page (the opening pages carry their headers inside the text block) has no box, which is not an error.
export function mushafGroupBox(svgText, id) {
  if (typeof svgText !== 'string' || !id) return null
  const at = svgText.indexOf(`id="${id}"`)
  if (at < 0) return null
  const start = svgText.lastIndexOf('<g', at)
  if (start < 0) return null
  let i = start, depth = 0
  while (i < svgText.length) {
    const open = svgText.indexOf('<g', i)
    const close = svgText.indexOf('</g>', i)
    if (close < 0) return null
    if (open >= 0 && open < close) { depth++; i = open + 2 } else {
      depth--; i = close + 4
      if (depth === 0) return mushafInkBox(svgText.slice(start, i))
    }
  }
  return null
}

// The box the printed names occupy, or null when a page carries none of them.
export function mushafOrnamentBox(svgText) {
  let box = null
  for (const id of MUSHAF_ORNAMENT_GROUPS) {
    const part = mushafGroupBox(svgText, id)
    if (!part) continue
    if (!box) { box = { ...part }; continue }
    const x2 = Math.max(box.x + box.w, part.x + part.w)
    const y2 = Math.max(box.y + box.h, part.y + part.h)
    box = { x: Math.min(box.x, part.x), y: Math.min(box.y, part.y), w: x2 - Math.min(box.x, part.x), h: y2 - Math.min(box.y, part.y) }
  }
  return box
}

// Two boxes as one, or whichever exists.
export function mushafUnionBox(a, b) {
  if (!a) return b ? { ...b } : null
  if (!b) return { ...a }
  const x2 = Math.max(a.x + a.w, b.x + b.w)
  const y2 = Math.max(a.y + a.h, b.y + b.h)
  return { x: Math.min(a.x, b.x), y: Math.min(a.y, b.y), w: x2 - Math.min(a.x, b.x), h: y2 - Math.min(a.y, b.y) }
}

export const MUSHAF_FRAME_MARK = 'data-mushaf-frame'

// Frames the page: a hair of padding so nothing touches the edge, and the page moved until its own calligraphy is
// centred. The source pages are halves of a printed spread, so their text block sits about 23 units off centre, to
// the left on an odd page and to the right on an even one; a phone shows one page at a time, and a page that sits
// left of centre inside its own frame is exactly what «جايه على الشمال شويه» was. The frame keeps the page's size,
// so every page renders at the same scale.
export function cropMushafSvg(svgText) {
  if (typeof svgText !== 'string' || !svgText.includes('viewBox')) return svgText
  if (svgText.includes(MUSHAF_FRAME_MARK)) return svgText
  const framed = svgText.replace(/viewBox="([\d.\-]+)[\s,]+([\d.\-]+)[\s,]+([\d.\-]+)[\s,]+([\d.\-]+)"/, (_, x, y, w, h) => {
    const nx = Number(x), ny = Number(y), nw = Number(w), nh = Number(h)
    if (!Number.isFinite(nw) || !Number.isFinite(nh) || nw <= 0 || nh <= 0) return _
    // The frame is the Quran column plus the three names the page prints around it: the surah and juz across the
    // top margin and the page number at the foot. The page's own wide margins still leave the screen, which is what
    // put the text edge to edge on a phone, but the printed frame comes back so the screen reads as a mushaf page.
    const column = mushafTextColumnBox(svgText)
    const ink = column
      ? mushafUnionBox(column, mushafOrnamentBox(svgText))
      : mushafInkBox(svgText)
    // A box with no width or height is one stray path, not a page: that page keeps the plain symmetric padding.
    if (ink && ink.w > nw * 0.1 && ink.h > nh * 0.1) {
      const padX = ink.w * 0.004
      const padY = ink.h * 0.004
      return `viewBox="${(ink.x - padX).toFixed(1)} ${(ink.y - padY).toFixed(1)} ${(ink.w + padX * 2).toFixed(1)} ${(ink.h + padY * 2).toFixed(1)}"`
    }
    const padX = nw * 0.018
    const padY = nh * 0.015
    return `viewBox="${(nx - padX).toFixed(1)} ${(ny - padY).toFixed(1)} ${(nw + padX * 2).toFixed(1)} ${(nh + padY * 2).toFixed(1)}"`
  })
  if (framed === svgText) return svgText
  return framed.replace(/<svg\b/, `<svg ${MUSHAF_FRAME_MARK}="1"`)
}

export const MUSHAF_SVG_TYPE = 'image/svg+xml'
export const MUSHAF_GZIP_TYPE = 'application/gzip'

const hasCompressionStream = () => typeof CompressionStream === 'function'
const hasDecompressionStream = () => typeof DecompressionStream === 'function'
// 'gzip' means pages are stored as compressed members and inflated per page on read.
export const mushafStoreFormat = () => (hasCompressionStream() && hasDecompressionStream() ? 'gzip' : 'svg')

async function gzipSvgBlob(blob) {
  if (!hasCompressionStream() || !blob) return null
  try {
    const packed = await new Response(blob.stream().pipeThrough(new CompressionStream('gzip'))).blob()
    return packed && packed.size > 0 ? packed : null
  } catch {
    return null
  }
}

async function gunzipToText(blob) {
  const stream = blob.stream().pipeThrough(new DecompressionStream('gzip'))
  return new Response(stream).text()
}

export function isValidMushafSvg(text) {
  if (typeof text !== 'string') return false
  const trimmed = text.trim()
  return trimmed.length >= MIN_SVG_BYTES && trimmed.includes('<svg') && trimmed.includes('</svg>')
}

export async function getCachedMushafBlobUrl(page) {
  if (typeof caches === 'undefined') return null
  try {
    const cache = await caches.open(MUSHAF_CACHE_NAME)
    // A PNG page stored by the PNG path below (keyed by its own URL). A raster page is shown
    // exactly as the printed page: no crop, no reframe — its margins and frame are the Mushaf.
    const pngRes = await cache.match(mushafPngCacheKeyUrl(page))
    if (pngRes?.ok) {
      const pngBlob = await pngRes.blob()
      if (pngBlob?.size >= 3000) return URL.createObjectURL(pngBlob)
      await cache.delete(mushafPngCacheKeyUrl(page)).catch(() => {})
    }
    const keyUrl = mushafCacheKeyUrl(page)
    const plainUrl = mushafSvgUrl(page)
    let res = await cache.match(keyUrl)
    if (!res || !res.ok) {
      res = await cache.match(plainUrl)
    }
    if (!res || !res.ok) return null
    const ct = (res.headers.get('content-type') || '').toLowerCase()
    if (ct.includes('image/png') || ct.includes('image/jpeg') || ct.includes('image/webp')) {
      // Raster entries written by older builds. Still readable, never written again.
      const legacyBlob = await res.blob()
      if (!legacyBlob || legacyBlob.size < 3000) {
        await cache.delete(keyUrl).catch(() => {})
        await cache.delete(plainUrl).catch(() => {})
        return null
      }
      return URL.createObjectURL(legacyBlob)
    }
    let rawTxt = ''
    if (ct.includes('gzip')) {
      if (!hasDecompressionStream()) {
        await cache.delete(keyUrl).catch(() => {})
        return null
      }
      try {
        rawTxt = await gunzipToText(await res.blob())
      } catch {
        await cache.delete(keyUrl).catch(() => {})
        await cache.delete(plainUrl).catch(() => {})
        return null
      }
    } else {
      rawTxt = await res.text()
    }
    // Validation runs on the inflated text, so a truncated member is caught here and dropped.
    if (!isValidMushafSvg(rawTxt)) {
      await cache.delete(keyUrl).catch(() => {})
      await cache.delete(plainUrl).catch(() => {})
      return null
    }
    const cropped = cropMushafSvg(rawTxt)
    const blob = new Blob([cropped], { type: MUSHAF_SVG_TYPE })
    if (blob.size < MIN_SVG_BYTES) {
      await cache.delete(keyUrl).catch(() => {})
      return null
    }
    return URL.createObjectURL(blob)
  } catch {
    return null
  }
}

// Cheap completeness check: no body read, no inflate. Used to skip finished pages in a download.
export async function isMushafPageCached(page) {
  if (typeof caches === 'undefined') return false
  try {
    const cache = await caches.open(MUSHAF_CACHE_NAME)
    const hit = (await cache.match(mushafCacheKeyUrl(page))) || (await cache.match(mushafSvgUrl(page)))
    return !!(hit && hit.ok)
  } catch {
    return false
  }
}

export async function fetchAndCacheMushafPage(page, signal) {
  const url = mushafSvgUrl(page)
  const keyUrl = mushafCacheKeyUrl(page)
  const cached = await getCachedMushafBlobUrl(page)
  if (cached) return { ok: true, blobUrl: cached, fromCache: true, cachedStored: true }

  // PNG first, only when the session probe proved a PNG URL returns real PNG bytes (see the
  // verification note at MUSHAF_PNG_EDITION). A PNG page is stored and shown with its full
  // printed margins — cropMushafSvg is never applied to it: cropping is an SVG-path framing
  // step, and a raster page cut to its ink box is exactly the «no margins» complaint.
  try {
    const template = await probeMushafPng()
    const pngUrl = mushafPngPageUrl(page, template)
    if (pngUrl) {
      const res = await fetch(pngUrl, { signal })
      if (res.ok && (await isRealPngResponse(res))) {
        const blob = await res.blob()
        if (blob?.size >= 3000) {
          let cachedStored = false
          if (typeof caches !== 'undefined') {
            try {
              const cache = await caches.open(MUSHAF_CACHE_NAME)
              await cache.put(mushafPngCacheKeyUrl(page), new Response(blob, { status: 200, headers: { 'Content-Type': 'image/png' } }))
              cachedStored = true
            } catch {}
          }
          return { ok: true, blobUrl: URL.createObjectURL(blob), fromCache: false, cachedStored, storeFormat: 'png', topSurah: surahForPage(page) }
        }
      }
    }
  } catch (e) {
    if (signal?.aborted) throw e
    // Any PNG failure falls through to the SVG path below — the page must still load.
  }

  // Madinah Mushaf SVG (raw GitHub first, jsDelivr second). The old PNG step is gone: its CDN
  // answers AccessDenied and it is cross-origin, so that branch could only ever fail and waste a request.
  let text = ''
  let lastErr = null
  for (const u of [mushafSvgFallbackUrl(page), url]) {
    try {
      const res = await fetch(u, { signal })
      if (!res.ok) throw new Error(`HTTP ${res.status}`)
      const t = await res.text()
      if (!isValidMushafSvg(t)) throw new Error('ملف الصفحة تالف أو غير مكتمل')
      text = t
      break
    } catch (e) {
      if (signal?.aborted) throw e
      lastErr = e
    }
  }
  if (!text) {
    throw lastErr || new Error('تعذر تحميل الصفحة')
  }
  const blob = new Blob([cropMushafSvg(text)], { type: MUSHAF_SVG_TYPE })
  let cachedStored = false
  let quotaExceeded = false
  let storeFormat = 'none'
  if (typeof caches !== 'undefined') {
    try {
      const cache = await caches.open(MUSHAF_CACHE_NAME)
      const packed = await gzipSvgBlob(blob)
      if (packed) {
        await cache.put(keyUrl, new Response(packed, { status: 200, headers: { 'Content-Type': MUSHAF_GZIP_TYPE } }))
        storeFormat = 'gzip'
      } else {
        await cache.put(keyUrl, new Response(blob, { status: 200, headers: { 'Content-Type': MUSHAF_SVG_TYPE } }))
        storeFormat = 'svg'
      }
      cachedStored = true
    } catch (e) {
      if (e?.name === 'QuotaExceededError' || /quota/i.test(String(e?.message || ''))) {
        quotaExceeded = true
      }
    }
  }
  return { ok: true, blobUrl: URL.createObjectURL(blob), fromCache: false, cachedStored, quotaExceeded, storeFormat, topSurah: firstSurahInSvg(text) || surahForPage(page) }
}

// Downloads a page range. Pages already in the cache are skipped by a key lookup instead of being
// read and inflated, so re-running after an interruption continues instead of re-walking page 1,
// and a page that fails is retried before it is counted as a gap.
export async function downloadMushafRange(startPage, endPage, onProgress, signal, options = {}) {
  const from = Math.max(1, Math.min(604, Number(startPage) || 1))
  const to = Math.max(from, Math.min(604, Number(endPage) || from))
  const total = to - from + 1
  const attempts = Math.max(1, Math.min(3, Number(options.attempts) || 2))
  const yieldEvery = Math.max(0, Number(options.yieldEvery) || 8)
  let done = 0
  let failed = 0
  let skipped = 0
  let quotaStopped = false

  for (let p = from; p <= to; p++) {
    if (signal?.aborted) break
    // The caller can stop the run between pages, e.g. when the link is no longer Wi-Fi.
    if (options.shouldContinue && !options.shouldContinue(p)) break
    if (await isMushafPageCached(p)) {
      skipped++
      done++
      onProgress?.({ done, total, current: p, failed, skipped, quotaStopped })
      continue
    }
    let stored = false
    for (let attempt = 1; attempt <= attempts && !stored; attempt++) {
      if (signal?.aborted) break
      try {
        const r = await fetchAndCacheMushafPage(p, signal)
        if (r?.blobUrl) URL.revokeObjectURL(r.blobUrl)
        if (r?.quotaExceeded) {
          quotaStopped = true
          break
        }
        stored = true
      } catch {
        if (signal?.aborted) break
        if (attempt === attempts) failed++
        else await new Promise(resolve => setTimeout(resolve, 400 * attempt))
      }
    }
    if (quotaStopped) {
      onProgress?.({ done: done + 1, total, current: p, failed, skipped, quotaStopped: true })
      break
    }
    done++
    onProgress?.({ done, total, current: p, failed, skipped, quotaStopped })
    if (yieldEvery && done % yieldEvery === 0) await new Promise(resolve => setTimeout(resolve, 16))
  }
  return { done, total, failed, skipped, quotaStopped }
}

// Counts stored pages from the cache keys only. Reading 604 bodies on screen open is what made the
// old counter expensive; a corrupt page is still caught and deleted the next time it is read.
export async function countCachedMushafPages() {
  if (typeof caches === 'undefined') return 0
  try {
    const cache = await caches.open(MUSHAF_CACHE_NAME)
    const keys = await cache.keys()
    if (!keys.length) return 0
    const pages = new Set()
    for (const req of keys) {
      const u = String(req && req.url ? req.url : req)
      const svg = /\/(\d{3})\.svg/i.exec(u)
      if (svg) {
        pages.add(svg[1])
        continue
      }
      const png = /page(\d{3})\.png/i.exec(u) || /\/(\d{3})\.png/i.exec(u)
      if (png) pages.add(png[1])
    }
    return Math.min(604, pages.size)
  } catch {
    return 0
  }
}

// Pages stored as plain SVG text by builds before compressed storage are re-packed in place:
// no network, no re-download, and the store shrinks from ~397 MB to ~79 MB.
export async function recompressLegacyMushafPages(onProgress) {
  if (typeof caches === 'undefined' || !hasCompressionStream() || !hasDecompressionStream()) return { converted: 0 }
  try {
    const cache = await caches.open(MUSHAF_CACHE_NAME)
    const keys = await cache.keys()
    let converted = 0
    for (const req of keys) {
      const res = await cache.match(req)
      if (!res || !res.ok) continue
      const ct = (res.headers.get('content-type') || '').toLowerCase()
      if (ct.includes('gzip') || !ct.includes('svg')) continue
      const txt = await res.text()
      if (!isValidMushafSvg(txt)) continue
      const packed = await gzipSvgBlob(new Blob([txt], { type: MUSHAF_SVG_TYPE }))
      if (!packed) continue
      const put = await cache.put(req, new Response(packed, { status: 200, headers: { 'Content-Type': MUSHAF_GZIP_TYPE } })).then(() => true).catch(() => false)
      if (!put) continue
      converted++
      onProgress?.(converted)
      if (converted % 10 === 0) await new Promise(resolve => setTimeout(resolve, 16))
    }
    return { converted }
  } catch {
    return { converted: 0 }
  }
}

export async function getMushafCacheStatus() {
  const cachedPages = await countCachedMushafPages()
  return {
    cacheName: MUSHAF_CACHE_NAME,
    cdnRef: MUSHAF_CDN_REF,
    storeFormat: mushafStoreFormat(),
    cachedPages,
    totalPages: 604,
    complete: cachedPages >= 604,
    // PNG page images (files.quran.app, madani_1441): live probe 2026-12-09 found no working
    // URL, so this is false until a verified pattern is added to mushafPngPageCandidates().
    pngEdition: MUSHAF_PNG_EDITION,
    pngVerified: false,
    imageSource: MUSHAF_IMAGE_SOURCE
  }
}

export async function clearMushafCache() {
  if (typeof caches === 'undefined') return false
  return caches.delete(MUSHAF_CACHE_NAME)
}


export function mushafDirectImageCandidates(page) {
  // Exactly the two URLs fetchAndCacheMushafPage reads, in the same order: the page a reader sees is the page a
  // download stores. The third-party PNG mirror that used to lead this list is gone (Ahmed, 8 Dec) — it came
  // from someone else's repository and it was never the page the cache held.
  return [mushafSvgFallbackUrl(page), mushafSvgUrl(page)]
}
