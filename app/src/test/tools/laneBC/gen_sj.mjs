import fs from 'fs'
const d = JSON.parse(fs.readFileSync('transit_extra.json', 'utf8'))
const dmy = v => String(v).replace(/(?<![\d-])(\d{4})-(\d{2})-(\d{2})(?![\dT])/g, '$3/$2/$1')
const m = d.SUPERJET_SAMPLE_24.meta
const out = {}
for (const [id, n] of Object.entries(d.SUPERJET_APP_NOTES)) {
  const txt = n.k === 'quote' ? `في موقع الحجز الرسمي يوم ${dmy(m.travelDate)} (اتقرا ${dmy(m.observedOn)}): ${n.lo === n.hi ? `${n.lo} ج.م` : `${n.lo} إلى ${n.hi} ج.م`} لراكب واحد (${n.rides} رحلة في النتيجة). عينة يوم واحد، مش سعر ثابت ولا تأكيد إن فيه مقاعد.`
    : n.k === 'multi' ? `بحث موقع الحجز الرسمي ليوم ${dmy(m.travelDate)} (اتقرا ${dmy(m.observedOn)}) لكل وجهة لوحدها من نقطة القيام المعروفة: ${n.parts.map(([to, st, fare, dep]) => st === 'quote' ? `${to}: ${fare} ج.م لراكب واحد، قيام ${dep}` : st === 'catalog' ? `${to}: مش مسجلة كمدينة في الموقع` : `${to}: نتيجة فاضية`).join(' · ')}. النتيجة الفاضية مش دليل إن الخط موقوف، والسعر عينة يوم واحد.`
    : n.k === 'empty' ? `بحث موقع الحجز الرسمي ليوم ${dmy(m.travelDate)} (اتقرا ${dmy(m.observedOn)}) رجّع نتيجة فاضية للخط ده. ده مش دليل إن الخط موقوف، راجع الموقع لتاريخ رحلتك.`
    : `المدينة دي مش مسجلة كمدينة رئيسية في موقع الحجز الرسمي وقت القراءة (${dmy(m.observedOn)})، فمفيش سعر مؤكد من هناك.`
  out[id] = txt
}
fs.writeFileSync('fx_superjet.json', JSON.stringify(out)); console.log(Object.keys(out).length)
