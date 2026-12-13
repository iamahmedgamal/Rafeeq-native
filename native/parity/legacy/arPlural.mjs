// Arabic counted nouns: 1 and 2 use their own forms, 3 to 10 the plural, 11 and up the singular accusative.
// Digits stay Latin. forms: { one, two, few, many, zero? }
export function arCount(n, forms) {
  const count = Math.abs(Math.trunc(Number(n) || 0))
  if (count === 0) return forms.zero || ('0 ' + forms.many)
  if (count === 1) return forms.one
  if (count === 2) return forms.two
  const word = count <= 10 ? forms.few : forms.many
  return count + ' ' + word
}
export const MEMBERS_FORMS = { zero: 'لا أفراد', one: 'فرد واحد', two: 'فردان', few: 'أفراد', many: 'فردًا' }
export const REQUEST_TYPES_FORMS = { one: 'نوع طلب واحد', two: 'نوعا طلب', few: 'أنواع طلب', many: 'نوع طلب' }
