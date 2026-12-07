// Builds a new reminder only. Never applies clinical defaults or rewrites saved records.
export function manualMedicationSchedule({hours,days,ongoing,startAt}){
 const hrs=Number(hours),duration=Number(days),start=new Date(startAt)
 if(!String(hours??'').trim()||!Number.isInteger(hrs)||hrs<1||hrs>24)throw Error('اكتب الفاصل بين التذكيرات من تعليمات الطبيب، عدد ساعات صحيح من 1 إلى 24. ده حد لتنظيم التذكير، مش توصية طبية.')
 if(!ongoing&&(!String(days??'').trim()||!Number.isInteger(duration)||duration<1||duration>90))throw Error('اكتب مدة التذكير المسجلة عندك، من 1 إلى 90 يوم. رفيق مش بيختار مدة العلاج.')
 if(!startAt||!Number.isFinite(start.getTime()))throw Error('حدد ميعاد أول تذكير حسب تعليماتك المسجلة.')
 // Ongoing uses the pre-existing rolling reminder horizon, not a treatment duration.
 return {hrs,days:ongoing?365:duration,total:Math.max(1,Math.ceil(((ongoing?365:duration)*24)/hrs)),startAt:start.toISOString()}
}
