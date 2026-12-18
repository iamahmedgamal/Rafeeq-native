// تعريفة الكهرباء المنزلية (تطبيق أغسطس 2026) - المصدر: وزارة الكهرباء / المصري اليوم
export const DEFAULT_ELECTRICITY_SLABS=[
  {from:0,to:50,rate:0.68,label:'الشريحة 1 (0–50 ك.و.س)'},
  {from:50,to:100,rate:0.78,label:'الشريحة 2 (51–100 ك.و.س)'},
  {from:100,to:200,rate:0.95,label:'الشريحة 3 (101–200 ك.و.س)'},
  {from:200,to:350,rate:1.55,label:'الشريحة 4 (201–350 ك.و.س)'},
  {from:350,to:650,rate:1.95,label:'الشريحة 5 (351–650 ك.و.س)'},
  {from:650,to:1000,rate:2.10,label:'الشريحة 6 (651–1000 ك.و.س)'},
  {from:1000,to:Infinity,rate:2.58,label:'الشريحة 7 (أكثر من 1000 ك.و.س)'}
]

// تعريفة مياه الشرب المنزلية 2026 - المصدر: الشركة القابضة لمياه الشرب والصرف الصحي
export const DEFAULT_WATER_SLABS=[
  {from:0,to:10,rate:2.00,label:'الشريحة 1 (0–10 م³)'},
  {from:10,to:20,rate:3.00,label:'الشريحة 2 (11–20 م³)'},
  {from:20,to:30,rate:4.00,label:'الشريحة 3 (21–30 م³)'},
  {from:30,to:Infinity,rate:4.50,label:'الشريحة 4 (أكثر من 30 م³)'}
]

export function calcElectricityBill(kwhInput,slabs=DEFAULT_ELECTRICITY_SLABS){
  const kwh=Math.max(0,Number(kwhInput)||0)
  if(kwh===0)return{kwh:0,slabIndex:0,slabLabel:slabs[0].label,energyCost:0,customerFee:0,total:0}

  let energyCost=0,slabIndex=0,customerFee=1
  if(kwh<=100){
    const s1=Math.min(kwh,50),s2=Math.max(0,kwh-50)
    energyCost=s1*slabs[0].rate+s2*slabs[1].rate
    slabIndex=kwh<=50?0:1
    customerFee=kwh<=50?1:2
  }else if(kwh<=650){
    const s3=Math.min(kwh,200)
    const s4=Math.max(0,Math.min(kwh,350)-200)
    const s5=Math.max(0,kwh-350)
    energyCost=s3*slabs[2].rate+s4*slabs[3].rate+s5*slabs[4].rate
    slabIndex=kwh<=200?2:kwh<=350?3:4
    customerFee=kwh<=200?6:kwh<=350?11:15
  }else if(kwh<=1000){
    energyCost=kwh*slabs[5].rate
    slabIndex=5
    customerFee=25
  }else{
    energyCost=kwh*slabs[6].rate
    slabIndex=6
    customerFee=40
  }

  return{
    kwh,
    slabIndex,
    slabLabel:slabs[slabIndex]?.label||'',
    energyCost:Number(energyCost.toFixed(2)),
    customerFee,
    total:Number((energyCost+customerFee).toFixed(2))
  }
}

export function calcWaterBill(m3Input,withSewage=true,slabs=DEFAULT_WATER_SLABS){
  const m3=Math.max(0,Number(m3Input)||0)
  if(m3===0)return{m3:0,slabIndex:0,slabLabel:slabs[0].label,waterCost:0,sewageCost:0,serviceFee:0,total:0}

  let rem=m3,waterCost=0,slabIndex=0
  for(let i=0;i<slabs.length;i++){
    const cap=slabs[i].to===Infinity?Infinity:(slabs[i].to-slabs[i].from)
    const used=Math.min(rem,cap)
    if(used>0){waterCost+=used*slabs[i].rate;rem-=used;slabIndex=i}
    if(rem<=0)break
  }

  // الصرف الصحي ورسوم الاستدامة تقديرية حسب المعلن من القابضة للمياه
  const sewageCost=withSewage?waterCost*0.80:0
  const serviceFee=m3<=10?5:m3<=20?10:15
  const total=waterCost+sewageCost+serviceFee

  return{
    m3,
    slabIndex,
    slabLabel:slabs[slabIndex]?.label||'',
    waterCost:Number(waterCost.toFixed(2)),
    sewageCost:Number(sewageCost.toFixed(2)),
    serviceFee,
    total:Number(total.toFixed(2))
  }
}

