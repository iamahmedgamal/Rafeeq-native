import { getGovernorate } from './placeStatus.mjs'

export function catalogSearchKey(value) {
  return String(value ?? '').normalize('NFKC').toLowerCase()
    .replace(/[\u064B-\u065F\u0670\u0640]/g, '')
    .replace(/[أإآٱ]/g, 'ا')
    .replace(/ى/g, 'ي')
    .replace(/[٠-٩۰-۹]/g, char => String(char.codePointAt(0) & 15))
    .replace(/\s+/g, ' ').trim()
}

export function hasCatalogCoordinates(item) {
  const valid = (value, max) => (typeof value === 'number' || (typeof value === 'string' && value.trim() !== ''))
    && Number.isFinite(Number(value)) && Math.abs(Number(value)) <= max
  return valid(item?.lat, 90) && valid(item?.lng, 180)
}

export function schoolRegion(school) {
  const explicit = getGovernorate(school.gov)
  const text = `${school.area || ''} ${school.address || ''} ${school.name || ''}`
  const region = explicit === 'أخرى' ? getGovernorate(text) : explicit
  if (region !== 'أخرى') return region
  // Governorates the shared place helper does not know: Sinai, Red Sea, Matrouh and New Valley schools.
  if (/(سيناء|العريش|شرم الشيخ|طور سيناء|دهب|البحر الأحمر|الغردقة|سفاجا)/.test(text)) return 'سيناء والبحر الأحمر'
  if (/(مطروح|العلمين|الضبعة|سيوة|الوادي الجديد|الخارجة|الداخلة)/.test(text)) return 'مطروح والوادي الجديد'
  return 'أخرى'
}

// Search text for a school. A road name in the address ("طريق القاهرة الإسكندرية الصحراوي") is not a place the school is in,
// so it must not make a city search match schools that only sit on that road.
export function schoolSearchKey(school) {
  const key = catalogSearchKey([school.name, school.gov, school.area, school.address, school.type].filter(Boolean).join(' '))
  return key.replace(/طريق(?:\s+[^\s،,\-–/]+){0,2}\s*[/\-–]?\s*(?:ال)?اسكندري[ةه]/g, ' ').replace(/\s+/g, ' ')
}

const schoolAliases = value => Array.isArray(value) ? value.filter(x => typeof x === 'string' && x.trim()) : []

export function schoolFieldEvidence(record) {
  return Object.fromEntries(['name', 'phone', 'address', 'url', 'area'].flatMap(field => {
    const value = record?.fieldSources?.[field]
    if (!value || typeof value !== 'object' || !/^https:\/\/[^\s]+$/.test(value.url || '') || !/^\d{4}-\d{2}-\d{2}$/.test(value.checkedAt || '')) return []
    const parsed = new Date(value.checkedAt)
    return Number.isFinite(parsed.getTime()) && parsed.toISOString().slice(0, 10) === value.checkedAt ? [[field, value]] : []
  }))
}

export function mergeSchoolDirectory(...catalogs) {
  const schools = new Map()
  const ids = new Map()
  const aliases = new Map()
  for (const catalog of catalogs) {
    if (!Array.isArray(catalog)) continue
    for (const school of catalog) {
      if (typeof school?.name !== 'string' || !school.name.trim()) continue
      const location = catalogSearchKey(school.area || school.address || school.gov)
      const identity = JSON.stringify([catalogSearchKey(school.name), location])
      const legacyAreaKey = schoolAliases(school.areaAliases).map(area => JSON.stringify([catalogSearchKey(school.name), catalogSearchKey(area)])).find(alias => aliases.has(alias))
      const key = ids.get(school.id) || aliases.get(identity) || (legacyAreaKey && aliases.get(legacyAreaKey)) || identity
      const fields = Object.fromEntries(Object.entries(school).filter(([, value]) => value != null && value !== ''))
      const previous = schools.get(key)
      const merged = { ...previous, ...fields }
      // A stale aggregator cache must not inherit a newer official field's evidence.
      for (const [field, evidence] of Object.entries(schoolFieldEvidence(previous))) {
        if(fields.schoolEdit?.verification==='unconfirmed'&&Array.isArray(fields.schoolEdit.fields)&&fields.schoolEdit.fields.includes(field)){merged.fieldSources={...merged.fieldSources};delete merged.fieldSources[field];continue}
        const incoming = schoolFieldEvidence(fields)[field]
        const newer = incoming && incoming.checkedAt >= evidence.checkedAt
        if (!newer) {
          merged[field] = previous[field]
          merged.fieldSources = { ...merged.fieldSources, [field]: evidence }
        }
      }
      merged.aliases = [...new Set([...schoolAliases(previous?.aliases), ...schoolAliases(fields.aliases)])]
      merged.areaAliases = [...new Set([...schoolAliases(previous?.areaAliases), ...schoolAliases(fields.areaAliases)])]
      schools.set(key, merged)
      for (const alias of [merged.name, ...merged.aliases]) {
        for (const area of [location, ...merged.areaAliases.map(catalogSearchKey)]) aliases.set(JSON.stringify([catalogSearchKey(alias), area]), key)
      }
      if (school.id) ids.set(school.id, key)
    }
  }
  return [...schools.values()]
}

export function trainDeparturePeriod(value) {
  const time = String(value ?? '').replace(/[٠-٩۰-۹]/g, char => String(char.codePointAt(0) & 15))
  const match = time.match(/^\s*(\d{1,2}):(\d{2})\s*([صم]|am|pm)?\s*$/i)
  if (!match) return null
  const [, hours, minutes, period] = match
  const hour = Number(hours)
  if (Number(minutes) >= 60 || (period ? hour < 1 || hour > 12 : hour > 23)) return null
  const h24 = period ? hour % 12 + (/م|pm/i.test(period) ? 12 : 0) : hour
  if (h24 < 6) return 'dawn'
  if (h24 < 12) return 'morning'
  return h24 < 18 ? 'afternoon' : 'night'
}

export function trainLeg(train, from, to) {
  const stops = Array.isArray(train.stops) ? train.stops : []
  const start = from === 'الكل' ? 0 : stops.indexOf(from)
  const end = to === 'الكل' ? stops.length - 1 : stops.indexOf(to, start + 1)
  if ((from !== 'الكل' || to !== 'الكل') && (start < 0 || end <= start)) return null
  const recorded = Array.isArray(train.stopTimes) && stops.length >= 2 &&
    train.stopTimes.length === stops.length && train.stopTimes.every((row, i) => row?.station === stops[i])
  const scheduled = Boolean(recorded && train.scheduleSource && train.scheduleVerifiedAt)
  return {
    scheduled,
    dep: scheduled ? train.stopTimes[start]?.departure : start === 0 ? train.dep : '',
    arr: scheduled ? train.stopTimes[end]?.arrival : end === stops.length - 1 ? train.arr : '',
    stopTimes: scheduled ? train.stopTimes : [],
    stops,
    from: stops[start],
    to: stops[end],
  }
}
