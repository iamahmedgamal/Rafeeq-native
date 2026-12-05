// Vitals log: fixed public adult ranges, plain-language notes and local red-flag warnings. No AI, no network.
// Ranges follow common public guidance (AHA/ESC blood pressure, ADA glucose, WHO/clinical SpO2 and temperature).
export const VITAL_TYPES = [
  { id: 'bp', label: 'ضغط الدم', unit: 'mmHg', fields: [['sys', 'الانقباضي (العالي)', 40, 300], ['dia', 'الانبساطي (الواطي)', 20, 200]], pulse: true },
  { id: 'sugar', label: 'السكر', unit: 'mg/dL', fields: [['v', 'القراءة', 10, 800]], contexts: [['fasting', 'صايم'], ['after', 'بعد الأكل بساعتين'], ['random', 'أي وقت']] },
  { id: 'temp', label: 'الحرارة', unit: '°C', fields: [['v', 'القراءة', 30, 45]], decimals: 1 },
  { id: 'spo2', label: 'الأكسجين', unit: '%', fields: [['v', 'القراءة', 50, 100]] },
  { id: 'pulse', label: 'النبض', unit: 'نبضة/د', fields: [['v', 'القراءة', 20, 250]] },
  { id: 'weight', label: 'الوزن', unit: 'كجم', fields: [['v', 'القراءة', 1, 400]], decimals: 1 }
]
export const VITAL_DISCLAIMER = 'معلومة عامة مش تشخيص ومش بديل للدكتور. لو حاسس بأعراض راجع دكتور.'
export const typeOf = id => VITAL_TYPES.find(t => t.id === id)

const num = value => {
  const n = Number(String(value ?? '').replace(',', '.').trim())
  return Number.isFinite(n) && String(value ?? '').trim() !== '' ? n : null
}
export function normalizeReading(raw, now = Date.now()) {
  const type = typeOf(raw?.type)
  if (!type || !raw?.memberId) return null
  const out = { id: String(raw.id || ''), memberId: String(raw.memberId), type: type.id, at: Number.isFinite(Number(raw.at)) ? Number(raw.at) : now, note: String(raw.note || '').replace(/\s+/g, ' ').trim().slice(0, 120) }
  for (const [key, , min, max] of type.fields) {
    const n = num(raw[key])
    if (n === null || n < min || n > max) return null
    out[key] = type.decimals ? Math.round(n * 10) / 10 : Math.round(n)
  }
  if (type.pulse && raw.pulse !== undefined && raw.pulse !== '') {
    const p = num(raw.pulse)
    if (p !== null && p >= 20 && p <= 250) out.pulse = Math.round(p)
  }
  if (type.contexts) out.ctx = type.contexts.some(([k]) => k === raw.ctx) ? raw.ctx : 'random'
  return out
}