// تعريفة الغاز المنزلي (6 / 8 / 12): مصراوي 10 مارس 2026 عن قرار التسعير (الأولى 5←6، التانية 6←8، التالتة 9←12): https://www.masrawy.com/news/news_economy/details/2026/3/10/2955180/ — مصدر صحفي؛ بيان الوزارة نفسه بيغطي الوقود والبوتاجاز وغاز السيارات بس، مش شرائح المنزلي. التأييد الرسمي: مثال الفاتورة الرقمي بتاع جهاز تنظيم سوق الغاز (سبتمبر 2026، توضيحي): https://www.gasreg.org.eg/ar/شرح-تطبيق-الفاتورة-على-مثال-رقمي/ (50 م³ = 30×6 + 20×8 = 340). النشرة الرسمية السابقة (3/4/5، سبتمبر 2024): gasreg.org.eg إصدار أبريل 2025.
export const DEFAULT_GAS_SLABS = [
  { max: 30, rate: 6 },
  { max: 60, rate: 8 },
  { max: Infinity, rate: 12 }
]
export function calcGasBill(m3, slabs = DEFAULT_GAS_SLABS) {
  const n = Math.max(0, Number(m3) || 0)
  let rem = n, prev = 0, total = 0
  for (const s of slabs) {
    if (rem <= 0) break
    const span = s.max === Infinity ? rem : Math.max(0, s.max - prev)
    const used = Math.min(rem, span)
    total += used * s.rate
    rem -= used
    prev = s.max
  }
  const tier = n <= 30 ? 'الشريحة 1 (0–30 م³)' : n <= 60 ? 'الشريحة 2 (31–60 م³)' : 'الشريحة 3 (+60 م³)'
  return { total: Math.round(total * 100) / 100, tier }
}


export const EXPENSE_CATEGORIES = [
  { id: 'food', label: 'أكل وطلبات وسوبرماركت', keywords: ['اكل', 'أكل', 'طلبات', 'دليفري', 'مطعم', 'سوبرماركت', 'كارفور', 'كازيون', 'خضار', 'فاكهة', 'لبن', 'عيش', 'غداء', 'عشاء', 'فطار', 'قهوة'] },
  { id: 'transit', label: 'مواصلات وبنزين وسيارة', keywords: ['مواصلات', 'بنزين', 'اوبر', 'أوبر', 'كريم', 'ان درايف', 'مترو', 'قطار', 'سوبر جيت', 'تذكرة', 'صيانة سيارة', 'زيت', 'ركنة'] },
  { id: 'health', label: 'صحة وأدوية ودكتور', keywords: ['دواء', 'أدوية', 'صيدلية', 'دكتور', 'كشف', 'تحليل', 'معمل', 'مستشفى', 'علاج', 'حرارة', 'تطعيم'] },
  { id: 'bills', label: 'فواتير وبيت وإنترنت', keywords: ['فاتورة', 'كهرباء', 'مياه', 'غاز', 'نت', 'إنترنت', 'انترنت', 'موبايل', 'شحن', 'فودافون', 'اتصالات', 'وي', 'اورنج', 'إيجار', 'ايجار', 'صيانة'] },
  { id: 'schools', label: 'مدارس ودروس وأولاد', keywords: ['مدرسة', 'مصروفات', 'دروس', 'كتب', 'حضانة', 'باص المدرسة', 'تمارين', 'نادي'] },
  { id: 'other', label: 'مصروفات متنوعة وتحويلات', keywords: ['تحويل', 'إنستا باي', 'انستا باي', 'شراء', 'هدية', 'لبس', 'ملابس'] }
]

