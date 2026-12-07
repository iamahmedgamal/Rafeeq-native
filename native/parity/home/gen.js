// Generates the Home date/countdown parity cases from the legacy formatters themselves.
// Run: node native/parity/home/gen.js > app/src/test/resources/home/date-cases.json
import { dmyTime, weekdayAr, hijriWords, hijriApiToWords, remainingAr } from '/home/sandbox/rawi-native/src/src/utils/dateFormat.js'

const dates = []
for (let m = 0; m < 12; m++) for (const day of [1, 15, 28]) dates.push(new Date(Date.UTC(2026, m, day, 9, 30)))
// a few around Hijri month boundaries
for (const iso of ['2026-02-17T20:00:00Z', '2026-02-18T20:00:00Z', '2026-03-19T20:00:00Z', '2026-03-20T20:00:00Z', '2026-12-31T22:30:00Z', '2027-01-01T00:30:00Z']) dates.push(new Date(iso))

const out = {
  dates: dates.map(d => ({
    iso: d.toISOString(),
    weekday: weekdayAr(d),
    dmy: dmyTime(d, { time: false }),
    hijri: hijriWords(d)
  })),
  hijriApi: ['20-06-1448', '1-1-1448', '9-12-1449', '1448-06-20', '', 'x', '5-13-1448'].map(s => ({ in: s, out: hijriApiToWords(s) })),
  remaining: [0, 1, 5, 59, 60, 61, 119, 120, 200, -5, 12.7].map(n => ({ in: n, out: remainingAr(n) }))
}
process.stdout.write(JSON.stringify(out, null, 1))
