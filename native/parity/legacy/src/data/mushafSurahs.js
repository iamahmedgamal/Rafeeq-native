// Which surah a Madinah-mushaf page belongs to.
//
// The page numbers are the app's own table (MushafTables.SURAH_START_PAGES, mirrored here one for one), so the
// legacy logic and the native port answer the same question with the same numbers. 114 entries, page 1 is
// Al-Fatiha and page 604 is the last page; a surah that shares a page with the one before it repeats the number.
//
// 24 Dec 2026: added because «الفاتحة · صفحة 14» was printed for any resume record whose stored surah was
// missing or stale. Page 14 of the Madinah mushaf is Al-Baqarah, not Al-Fatiha - a plainly wrong line in front
// of the person - so the surah is now derived from the page whenever the stored one does not match it.

export const SURAH_START_PAGES = [
  1, 2, 50, 77, 106, 128, 151, 177, 187, 208, 221, 235, 249, 255, 262, 267, 282, 293, 305, 312,
  322, 332, 342, 350, 359, 367, 377, 385, 396, 404, 411, 415, 418, 428, 434, 440, 446, 453, 458, 467,
  477, 483, 489, 496, 499, 502, 507, 511, 515, 518, 520, 523, 526, 528, 531, 534, 537, 542, 545, 549,
  551, 553, 554, 556, 558, 560, 562, 564, 566, 568, 570, 572, 574, 575, 577, 578, 580, 582, 583, 585,
  586, 587, 587, 589, 590, 591, 591, 592, 593, 594, 595, 595, 596, 596, 597, 597, 598, 598, 599, 599,
  600, 600, 601, 601, 601, 602, 602, 602, 603, 603, 603, 604, 604, 604,
]

/** The surah number a page belongs to: the last surah whose start page is at or before it. */
export function surahForPage(page) {
  let n = 1
  SURAH_START_PAGES.forEach((start, index) => {
    if (start <= page) n = index + 1
  })
  return n
}
