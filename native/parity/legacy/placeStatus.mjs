function to24h(h,meridiem){
  const n=Number(h)
  if(Number.isNaN(n))return null
  if(meridiem==='ص')return n===12?0:n
  if(meridiem==='م')return n===12?12:n+12
  return n
}

export function getPlaceStatus(hours='',now=new Date()){
  const h=String(hours||'')
  if(!h)return{isOpen:null,isEvening:false,label:'راجع المواعيد'}
  if(h.includes('24 ساعة'))return{isOpen:true,isEvening:true,label:'مفتوح 24 ساعة'}

  const isEvening=/(5\s*م|6\s*م|7\s*م|8\s*م|9\s*م|10\s*م|مسائي)/.test(h)
  const day=now.getDay() // 0=Sun .. 5=Fri .. 6=Sat
  if(day===5&&!h.includes('الجمعة')&&!h.includes('يومياً'))return{isOpen:false,isEvening,label:'مغلق (الجمعة)'}
  if(day===6&&h.includes('الأحد إلى الخميس')&&!h.includes('السبت')&&!h.includes('يومياً'))return{isOpen:false,isEvening,label:'مغلق (السبت)'}

  const m=h.match(/(\d{1,2})(?::(\d{2}))?\s*(ص|م)\s*[-–إلى]+\s*(\d{1,2})(?::(\d{2}))?\s*(ص|م)/)
  if(!m)return{isOpen:null,isEvening,label:isEvening?'فترة مسائية':'مواعيد صباحية'}

  const startH=to24h(m[1],m[3]),startM=Number(m[2]||0)
  const endH=to24h(m[4],m[6]),endM=Number(m[5]||0)
  if(startH===null||endH===null)return{isOpen:null,isEvening,label:isEvening?'فترة مسائية':'مواعيد صباحية'}

  const curMins=now.getHours()*60+now.getMinutes()
  const openMins=startH*60+startM
  const closeMins=endH*60+endM
  const isOpen=closeMins>openMins?(curMins>=openMins&&curMins<closeMins):(curMins>=openMins||curMins<closeMins)
  return{isOpen,isEvening,label:isOpen?'مفتوح الآن':'مغلق حالياً'}
}

export function getGovernorate(name=''){
  const s=String(name||'')
  if(/(أكتوبر|زايد|الشيخ زايد|الجيزة|الدقي|العجوزة|فيصل|الهرم|بولاق الدكرور|حدائق الأهرام|العمرانية|البكاري|داندي|مول العرب|مول مصر|دولفين)/.test(s))return 'الجيزة و6 أكتوبر'
  if(/(الإسكندرية|المنتزه|محرم بك|سموحة|تيفولي|برج العرب|جرين بلازا|حي غرب)/.test(s))return 'الإسكندرية'
  if(/(القاهرة|التحرير|العباسية|مدينة نصر|المعادي|التجمع|حلوان|شبرا|الساحل|النزهة|رمسيس|مصر الجديدة|السيدة زينب|المقطم|العبور|الفجالة|عين شمس|قصر العيني|سيتي ستارز|كايرو فيستيفال)/.test(s))return 'القاهرة'
  if(/(المنصورة|الدقهلية|طنطا|الغربية|الزقازيق|الشرقية|بنها|القليوبية|شبين الكوم|المنوفية|دمنهور|البحيرة|كفر الشيخ|الإسماعيلية|بورسعيد|السويس|دمياط)/.test(s))return 'الدلتا والقناة'
  if(/(أسيوط|سوهاج|المنيا|أسوان|قنا|بني سويف|الفيوم|الأقصر)/.test(s))return 'الصعيد'
  return 'أخرى'
}
