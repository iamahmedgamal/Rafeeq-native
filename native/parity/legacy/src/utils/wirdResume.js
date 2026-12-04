// «كمّل وردك» — resume the Quran reading or the last listened ayah.
//
// Everything here lives on the device only (localStorage); nothing is sent
// anywhere and nothing is tied to an account. The reading position reuses the
// keys the mushaf already writes (rafeeq_last_mushaf_page, rafeeq_last_mushaf_surah,
// rafeeq_mushaf_bookmarks); the audio position is the one new key, added only
// because the player never stored where it stopped.

const PAGE_KEY = 'rafeeq_last_mushaf_page'
const SURAH_KEY = 'rafeeq_last_mushaf_surah'
const BOOKMARK_KEY = 'rafeeq_mushaf_bookmarks'
const READ_KEY = 'rfq_wird_last_read'
const AUDIO_KEY = 'rfq_quran_audio_resume'
const AUDIO_MAX_AGE_MS = 1000 * 60 * 60 * 24 * 30

function storage() {
  try {
    return typeof localStorage !== 'undefined' ? localStorage : null
  } catch {
    return null
  }
}

function readJson(key) {
  const store = storage()
  if (!store) return null
  try {
    const raw = store.getItem(key)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

function writeJson(key, value) {
  const store = storage()
  if (!store) return false
  try {
    store.setItem(key, JSON.stringify(value))
    return true
  } catch {
    return false
  }
}

export function clampPage(value) {
  const page = Number(value)
  if (!Number.isFinite(page)) return 0
  const rounded = Math.round(page)
  return rounded >= 1 && rounded <= 604 ? rounded : 0
}

function cleanText(value, max = 60) {
  return String(value ?? '').replace(/\s+/g, ' ').trim().slice(0, max)
}

export function readBookmarks() {
  const raw = readJson(BOOKMARK_KEY)
  if (!Array.isArray(raw)) return []
  return raw.map(clampPage).filter(Boolean).sort((a, b) => a - b)
}

export function readAudioResume() {
  const raw = readJson(AUDIO_KEY)
  if (!raw || typeof raw !== 'object') return null
  const page = clampPage(raw.page)
  const ayah = Math.round(Number(raw.ayah))
  if (!page || !Number.isFinite(ayah) || ayah < 1) return null
  const at = Number(raw.at)
  if (Number.isFinite(at) && at > 0 && Date.now() - at > AUDIO_MAX_AGE_MS) return null
  const surah = Math.round(Number(raw.surah))
  return {
    page,
    ayah,
    surah: Number.isFinite(surah) && surah >= 1 && surah <= 114 ? surah : 0,
    surahName: cleanText(raw.surahName),
    mode: raw.mode === 'surah' ? 'surah' : 'page',
    reciter: cleanText(raw.reciter, 40)
  }
}

export function saveAudioResume(entry) {
  const page = clampPage(entry?.page)
  const ayah = Math.round(Number(entry?.ayah))
  if (!page || !Number.isFinite(ayah) || ayah < 1) return false
  const surah = Math.round(Number(entry?.surah))
  return writeJson(AUDIO_KEY, {
    page,
    ayah,
    surah: Number.isFinite(surah) && surah >= 1 && surah <= 114 ? surah : 0,
    surahName: cleanText(entry?.surahName),
    mode: entry?.mode === 'surah' ? 'surah' : 'page',
    reciter: cleanText(entry?.reciter, 40),
    at: Date.now()
  })
}

export function clearAudioResume() {
  const store = storage()
  if (!store) return
  try {
    store.removeItem(AUDIO_KEY)
  } catch {}
}

export function markWirdRead(entry) {
  const page = clampPage(entry?.page)
  if (!page) return false
  const surah = Math.round(Number(entry?.surahNum))
  return writeJson(READ_KEY, {
    page,
    surahNum: Number.isFinite(surah) && surah >= 1 && surah <= 114 ? surah : 0,
    surahName: cleanText(entry?.surahName),
    at: Date.now()
  })
}

// The resume point for the home shortcut, or null when the person never read.
// A reader who used an older build has no READ_KEY yet: their saved page and
// bookmarks still count as a position, but a bare page 1 with no bookmarks
// does not (that is just the section's default).
export function readWirdResume() {
  const store = storage()
  if (!store) return null
  const read = readJson(READ_KEY)
  const audio = readAudioResume()
  const bookmarks = readBookmarks()
  const surah = readJson(SURAH_KEY) || {}
  const readPage = clampPage(read?.page)
  const storedPage = clampPage(store.getItem(PAGE_KEY))
  let page = readPage
  if (!page && audio) page = audio.page
  if (!page && storedPage && (storedPage > 1 || bookmarks.length)) page = storedPage
  if (!page) return null
  const surahName = cleanText(readPage && read?.surahName ? read.surahName : surah?.name)
  const surahNum = Number(read?.surahNum) || Number(surah?.num) || 0
  return {
    page,
    surahNum: Number.isFinite(surahNum) ? surahNum : 0,
    surahName,
    audio,
    bookmarked: bookmarks.includes(page),
    at: Number(read?.at) || 0
  }
}

// Short label used on the home card, e.g. «صفحة 42 · سورة البقرة».
export function wirdResumeLabel(resume) {
  if (!resume?.page) return ''
  const surah = cleanText(resume.surahName, 40)
  return surah ? `صفحة ${resume.page} · سورة ${surah}` : `صفحة ${resume.page}`
}
