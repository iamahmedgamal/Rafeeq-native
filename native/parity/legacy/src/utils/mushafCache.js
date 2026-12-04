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

// Preserves full calligraphy margins and centers the Mushaf page without clipping left/right edges
export function cropMushafSvg(svgText) {
  if (typeof svgText !== 'string' || !svgText.includes('viewBox')) return svgText
  return svgText.replace(/viewBox="([\d.\-]+)[\s,]+([\d.\-]+)[\s,]+([\d.\-]+)[\s,]+([\d.\-]+)"/, (_, x, y, w, h) => {
    const nx = Number(x), ny = Number(y), nw = Number(w), nh = Number(h)
    if (!Number.isFinite(nw) || !Number.isFinite(nh) || nw <= 0 || nh <= 0) return _
    const padX = nw * 0.018
    const padY = nh * 0.015
    return `viewBox="${(nx - padX).toFixed(1)} ${(ny - padY).toFixed(1)} ${(nw + padX * 2).toFixed(1)} ${(nh + padY * 2).toFixed(1)}" preserveAspectRatio="xMidYMid meet"`
  })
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
    const keyUrl = mushafCacheKeyUrl(page)
    let res = await cache.match(keyUrl)
    if (!res || !res.ok) {
      res = await cache.match(mushafSvgUrl(page))
    }
    if (!res || !res.ok) return null
    const ct = (res.headers.get('content-type') || '').toLowerCase()
    if (ct.includes('image/png') || ct.includes('image/jpeg') || ct.includes('image/webp')) {
      const pngBlob = await res.blob()
      if (!pngBlob || pngBlob.size < 3000) {
        await cache.delete(keyUrl).catch(() => {})
        await cache.delete(mushafSvgUrl(page)).catch(() => {})
        return null
      }
      return URL.createObjectURL(pngBlob)
    }
    const rawTxt = await res.text()
    if (!isValidMushafSvg(rawTxt)) {
      await cache.delete(keyUrl).catch(() => {})
      await cache.delete(mushafSvgUrl(page)).catch(() => {})
      return null
    }
    const cropped = cropMushafSvg(rawTxt)
    const blob = new Blob([cropped], { type: 'image/svg+xml' })
    if (blob.size < MIN_SVG_BYTES) {
      await cache.delete(keyUrl).catch(() => {})
      return null
    }
    return URL.createObjectURL(blob)
  } catch {
    return null
  }
}

export async function fetchAndCacheMushafPage(page, signal) {
  const url = mushafSvgUrl(page)
  const keyUrl = mushafCacheKeyUrl(page)
  const cached = await getCachedMushafBlobUrl(page)
  if (cached) return { ok: true, blobUrl: cached, fromCache: true, cachedStored: true }

  // 1. Try high-resolution Madinah Mushaf PNG first (reliable, crisp, zero side clipping)
  try {
    const pngRes = await fetch(mushafPngUrl(page), { signal })
    if (pngRes.ok) {
      const pngBlob = await pngRes.blob()
      if (pngBlob.size >= 4000) {
        let pngStored = false
        let pngQuota = false
        if (typeof caches !== 'undefined') {
          try {
            const cache = await caches.open(MUSHAF_CACHE_NAME)
            await cache.put(keyUrl, new Response(pngBlob, { status: 200, headers: { 'Content-Type': 'image/png' } }))
            pngStored = true
          } catch (e) {
            if (e?.name === 'QuotaExceededError' || /quota/i.test(String(e?.message || ''))) pngQuota = true
          }
        }
        return { ok: true, blobUrl: URL.createObjectURL(pngBlob), fromCache: false, cachedStored: pngStored, quotaExceeded: pngQuota, topSurah: surahForPage(page) }
      }
    }
  } catch (e) {
    if (signal?.aborted) throw e
  }

  // 2. Fallback to Madinah Mushaf SVG (raw GitHub then jsDelivr)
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
  const blob = new Blob([cropMushafSvg(text)], { type: 'image/svg+xml' })
  let cachedStored = false
  let quotaExceeded = false
  if (typeof caches !== 'undefined') {
    try {
      const cache = await caches.open(MUSHAF_CACHE_NAME)
      await cache.put(keyUrl, new Response(blob, { status: 200, headers: { 'Content-Type': 'image/svg+xml' } }))
      cachedStored = true
    } catch (e) {
      if (e?.name === 'QuotaExceededError' || /quota/i.test(String(e?.message || ''))) {
        quotaExceeded = true
      }
    }
  }
  return { ok: true, blobUrl: URL.createObjectURL(blob), fromCache: false, cachedStored, quotaExceeded, topSurah: firstSurahInSvg(text) || surahForPage(page) }
}

export async function downloadMushafRange(startPage, endPage, onProgress, signal) {
  const from = Math.max(1, Math.min(604, Number(startPage) || 1))
  const to = Math.max(from, Math.min(604, Number(endPage) || from))
  const total = to - from + 1
  let done = 0
  let failed = 0
  let quotaStopped = false

  for (let p = from; p <= to; p++) {
    if (signal?.aborted) break
    try {
      const r = await fetchAndCacheMushafPage(p, signal)
      if (r?.blobUrl) URL.revokeObjectURL(r.blobUrl)
      if (r?.quotaExceeded) {
        quotaStopped = true
        onProgress?.({ done: done + 1, total, current: p, failed, quotaStopped: true })
        break
      }
    } catch {
      failed++
    }
    done++
    onProgress?.({ done, total, current: p, failed, quotaStopped })
  }
  return { done, total, failed, quotaStopped }
}

export async function countCachedMushafPages() {
  if (typeof caches === 'undefined') return 0
  try {
    const cache = await caches.open(MUSHAF_CACHE_NAME)
    const keys = await cache.keys()
    let valid = 0
    for (const req of keys) {
      try {
        const res = await cache.match(req)
        const b = res ? await res.blob() : null
        if (b && b.size >= 500) valid++
      } catch {}
    }
    return Math.min(604, valid)
  } catch {
    return 0
  }
}

export async function getMushafCacheStatus() {
  const cachedPages = await countCachedMushafPages()
  return {
    cacheName: MUSHAF_CACHE_NAME,
    cdnRef: MUSHAF_CDN_REF,
    cachedPages,
    totalPages: 604,
    complete: cachedPages >= 604
  }
}

export async function clearMushafCache() {
  if (typeof caches === 'undefined') return false
  return caches.delete(MUSHAF_CACHE_NAME)
}


export function mushafDirectImageCandidates(page) {
  const p3 = pad3(page)
  return [
    mushafPngUrl(page),
    `https://raw.githubusercontent.com/govarjabbar/Quran-PNG/master/${p3}.png`,
    mushafSvgUrl(page),
    mushafSvgFallbackUrl(page)
  ]
}
