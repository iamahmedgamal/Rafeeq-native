// «كمّل وردك» — resume the Quran reading or the last listened ayah.
//
// Everything here lives on the device only (localStorage); nothing is sent
// anywhere and nothing is tied to an account. The reading position reuses the
// keys the mushaf already writes (rafeeq_last_mushaf_page, rafeeq_last_mushaf_surah,
// rafeeq_mushaf_bookmarks); the audio position is the one new key, added only
// because the player never stored where it stopped.

import { SURAHS } from '../data/worship.js'
import { SURAH_START_PAGES, surahForPage } from '../data/mushafSurahs.js'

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
  // The surah is derived from the page when the stored one does not match it (24 Dec 2026): a resume record
  // without a surah name printed «الفاتحة · صفحة 14», and page 14 of the Madinah mushaf is Al-Baqarah. The stored
  // number still wins when it really is the surah of this page - a surah that shares a page with the next one is
  // the reason this is a match check and not a plain overwrite.
  const expectedSurah = surahForPage(page)
  const rawSurahNum = Number(read?.surahNum) || Number(surah?.num) || 0
  const surahMatchesPage = rawSurahNum >= 1 && rawSurahNum <= 114 &&
    (rawSurahNum === expectedSurah || SURAH_START_PAGES[rawSurahNum - 1] === page)
  // The audio record knows the surah the listener actually stopped in; the page only knows the surah it starts.
  const fromAudio = !readPage && audio && audio.page === page && audio.surah >= 1 && audio.surah <= 114 &&
    (audio.surah === expectedSurah || SURAH_START_PAGES[audio.surah - 1] === page)
  const surahNum = fromAudio ? audio.surah : (surahMatchesPage ? rawSurahNum : expectedSurah)
  const rawSurahName = cleanText(readPage && read?.surahName ? read.surahName : surah?.name)
  const surahName = fromAudio && audio.surahName
    ? audio.surahName
    : (surahMatchesPage && rawSurahName ? rawSurahName : cleanText(SURAHS[surahNum - 1]?.[1]))
  return {
    page,
    surahNum: Number.isFinite(surahNum) ? surahNum : 0,
    surahName,
    audio,
    bookmarked: bookmarks.includes(page),
    at: Number(read?.at) || 0
  }
}

// The one page «كمّل من هنا» must open: the resume page itself, or 0 when the person never
// read. Callers must not substitute lastPage (rafeeq_last_mushaf_page, default 1 = الفاتحة)
// for this — the label and the destination splitting across those two sources is the bug that
// sent «كمّل من هنا» back to Al-Fatiha. lastPage is only a fallback when this returns 0.
export function wirdResumePage() {
  const resume = readWirdResume()
  return resume?.page || 0
}

const AR_MARKS = /[\u064B-\u0652\u0670\u0640\u06D6-\u06ED]/g

function stripSurahPrefix(name) {
  const text = String(name || '').trim()
  if (!text) return ''
  const [first, ...rest] = text.split(/\s+/)
  if (first.replace(AR_MARKS, '') === 'سورة' && rest.length) return rest.join(' ')
  return text
}

// Short label used where the page number is not already on screen, e.g. «صفحة 42 · سورة البقرة».
export function wirdResumeLabel(resume) {
  if (!resume?.page) return ''
  const surah = stripSurahPrefix(cleanText(resume.surahName, 40))
  return surah ? `صفحة ${resume.page} · سورة ${surah}` : `صفحة ${resume.page}`
}
// The home shortcut prints the page in its own badge, so the line under the title carries the surah alone: one
// number, once. Ahmed, 8 Dec: the card showed 294 as a badge and «صفحة 294» under it. With no surah name the line
// says what the card is for instead of repeating the number a second time.
export function wirdSurahLabel(resume) {
  if (!resume?.page) return ''
  const surah = stripSurahPrefix(cleanText(resume.surahName, 40))
  return surah ? `سورة ${surah}` : 'تابع من حيث وقفت'
}
