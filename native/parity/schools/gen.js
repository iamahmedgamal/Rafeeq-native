const fs = require('fs')
const path = require('path')
const { catalogSearchKey, schoolSearchKey, schoolRegion } = require('../legacy/catalogBrowse.mjs')
const { getGovernorate } = require('../legacy/placeStatus.mjs')
const { schoolStages } = require('../legacy/schoolFees.mjs')

const PAGE_SIZE = 25
const TYPE_ALIAS = { 'مدارس التكنولوجيا التطبيقية': 'التكنولوجيا التطبيقية', 'إنترناشونال (أمريكي/بريطاني)': 'إنترناشونال', 'مدارس خاصة لغات': 'لغات / خاص' }
const typeKey = t => TYPE_ALIAS[t] || t
const AREA_ALIAS = { 'التجمع الخامس': 'القاهرة · التجمع الخامس', 'المعادي': 'القاهرة · المعادي', 'المريوطية / الهرم': 'الجيزة · المريوطية' }
const areaKey = a => AREA_ALIAS[a] || a
const schoolUnit = n => n === 2 ? 'مدرستين' : (n >= 3 && n <= 10) ? 'مدارس' : 'مدرسة'

const schools = [
  { id: 's1', name: 'مدرسة النيل الدولية - لغات', type: 'مدارس خاصة لغات', area: 'المعادي', address: 'شارع 9، المعادي', gov: 'القاهرة', stages: ['الابتدائي', 'الإعدادي'] },
  { id: 's2', name: 'Cairo British School', type: 'إنترناشونال (أمريكي/بريطاني)', area: 'التجمع الخامس', address: 'طريق القاهرة الإسكندرية الصحراوي', gov: 'القاهرة', stages: ['الحضانة', 'الابتدائي', 'الثانوي'] },
  { id: 's3', name: 'مدرسة التكنولوجيا التطبيقية بأكتوبر', type: 'مدارس التكنولوجيا التطبيقية', area: 'حدائق أكتوبر', address: 'المنطقة الصناعية', gov: 'الجيزة', stages: ['الثانوي'] },
  { id: 's4', name: 'مدرسة سيناء التجريبية', type: 'مدارس خاصة لغات', area: 'العريش', address: 'شارع البحر', gov: '', stages: ['الابتدائي'] },
  { id: 's5', name: 'مدرسة مطروح الحديثة', type: 'مدارس خاصة لغات', area: 'مطروح', address: '', gov: '', stages: [] },
  { id: 's6', name: 'مدرسة الإسكندرية الأمريكية', type: 'إنترناشونال (أمريكي/بريطاني)', area: 'سموحة', address: 'شارع فوزي معاذ', gov: 'الإسكندرية', stages: ['التمهيدي', 'الابتدائي'] },
  { id: 's7', name: 'مدرسة المنصورة الثانوية', type: '', area: 'المنصورة', address: 'شارع الجمهورية', gov: 'الدقهلية', stages: ['الثانوي'] },
  { id: 's8', name: 'مدرسة أسيوط الابتدائية', type: 'مدارس خاصة لغات', area: 'أسيوط', address: '', gov: '', stages: ['الابتدائي'] },
  { id: 's9', name: 'مدرسة ٦ أكتوبر التجريبية', type: 'مدارس خاصة لغات', area: '٦ أكتوبر', address: 'الحي الأول', gov: '', stages: ['الابتدائي'] },
  { id: 's10', name: 'مدرسة النيل الدولية - لغات', type: 'مدارس خاصة لغات', area: 'المعادي', address: 'شارع 9، المعادي', gov: 'القاهرة', stages: ['الابتدائي', 'الإعدادي'] }
]

const listOf = (rows, opts) => {
  const type = opts.type || 'الكل', region = opts.region || 'الكل', area = opts.area || 'الكل', stage = opts.stage || 'الكل', q = opts.q || ''
  const indexed = rows.map(s => ({ s, key: schoolSearchKey(s), region: schoolRegion(s) }))
  const nq = catalogSearchKey(q)
  return indexed.filter(({ s, key, region: r }) =>
    (type === 'الكل' || typeKey(s.type) === type) &&
    (region === 'الكل' || r === region) &&
    (area === 'الكل' || areaKey(s.area) === area) &&
    (stage === 'الكل' || schoolStages(s).includes(stage)) &&
    (!nq || key.includes(nq))
  ).map(x => x.s)
}

const filters = [
  { name: 'all', opts: {} },
  { name: 'type-languages', opts: { type: 'لغات / خاص' } },
  { name: 'type-intl', opts: { type: 'إنترناشونال' } },
  { name: 'region-cairo', opts: { region: 'القاهرة' } },
  { name: 'region-sinai', opts: { region: 'سيناء والبحر الأحمر' } },
  { name: 'stage-prep', opts: { stage: 'التمهيدي' } },
  { name: 'q-nile', opts: { q: 'النيل' } },
  { name: 'q-cairo-latin', opts: { q: 'CAIRO british' } },
  { name: 'q-alex-road', opts: { q: 'الإسكندرية' } },
  { name: 'q-area', opts: { q: 'المعادي' } },
  { name: 'q-address', opts: { q: 'شارع 9' } },
  { name: 'combined', opts: { type: 'لغات / خاص', region: 'القاهرة', stage: 'الابتدائي' } },
  { name: 'no-results', opts: { q: 'zzz' } }
]

