// Vendored from src/utils/familyReminders.js (2.10.53). Only the environment imports are stubbed:
// HEALTH_FEATURES is true, notification prefs and the reminder bridge are inert, and localStorage is a
// tiny in-memory shim. buildFamilyItems, proExpiryReminders and hasAffectedSchedules are verbatim.
import { reminderEntitlements, isPersonalMember, isChildMember } from './entitlements.mjs'
import { addMonthsClamped } from './familyDates.mjs'

const HEALTH_FEATURES = true
const getNotifPrefs = () => ({ renewalReminders: false })
const syncGroup = () => Promise.resolve(0)
const mergeFamilyVaccineOverrides = (stages) => stages
const normalizeAppContent = (v) => ({ items: [] })
export const __store = new Map()
const localStorage = {
  getItem: (k) => (__store.has(k) ? __store.get(k) : null),
  setItem: (k, v) => __store.set(k, String(v))
}
function publishedVaccineStages(){return []}

const medStartOf=m=>{const t=m.startAt?new Date(m.startAt):new Date(Number(String(m.id).replace(/\D/g,''))||Date.now());return isNaN(t.getTime())?new Date():t}

export function buildFamilyItems(members,meds,fevers,showNames,stages){
  const vaccineStages=Array.isArray(stages)?stages:publishedVaccineStages()
  const items=[],now=Date.now()
  meds.forEach(m=>{
    if(m.stopped)return
    const st=medStartOf(m).getTime(),who=members.find(x=>x.id===m.memberId)?.name||''
    const limit=m.ongoing?Math.min((m.taken||0)+14,365):m.total
    for(let i=m.taken||0;i<limit;i++){
      const at=new Date(st+i*m.hrs*3600000);if(at.getTime()<=now)continue
      items.push({memberId:m.memberId,medId:m.id,key:`med:${m.id}:${i}`,at,title:showNames&&who?`ميعاد دواء ${who}`:'تذكير دواء',body:showNames?`${who?who+' — ':''}${m.name} (${m.dose})`:'حان موعد جرعة دواء مسجلة في رفيق'})
    }
  })
  ;(fevers||[]).forEach(fv=>{
    if(!fv.remindAt)return
    const at=new Date(fv.remindAt)
    if(isNaN(at.getTime())||at.getTime()<=now)return
    const who=members.find(x=>x.id===fv.memberId)?.name||''
    items.push({memberId:fv.memberId,key:`fev:${fv.id}`,at,title:showNames&&who?`تذكير قياس حرارة ${who}`:'تذكير قياس الحرارة',body:'حان موعد إعادة قياس الحرارة المسجل في سجل الأسرة.'})
  })
  members.forEach(mm=>{
    vaccineStages.forEach(st=>{
      if(!st.months||!st.mandatory.filter(v=>!v.supplement).some(v=>!(mm.vaccines||[]).includes(v.id)))return
      if(!mm.birthDate)return;const due=addMonthsClamped(new Date(mm.birthDate),st.months);if(isNaN(due.getTime()))return
      const eve=new Date(due);eve.setDate(eve.getDate()-1);eve.setHours(18,0,0,0)
      const day=new Date(due);day.setHours(9,0,0,0)
      const body=showNames?`موعد تطعيمات ${mm.name} (${st.label})`:'موعد تطعيمات الأسرة قرّب. افتح رفيق للتفاصيل.'
      items.push({memberId:mm.id,key:`vac:${mm.id}:${st.stage}:e`,at:eve,title:'تذكير تطعيمات',body},{memberId:mm.id,key:`vac:${mm.id}:${st.stage}:d`,at:day,title:'تذكير تطعيمات',body})
    })
  })
  return items
}

export function loadLocalFamilySchedule(access, policy) {
  const read=(key,fallback)=>{try{return JSON.parse(localStorage.getItem(key)||'null')??fallback}catch{return fallback}}
  if(!HEALTH_FEATURES)return Promise.resolve(0)
  if(!read('rfq_rem_on',true))return syncGroup('fam',[])
  const members=read('rfq_fam_members',[])
  const meds=read('rfq_fam_meds',[])
  if(!members.length&&!meds.length)return Promise.resolve(0)
  const fevers=read('rfq_fam_fevers',[])
  let graceEndsAt=read('rfq_med_grace_end',0)
  if(!access.isPro&&!access.expiresAt&&!graceEndsAt&&meds.filter(row=>!row.stopped&&(row.ongoing||row.taken<row.total)).length>policy.freeReminders){
    graceEndsAt=Date.now()+policy.reminderGraceDays*86400000
    try{localStorage.setItem('rfq_med_grace_end',JSON.stringify(graceEndsAt))}catch{}
  }
  const items=buildFamilyItems(members,meds,fevers,read('rfq_rem_names',true))
  return syncGroup('fam',reminderEntitlements({items,members,meds,selected:read('rfq_free_children',[]),pro:access.isPro,expiresAt:access.expiresAt,graceEndsAt,policy}))
}

// Plan-expiry notices. One notice before expiry, only where medication/family features exist and the person has schedules
// that would be affected. A final-day notice is opt-in. Nothing is sent after expiry.
export function proExpiryReminders(expiresAt, graceDays, policy={}, opts={}) {
  const end=Date.parse(expiresAt)
  if(!Number.isFinite(end))return []
  const day=86400000
  const first=policy.proNoticeLeadDays??7
  const final=policy.proNoticeFinalDays??1
  const out=[]
  if(HEALTH_FEATURES&&opts.affected&&first>0)out.push([first,`اشتراك رفيق برو هينتهي بعد ${first} يوم. راجع جدول تذكيرات الأدوية والبدائل.`])
  if(opts.optIn&&final>0)out.push([final,HEALTH_FEATURES?`اشتراك رفيق برو هينتهي بعد ${final} يوم. راجع جدول تذكيرات الأدوية والبدائل.`:`اشتراكك هينتهي بعد ${final} يوم. راجع خيارات التجديد من حسابك.`])
  return out.sort(([a],[b])=>b-a)
    .map(([days,body])=>({key:'pro:'+end+':-'+days,at:new Date(end-days*day),title:HEALTH_FEATURES?'اشتراك رفيق برو':'انتهاء الاشتراك',body,extra:{targetTab:'profile'}}))
}

// True when the person has schedules or family members beyond the Free limits (what expiry would affect).
export function hasAffectedSchedules(policy={}) {
  if(!HEALTH_FEATURES)return false
  const read=(key,fallback)=>{try{return JSON.parse(localStorage.getItem(key)||'null')??fallback}catch{return fallback}}
  const members=read('rfq_fam_members',[])
  const meds=read('rfq_fam_meds',[])
  const others=members.filter(m=>!isPersonalMember(m))
  const children=others.filter(isChildMember)
  if(others.length>children.length||children.length>(policy.freeChildren??1))return true
  const active=meds.filter(m=>!m.stopped&&(m.ongoing||Number(m.taken||0)<Number(m.total)))
  return active.length>(policy.freeReminders??2)
}

// Independent of the prayer/general notification toggle: only the opt-in switch controls the extra notice.
export const syncProExpiryNotices=(expiresAt,policy)=>syncGroup('pro',proExpiryReminders(expiresAt,policy.reminderGraceDays,policy,{affected:hasAffectedSchedules(policy),optIn:getNotifPrefs().renewalReminders===true}))
