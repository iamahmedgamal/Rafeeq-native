// Stored text is typed by hand - in a data file or in the dashboard - and a
// typist's Arabic-Indic digits must not reach the screen: the app shows Latin
// digits everywhere except the Quran. This is the single place that decides
// digit shape for display.
const ARABIC = '٠١٢٣٤٥٦٧٨٩'
const PERSIAN = '۰۱۲۳۴۵۶۷۸۹'
export const latinDigits = value => String(value ?? '').replace(/[٠-٩۰-۹]/g, digit => {
  const i = ARABIC.indexOf(digit)
  return String(i >= 0 ? i : PERSIAN.indexOf(digit))
})