const texts = ['مدرسة النيل الدولية', '٦ أكتوبر', 'القاهرة الجديدة / التجمع الخامس', '  شارع   9  ', 'أسوان', 'إسكندرية', 'مُحَمَّد', 'ABC School', 'شارعـ']

const out = {
  keys: texts.map(t => ({ input: t, key: catalogSearchKey(t), governorate: getGovernorate(t) })),
  schoolKeys: schools.map(s => ({ id: s.id, key: schoolSearchKey(s), region: schoolRegion(s) })),
  units: [0, 1, 2, 3, 10, 11, 25].map(n => ({ n, unit: schoolUnit(n) })),
  typeKeys: Object.keys(TYPE_ALIAS).map(t => ({ input: t, key: typeKey(t) })),
  areaKeys: Object.keys(AREA_ALIAS).map(a => ({ input: a, key: areaKey(a) })),
  filters: filters.map(f => ({ name: f.name, opts: f.opts, ids: listOf(schools, f.opts).map(s => s.id) })),
  schools: schools.map(s => ({ id: s.id, name: s.name, type: s.type, area: s.area, address: s.address, gov: s.gov, stages: s.stages })),
  paging: [1, 10, 25, 26, 60].map(total => {
    const rows = Array.from({ length: total }, (_, i) => ({ id: 'p' + i }))
    const first = rows.slice(0, PAGE_SIZE).length
    const second = rows.slice(0, PAGE_SIZE + PAGE_SIZE).length
    return { total, first, second, remainingAfterFirst: Math.max(0, total - PAGE_SIZE) }
  })
}

const dest = path.join(__dirname, '..', '..', '..', 'app', 'src', 'test', 'resources', 'schools', 'cases.json')
fs.mkdirSync(path.dirname(dest), { recursive: true })
fs.writeFileSync(dest, JSON.stringify(out, null, 1))
console.log('wrote', dest, 'keys', out.keys.length, 'schools', out.schoolKeys.length, 'filters', out.filters.length, 'paging', out.paging.length)

// ---- directory merge cases (catalogBrowse.js:47-83) --------------------
const { mergeSchoolDirectory } = require('../legacy/catalogBrowse.mjs')
const base = [
  { id: 'a1', name: 'مدرسة النيل الدولية', area: 'المعادي', address: 'شارع 9', type: 'مدارس خاصة لغات' },
  { id: 'a2', name: 'Cairo British School', area: 'التجمع الخامس', phone: '0222222222' },
  { id: '', name: '', area: 'x' }
]
const remote = [
  { id: 'a1', name: 'مدرسة النيل الدولية', area: 'المعادي', phone: '0223333333' },
  { name: 'مدرسة النيل الدولية', area: 'المعادي الجديدة', address: 'شارع 10' },
  { id: 'a3', name: 'مدرسة جديدة', gov: 'الجيزة' }
]
const synced = [
  { id: 'a2', name: 'Cairo British School', area: 'التجمع الخامس', phone: '', address: 'التجمع', fieldSources: { phone: { url: 'https://example.org/a', checkedAt: '2026-01-10' } } },
  { id: 'a2', name: 'Cairo British School', area: 'التجمع الخامس', fieldSources: { phone: { url: 'https://example.org/b', checkedAt: '2025-05-01' } } }
]
const aliasCatalog = [
  { id: 'b1', name: 'مدرسة النيل الدولية', area: 'المعادي', areaAliases: ['المعادي القديمة'] },
  { id: 'b2', name: 'مدرسة النيل الدولية', area: 'المعادي القديمة' }
]

const merges = [
  { name: 'base-only', catalogs: [base] },
  { name: 'base-remote', catalogs: [base, remote] },
  { name: 'base-remote-synced', catalogs: [base, remote, synced] },
  { name: 'alias-merge', catalogs: [aliasCatalog] },
  { name: 'empty-catalogs', catalogs: [[], [], []] }
]

const canonical = row => {
  const keys = Object.keys(row).filter(k => row[k] !== undefined).sort()
  return keys.map(k => [k, row[k]])
}

const mergeOut = merges.map(m => ({
  name: m.name,
  catalogs: m.catalogs,
  rows: mergeSchoolDirectory(...m.catalogs).map(canonical)
}))

const mergeDest = path.join(__dirname, '..', '..', '..', 'app', 'src', 'test', 'resources', 'schools', 'merge-cases.json')
fs.writeFileSync(mergeDest, JSON.stringify({ merges: mergeOut }, null, 1))
console.log('wrote', mergeDest, mergeOut.map(m => m.name + ':' + m.rows.length).join(' '))