// Digits in any script -> western digits; Arabic decimal/thousands marks -> . and ,
export function normalizeNumberText(text = '') {
  return String(text || '')
    .replace(/[٠-٩]/g, d => String('٠١٢٣٤٥٦٧٨٩'.indexOf(d)))
    .replace(/[۰-۹]/g, d => String('۰۱۲۳۴۵۶۷۸۹'.indexOf(d)))
    .replace(/\u066B/g, '.')
    .replace(/\u066C/g, ',')
}

// One numeric token -> number. Thousands separators (1,500 / 1.500 / 1,500.50) are not decimals.
export function parseAmountToken(token = '') {
  const t = String(token).trim()
  if (!/^\d[\d.,]*$/.test(t)) return NaN
  // 1,500 / 12,345,678 / 1,500.50 : comma groups of three, optional .dd
  if (/^\d{1,3}(,\d{3})+(\.\d{1,2})?$/.test(t)) return Number(t.replace(/,/g, ''))
  // 1.500 / 1.500.000 : dot groups of three (never a valid 3-digit decimal for EGP), optional ,dd
  if (/^\d{1,3}(\.\d{3})+(,\d{1,2})?$/.test(t)) return Number(t.replace(/\./g, '').replace(',', '.'))
  // 12,5 / 12.50 / 150
  if (/^\d+([.,]\d{1,2})?$/.test(t)) return Number(t.replace(',', '.'))
  return NaN
}

const CURRENCY_WORD = '(?:جنيه|جنية|ج\\.م|ج\\.?م|جم|egp|le|l\\.e|pound)'

export function extractAmount(rawText = '') {
  const norm = normalizeNumberText(rawText)
  const NUM = '\\d[\\d.,]*\\d|\\d'
  const near = new RegExp('(' + NUM + ')\\s*' + CURRENCY_WORD + '(?![\\p{L}])|' + CURRENCY_WORD + '\\s*(' + NUM + ')', 'iu')
  const cm = norm.match(near)
  const cands = []
  if (cm) cands.push(cm[1] || cm[2])
  for (const m of norm.matchAll(new RegExp(NUM, 'g'))) cands.push(m[0])
  for (const c of cands) {
    const v = parseAmountToken(c)
    if (Number.isFinite(v) && v > 0) return Math.round(v * 100) / 100
  }
  return null
}

export function parseSmartExpenseText(rawText = '') {
  const txt = String(rawText || '').trim()
  if (!txt) return null
  const normalizedDigits = normalizeNumberText(txt)
  const amount = extractAmount(txt)
  if (amount === null) return null

  const lower = normalizedDigits.toLowerCase()
  // Word boundaries, not raw substrings: «تحويل» contains the bills keyword «وي», so a plain
  // includes() filed every transfer under «فواتير وبيت وإنترنت». A keyword now only matches as a
  // whole word (Arabic has no \b, so «not a letter» on both sides is the boundary).
  const hasKeyword = (text, kw) => {
    const esc = kw.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
    return new RegExp('(^|[^\\p{L}\\p{N}])' + esc + '($|[^\\p{L}\\p{N}])', 'u').test(text)
  }
  let matchedCat = EXPENSE_CATEGORIES[EXPENSE_CATEGORIES.length - 1]
  for (const cat of EXPENSE_CATEGORIES) {
    if (cat.keywords.some(kw => hasKeyword(lower, kw))) {
      matchedCat = cat
      break
    }
  }

  const cleanNote = normalizedDigits
    .replace(/تم خصم|مبلغ|من بطاقتك|لدى|جنيه|ج\.م|جم|egp|le/gi, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 60)

  return {
    id: 'exp_' + Date.now() + '_' + Math.floor(Math.random() * 1000),
    amount,
    category: matchedCat.id,
    categoryLabel: matchedCat.label,
    note: cleanNote || matchedCat.label,
    raw: txt.slice(0, 120),
    date: new Date().toISOString().slice(0, 10)
  }
}
