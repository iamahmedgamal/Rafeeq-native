// Presentation helpers for school fee rows (egyptschools.info data). Pure, no UI.
export const UNCONFIRMED_LABEL = 'غير مؤكد'
const ISO = /^\d{4}-\d{2}-\d{2}$/

export function formatFee(n) {
  return Number.isFinite(n) ? Math.round(n).toLocaleString('en-US') + ' ج.م' : ''
}

export function yearStart(year) {
  const m = /^(\d{4})\s*\/\s*(\d{4})$/.exec(String(year ?? ''))
  return m ? Number(m[1]) : null
}

// Returns null when the row has no fee info at all (legacy rows keep their old text block).
export function feeView(school, { staleBefore = 2025 } = {}) {
  const info = school?.feeInfo
  if (!info || typeof info !== 'object') return null
  const amount = Number.isFinite(info.from) && info.from > 0 ? info.from : null
  const flagged = Array.isArray(school.unconfirmed) && school.unconfirmed.includes('fees')
  const year = typeof info.schoolYear === 'string' && yearStart(info.schoolYear) ? info.schoolYear : null
  const dateRaw = info.pageLastUpdated || school.sourceUpdatedAt || ''
  const date = ISO.test(dateRaw) ? dateRaw : ''
  const start = yearStart(year)
  return {
    amount,
    amountText: amount ? formatFee(amount) : '',
    year,
    date,
    source: school.source || '',
    sourceUrl: /^https:\/\//.test(school.url || '') ? school.url : '',
    // «غير مؤكد» when the amount is missing or the data file flagged the fee itself
    unsure: !amount || flagged,
    stale: start !== null && start < staleBefore,
    confirmWithSchool: true,
    byGrade: Array.isArray(info.byGrade) ? info.byGrade.filter(x => typeof x === 'string' && x.trim()) : [],
    notes: Array.isArray(info.notes) ? info.notes.filter(x => typeof x === 'string' && x.trim()) : [],
  }
}

export function schoolGovernorate(school) {
  const first = String(school?.area || '').split('·')[0].trim()
  return first && first !== UNCONFIRMED_LABEL ? first : ''
}

export function schoolStages(school) {
  return Array.isArray(school?.stages) ? school.stages : []
}
