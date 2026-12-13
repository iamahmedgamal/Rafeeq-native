// Adds whole months without day overflow: 31 Jan + 1 month is 28/29 Feb, never 3 Mar.
export function addMonthsClamped(date, months) {
  const d = new Date(date.getTime())
  if (isNaN(d.getTime())) return d
  const day = d.getDate()
  d.setDate(1)
  d.setMonth(d.getMonth() + (months || 0))
  const last = new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate()
  d.setDate(Math.min(day, last))
  return d
}

// Next vaccine stage for the home card. Upcoming stages come first; a missed stage is never hidden or shown as "today".
// stages: [{months, label, ...}], isIncomplete(stage) => bool. Returns {stage, days, overdue} or null.
export function nextVaccineStage(stages, birthDate, isIncomplete, now = Date.now()) {
  const b = new Date(birthDate)
  if (!birthDate || isNaN(b.getTime())) return null
  let overdue = null
  for (const st of stages) {
    if (!isIncomplete(st)) continue
    const due = addMonthsClamped(b, st.months || 0)
    const diff = Math.ceil((due.getTime() - now) / 86400000)
    if (diff >= 0) return { stage: st, days: diff, overdue: false, missed: overdue ? overdue.days : 0, missedStage: overdue ? overdue.stage : null }
    overdue = { stage: st, days: -diff }
  }
  return overdue ? { stage: overdue.stage, days: overdue.days, overdue: true, missed: overdue.days, missedStage: overdue.stage } : null
}