const L = (level, label, note, red = '') => ({ level, label, note, red })
// level: ok | watch | high | red | none
export function classifyReading(reading, { adult = true } = {}) {
  const r = reading
  if (!r) return L('none', '', '')
  if (r.type === 'weight') return L('none', 'تسجيل', 'الوزن بيتقيّم من خلال التغيّر بمرور الوقت، مش رقم واحد.')
  if (r.type === 'temp') {
    if (r.v >= 40) return L('red', 'حرارة عالية جدًا', 'الحرارة 40 أو أكتر محتاجة تقييم طبي النهاردة.', 'روح الطوارئ أو كلم دكتور فورًا.')
    if (r.v >= 39) return L('high', 'حمى عالية', 'خد خافض حرارة مناسب لسنه ووزنه واشرب سوائل. لو مستمرة أكتر من يوم أو يومين كلم دكتور.')
    if (r.v >= 37.6) return L('watch', 'حمى خفيفة', 'ارتفاع بسيط. راقب الحرارة واشرب سوائل وارتاح.')
    if (r.v < 35) return L('red', 'حرارة منخفضة', 'الحرارة تحت 35 غير طبيعية، خصوصًا عند الأطفال وكبار السن.', 'كلم دكتور أو روح الطوارئ.')
    if (r.v < 36.1) return L('watch', 'حرارة أقل من المعتاد', 'قيس تاني بعد شوية. لو معاها رعشة أو إرهاق كلم دكتور.')
    return L('ok', 'طبيعية', 'الحرارة في المعدل الطبيعي.')
  }
  if (r.type === 'spo2') {
    if (r.v < 92) return L('red', 'أكسجين منخفض', 'تحت 92 محتاج تقييم طبي سريع، خصوصًا مع ضيق نفس.', 'روح الطوارئ لو معاك ضيق نفس أو زرقة.')
    if (r.v < 95) return L('watch', 'أقل من المعتاد', 'قيس تاني وإيدك دافية ومرتاحة. لو فضل أقل من 95 اسأل دكتور.')
    return L('ok', 'طبيعي', 'نسبة الأكسجين في المعدل الطبيعي.')
  }
  if (!adult) return L('none', 'للأطفال مدى مختلف', 'مدى ' + (typeOf(r.type)?.label || '') + ' بيختلف حسب السن عند الأطفال. اعرض القراءة على دكتور الأطفال.')
  if (r.type === 'bp') {
    if (r.sys >= 180 || r.dia >= 120) return L('red', 'ضغط مرتفع جدًا', 'القراءة دي في مستوى خطر.', 'اقعد ارتاح وقيس تاني بعد 5 دقايق. لو لسه كده أو معاك صداع شديد أو ألم صدر أو ضعف، روح الطوارئ.')
    if (r.sys < 80 || r.dia < 50) return L('red', 'ضغط منخفض جدًا', 'القراءة دي واطية جدًا.', 'اقعد أو نام وارفع رجليك. لو معاك دوخة أو إغماء روح الطوارئ.')
    if (r.sys >= 140 || r.dia >= 90) return L('high', 'ضغط مرتفع', 'القراءة أعلى من المعدل. كرر القياس في أيام مختلفة واعرض السجل على دكتور.')
    if (r.sys >= 130 || r.dia >= 80) return L('watch', 'أعلى من المثالي', 'قليل الملح والحركة بتفرق. كمّل القياس وراقب.')
    if (r.sys < 90 || r.dia < 60) return L('watch', 'منخفض نسبيًا', 'لو معاك دوخة أو تعب اسأل دكتور. اشرب سوائل كفاية.')
    return L('ok', 'طبيعي', 'الضغط في المعدل الطبيعي للبالغين (أقل من 130/80).')
  }
  if (r.type === 'sugar') {
    if (r.v < 70) return L('red', 'سكر منخفض', 'تحت 70 ممكن يسبب رعشة وعرق وتشوش.', 'خد 15 جم سكر سريع (عصير أو مكعبات سكر) وقيس بعد 15 دقيقة. لو مفيش تحسن أو في تشوش روح الطوارئ.')
    if (r.v > 300) return L('red', 'سكر مرتفع جدًا', 'فوق 300 محتاج تقييم طبي.', 'كلم دكتور النهاردة. لو معاك قيء أو عطش شديد أو نفس غريب روح الطوارئ.')
    if (r.ctx === 'after') {
      if (r.v >= 200) return L('high', 'مرتفع بعد الأكل', 'فوق 200 بعد ساعتين محتاج مراجعة دكتور.')
      if (r.v >= 140) return L('watch', 'أعلى من الطبيعي', 'بين 140 و199 بعد الأكل بيتسمى ما قبل السكر. اعرضه على دكتور.')
      return L('ok', 'طبيعي بعد الأكل', 'أقل من 140 بعد ساعتين في المعدل الطبيعي.')
    }
    if (r.ctx === 'fasting') {
      if (r.v >= 126) return L('high', 'مرتفع على الريق', '126 أو أكتر على الريق محتاج تأكيد وتقييم دكتور.')
      if (r.v >= 100) return L('watch', 'أعلى من الطبيعي', 'بين 100 و125 على الريق بيتسمى ما قبل السكر. اعرضه على دكتور.')
      return L('ok', 'طبيعي على الريق', 'من 70 لـ 99 على الريق هو المعدل الطبيعي.')
    }
    if (r.v >= 200) return L('high', 'مرتفع', 'قراءة عشوائية 200 أو أكتر محتاجة تقييم دكتور.')
    return L('ok', 'ضمن المدى', 'حدّد «صايم» أو «بعد الأكل» عشان تقييم أدق.')
  }
  if (r.type === 'pulse') {
    if (r.v < 40 || r.v > 150) return L('red', 'نبض خارج المعدل جدًا', 'النبض ده محتاج تقييم سريع، خصوصًا مع دوخة أو ألم صدر.', 'لو معاك أعراض روح الطوارئ.')
    if (r.v > 100) return L('watch', 'نبض سريع', 'ممكن من مجهود أو قلق أو كافيين أو حمى. ارتاح وقيس تاني.')
    if (r.v < 60) return L('watch', 'نبض بطيء', 'عند الرياضيين طبيعي. لو معاه دوخة اسأل دكتور.')
    return L('ok', 'طبيعي', 'النبض في المعدل الطبيعي للبالغين وهو راحة.')
  }
  return L('none', '', '')
}

export const formatReading = r => !r ? '' : r.type === 'bp' ? `${r.sys}/${r.dia}` : String(r.v)
const two = n => String(n).padStart(2, '0')
export function formatReadingTime(ms) {
  const d = new Date(ms)
  return `${two(d.getDate())}/${two(d.getMonth() + 1)}/${d.getFullYear()} ${two(d.getHours())}:${two(d.getMinutes())}`
}
export const MAX_READINGS = 1000
export function addReading(list, raw, now = Date.now()) {
  const reading = normalizeReading({ ...raw, id: raw?.id || 'v' + now.toString(36) + Math.random().toString(36).slice(2, 6) }, now)
  if (!reading) return null
  return [...(Array.isArray(list) ? list : []), reading].sort((a, b) => a.at - b.at).slice(-MAX_READINGS)
}
export const readingsFor = (list, memberId, type) => (Array.isArray(list) ? list : []).filter(r => r.memberId === memberId && (!type || r.type === type)).sort((a, b) => b.at - a.at)
// Series for a sparkline: oldest to newest, systolic for blood pressure.
export const seriesOf = rows => rows.slice(0, 20).reverse().map(r => (r.type === 'bp' ? r.sys : r.v))
export function pruneMember(list, memberId) { return (Array.isArray(list) ? list : []).filter(r => r.memberId !== memberId) }
