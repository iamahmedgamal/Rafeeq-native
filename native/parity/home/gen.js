// Generates the Home date/countdown parity cases from the legacy formatters themselves.
// Run: node native/parity/home/gen.js > app/src/test/resources/home/date-cases.json
// (the redirect target lives under app/, so it is only written once app/ is present;
// run without the redirect to check the output here.)
// 2.10.59: dmyTime is gone — Phase 1 replaced it with arDateTime (words, not digits), and
// weekdayAr / hijriWords now take an explicit zone (the phone's zone by default). The zone is
// pinned to Africa/Cairo here so the expectation is reproducible; run with TZ=Africa/Cairo.
import { arDateTime, weekdayAr, hijriWords, hijriApiToWords, remainingAr } from '../legacy/src/utils/dateFormat.js'

const TZ = 'Africa/Cairo'
const dates = []
for (let m = 0; m < 12; m++) for (const day of [1, 15, 28]) dates.push(new Date(Date.UTC(2026, m, day, 9, 30)))
// a few around Hijri month boundaries
for (const iso of ['2026-02-17T20:00:00Z', '2026-02-18T20:00:00Z', '2026-03-19T20:00:00Z', '2026-03-20T20:00:00Z', '2026-12-31T22:30:00Z', '2027-01-01T00:30:00Z']) dates.push(new Date(iso))

const out = {
  dates: dates.map(d => ({
    iso: d.toISOString(),
    weekday: weekdayAr(d, TZ),
    arDate: arDateTime(d, { time: false, timeZone: TZ }),
    hijri: hijriWords(d, TZ)
  })),
  hijriApi: ['20-06-1448', '1-1-1448', '9-12-1449', '1448-06-20', '', 'x', '5-13-1448'].map(s => ({ in: s, out: hijriApiToWords(s) })),
  remaining: [0, 1, 5, 59, 60, 61, 119, 120, 200, -5, 12.7].map(n => ({ in: n, out: remainingAr(n) }))
}
process.stdout.write(JSON.stringify(out, null, 1))
