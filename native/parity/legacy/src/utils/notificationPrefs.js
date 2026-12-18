// Parity mirror — PURE SUBSET of src/utils/notificationPrefs.js @ 2.10.59 (Phase 1).
// Copied verbatim from ~/workspace/rafeeq-phase1/ (integration branch, commit 162406f7).
// Everything in this file runs in plain node: no Capacitor, no Android, no network.
// OMITTED on purpose (device-only, needs Capacitor/Android and lives in app/, not here):
//   previewAdhanSound / previewRafeeqChime (audio preview), getNotificationPermissionState,
//   requestAllNotificationPermissions, ensureAdhanChannel, scheduleTestNotification,
//   scheduleWorshipNotifications / writeWorshipNotifications / stopWorshipNotifications,
//   scheduleCustomFamilyNotification, cancelLocalNotification, scheduleSmartNotifications,
//   clearObsoleteGpsPrayerNotifications, autoScheduleStartupReminders, notifyAppUpdate.
// The native port must place the bundled ogg files in app/src/main/res/raw/ (see the note on
// adhanSoundFor) or a muezzin channel silently falls back to the system tone.
// MUEZZINS data: the three bundled voices from the مواقيت reference APK (public/audio/adhan/).
// Ahmed confirmed 2026-12-09 he holds the licence for all sent materials, including these
// adhan files — do not re-open licence questions here; the `licence` field is data, kept verbatim.
// 'default' is NOT in MUEZZINS: it means the phone's system default tone (see adhanSoundFor).
import { HEALTH_FEATURES } from './features.js'
const KEY='rfq_notif_prefs'
const REMOTE_AUDIO_KEY='rfq_remote_audio_cfg'
// How far ahead prayer, adhkar and fasting alerts are scheduled, on every app open. Thirty days is
// where the cached prayer calendar and Android's own ceiling meet: an app can hold about 500 pending
// alarms (AlarmManager throws past that), and this horizon keeps Rafeeq near 280 including the adhkar
// and fasting events. The prayer cache only carries the current and the next month in any case, so a
// longer horizon would schedule nothing extra.
export const PRAYER_HORIZON_DAYS=30
// Legacy channel IDs retained for migration/purge on upgrade: rafeeq_family_v1, rafeeq_prayer_voice_fajr_v4
export const LEGACY_NOTIFICATION_CHANNELS=[
  'rafeeq_family_v1',
  'rafeeq_prayer_voice_fajr_v4',
  'rafeeq_prayer_voice_dhuhr_v4',
  'rafeeq_prayer_voice_asr_v4',
  'rafeeq_prayer_voice_maghrib_v4',
  'rafeeq_prayer_voice_isha_v4',
  'rafeeq_prayer_voice_fajr_v6',
  'rafeeq_prayer_voice_dhuhr_v6',
  'rafeeq_prayer_voice_asr_v6',
  'rafeeq_prayer_voice_maghrib_v6',
  'rafeeq_prayer_voice_isha_v6',
  'rafeeq_prayer_voice_fajr_v5',
  'rafeeq_prayer_voice_dhuhr_v5',
  'rafeeq_prayer_voice_asr_v5',
  'rafeeq_prayer_voice_maghrib_v5',
  'rafeeq_prayer_voice_isha_v5',
  // tones 2-5 pruned (Ahmed, Dec 2 2026: keep 1 and 6, drop the look-alikes)
  'rafeeq_family_tone_2_v7', 'rafeeq_family_tone_2_v7_novib',
  'rafeeq_family_tone_3_v7', 'rafeeq_family_tone_3_v7_novib',
  'rafeeq_family_tone_4_v7', 'rafeeq_family_tone_4_v7_novib',
  'rafeeq_family_tone_5_v7', 'rafeeq_family_tone_5_v7_novib',
  // tones 1 and 6 removed 05/12/2026 (no custom tones ship; the phone's default sound is the default)
  'rafeeq_family_tone_1_v7', 'rafeeq_family_tone_1_v7_novib',
  'rafeeq_family_tone_6_v7', 'rafeeq_family_tone_6_v7_novib'
]


// Full adhans bundled with the app (public/audio/adhan/, copied 2026-12-09 from the
// مواقيت reference APK's own bundled audio — the only adhan files actually inside that APK).
export const MUEZZINS = [
  { id: 'ahmed_al_imadi', name: 'أحمد العمادي', kind: 'adhan', file: 'adhan/ahmed_al_imadi.ogg', url: '/audio/adhan/ahmed_al_imadi.ogg', durationSec: 178, licence: 'إذن من صاحب مشروع مواقيت (خاص)' },
  { id: 'mishary_afasy_fajr', name: 'مشاري راشد العفاسي — أذان الفجر', kind: 'fajr', file: 'adhan/mishary_afasy_fajr.ogg', url: '/audio/adhan/mishary_afasy_fajr.ogg', durationSec: 183, licence: 'إذن من صاحب مشروع مواقيت (خاص)', fajrOnly: true },
  { id: 'salawat_reminder', name: 'تذكير بالصلاة على النبي (نغمة قصيرة)', kind: 'tone', file: 'adhan/salawat_reminder.ogg', url: '/audio/adhan/salawat_reminder.ogg', durationSec: 3, licence: 'ضمن ملفات تطبيق مواقيت' }
]

// Dua after the adhan (23s, bundled). Not an adhan voice: when prefs.duaAfterAdhan is on, the
// app plays this after the adhan ends. The native post-adhan playback is still to be wired
// (see the changelog); the file, the pref and this helper are the contract for it.
export const DUA_AFTER_ADHAN = { id: 'dua_after_adhan', name: 'دعاء بعد الأذان', file: 'adhan/dua_after_adhan.ogg', url: '/audio/adhan/dua_after_adhan.ogg', durationSec: 23, licence: 'إذن من صاحب مشروع مواقيت (خاص)' }
export function duaAfterAdhanUrl() { return DUA_AFTER_ADHAN.url }
export function findMuezzin(id) { return MUEZZINS.find(m => m.id === id) || null }

export const PRAYER_VOICES={
  Fajr:{label:'الفجر',url:'/audio/prayer_fajr.mp3',raw:'prayer_fajr.mp3',channelId:'rafeeq_prayer_voice_fajr_v7'},
  Dhuhr:{label:'الظهر',url:'/audio/prayer_dhuhr.mp3',raw:'prayer_dhuhr.mp3',channelId:'rafeeq_prayer_voice_dhuhr_v7'},
  Asr:{label:'العصر',url:'/audio/prayer_asr.mp3',raw:'prayer_asr.mp3',channelId:'rafeeq_prayer_voice_asr_v7'},
  Maghrib:{label:'المغرب',url:'/audio/prayer_maghrib.mp3',raw:'prayer_maghrib.mp3',channelId:'rafeeq_prayer_voice_maghrib_v7'},
  Isha:{label:'العشاء',url:'/audio/prayer_isha.mp3',raw:'prayer_isha.mp3',channelId:'rafeeq_prayer_voice_isha_v7'}
}

export const APP_TONES=[
  {id:'default',label:'النغمة الافتراضية للموبايل',url:'',raw:'',channelId:'rafeeq_family_default_v2'}
]

// Dashboard-controlled limits for advice notifications. Prayer and the user's own reminders are
// never affected. Out-of-range or missing values fall back to the safe defaults.
const ADVICE_CATS=['smartAdhkar','smartFasting','smartServices','smartFamily','smartGeneral']
const ADVICE_CAT_DEFAULTS={smartAdhkar:'silent',smartFasting:'silent',smartServices:'off',smartFamily:'off',smartGeneral:'off'}
const HHMM=/^([01]\d|2[0-3]):[0-5]\d$/
export function sanitizeAdvicePolicy(raw){
  const n=Number(raw?.maxPerDay)
  const q=raw?.quiet&&typeof raw.quiet==='object'?raw.quiet:{}
  const cd=raw?.categoryDefaults&&typeof raw.categoryDefaults==='object'?raw.categoryDefaults:{}
  const categoryDefaults={}
  for(const c of ADVICE_CATS)categoryDefaults[c]=['sound','silent','off'].includes(cd[c])?cd[c]:ADVICE_CAT_DEFAULTS[c]
  return {
    enabled:raw?.enabled!==false,
    maxPerDay:Number.isInteger(n)&&n>=0&&n<=5?n:3,
    updateNotice:raw?.updateNotice!==false,
    // Default quiet hours for people who never set their own. A person's saved choice always wins.
    quiet:{enabled:q.enabled!==false,from:HHMM.test(q.from||'')?q.from:'23:00',to:HHMM.test(q.to||'')?q.to:'06:30'},
    // Default state of each advice category for people who never chose. A person's saved choice always wins.
    categoryDefaults,
    // Optional text of the update notice; {version} is replaced. Plain text only, 100 characters at most.
    updateText:typeof raw?.updateText==='string'?raw.updateText.replace(/[\u0000-\u001f\u007f<>]/g,' ').replace(/\s+/g,' ').trim().slice(0,100):''
  }
}
export const ADVICE_CATEGORIES=ADVICE_CATS
export function getAdvicePolicy(){return sanitizeAdvicePolicy(getRemoteAudioConfig().advicePolicy)}

export function getRemoteAudioConfig(){
  try{return JSON.parse(localStorage.getItem(REMOTE_AUDIO_KEY)||'{}')||{}}catch{return {}}
}

export function syncRemoteAudioConfig(cfg){
  if(!cfg)return
  try{
    const next={
      defaultPrayerStyle:cfg.defaultPrayerStyle||'',
      defaultAppTone:cfg.defaultAppTone||'',
      prayerAudioOverrides:cfg.prayerAudioOverrides||{},
      toneOverrides:cfg.toneOverrides||{
      },
      disabledTones:Array.isArray(cfg.disabledTones)?cfg.disabledTones:[],
      advicePolicy:sanitizeAdvicePolicy(cfg.advicePolicy)
    }
    localStorage.setItem(REMOTE_AUDIO_KEY,JSON.stringify(next))
  }catch{}
}

// Android plays a channel's sound, so each selectable sound gets its own channel.
const withVibSuffix=(id,vib=true)=>vib?id:`${id}_novib`

// What a prayer alert sounds like. The DEFAULT is the phone's system default tone — a full
// adhan plays only when the person picks one in the picker. A 'fajr'-kind muezzin (Afasy Fajr)
// sounds only at Fajr; other prayers fall back to the default tone. 'silent' never sounds.
// NOTE (native): a channel's `sound` must be a bare resource name in android res/raw. The ogg
// files ship in public/audio/adhan/ for the web build; the native build must also place them in
// android/app/src/main/res/raw/ (ahmed_al_imadi.ogg etc.) or the channel silently falls back to
// the system tone. That packaging step is still open — see the changelog.
export function adhanSoundFor(muezzinId, style = 'voice', prayerKey = 'Fajr') {
  if (style === 'silent') return { id: 'rafeeq_adhan_silent_v3', sound: undefined, systemTone: false }
  const m = findMuezzin(muezzinId)
  if (!m || muezzinId === 'default') return { id: 'rafeeq_family_default_v2', sound: undefined, systemTone: true }
  if (m.fajrOnly && prayerKey !== 'Fajr') return { id: 'rafeeq_family_default_v2', sound: undefined, systemTone: true }
  const base = String(m.file || '').replace(/^adhan\//, '').replace(/\.ogg$/i, '')
  return { id: `rafeeq_adhan_${m.id}_v1`, sound: base, systemTone: false, muezzin: m }
}

export function adhanChannelFor(muezzinId, style = 'voice', prayerKey = 'Fajr', vib = true) {
  if (style === 'silent') return { id: withVibSuffix('rafeeq_adhan_silent_v3', vib), sound: undefined }
  const s = adhanSoundFor(muezzinId, style, prayerKey)
  // A system-tone alert uses the default channel (sound undefined = the phone's tone).
  if (s.systemTone) return { id: withVibSuffix('rafeeq_family_default_v2', vib), sound: undefined }
  return { id: withVibSuffix(s.id, vib), sound: s.sound }
}

/** Channel for general/family app notifications; respects default system tone. */
export function appToneChannelFor(toneId='default',vib=true){
  const t=APP_TONES.find(x=>x.id===toneId)||APP_TONES.find(x=>x.id==='default')||APP_TONES[0]
  if(!t||t.id==='default'||!t.raw)return {id:withVibSuffix('rafeeq_family_default_v2',vib),sound:undefined}
  return {id:withVibSuffix(t.channelId,vib),sound:String(t.raw||'').replace(/\.mp3$/i,'')}
}

export const ADHAN_STYLES=[
  {id:'voice',label:'تنبيه صوتي باسم الصلاة'},
  {id:'silent',label:'تنبيه صامت'}
]

export const SMART_NOTIF_CATEGORIES=[
  {key:'smartAdhkar',label:'أذكار الصباح والمساء والنوم والجمعة',sub:'تذكير يومي بأذكار الصباح والمساء والنوم وسورة الكهف'},
  {key:'smartFasting',label:'صيام الاثنين والخميس والأيام البيض',sub:'تذكير ليلة الصيام بفضل صيام التطوع'},
  ...(HEALTH_FEATURES?[{key:'smartFamily',label:'نصائح تربوية وصحة الأسرة والأطفال',sub:'إرشادات يومية لصحة طفلك والأسرة'}]:[]),
  {key:'smartServices',label:'تذكيرات المصالح والفواتير والخدمات',sub:'قراءة العداد وتجديد الأوراق الرسمية'},
  {key:'smartGeneral',label:'إشعارات عامة وتربوية ودينية',sub:'رسائل تحفيزية وأدعية مختارة من رفيق'}
]

export const DEFAULT_SMART_TEMPLATES=[
  {id:'adhkar_morning',cat:'smartAdhkar',enabled:true,hour:7,minute:30,weekday:0,prayerAnchor:'Fajr',title:'🌅 أذكار الصباح — نور وبركة ليومك',body:'ابدأ يومك بذكر الله وطمأنينة القلب (اضغط لفتح أذكار الصباح مباشرة).',targetTab:'worship',worshipIntent:{sub:'adhkar',cat:'أذكار الصباح'}},
  {id:'adhkar_evening',cat:'smartAdhkar',enabled:true,hour:16,minute:30,weekday:0,prayerAnchor:'Maghrib',title:'🌇 أذكار المساء — حصنك في مسائك',body:'ختام النهار بذكر الله راحة وسكينة (اضغط لفتح أذكار المساء).',targetTab:'worship',worshipIntent:{sub:'adhkar',cat:'أذكار المساء'}},
  {id:'adhkar_sleep',cat:'smartAdhkar',enabled:false,hour:22,minute:30,weekday:0,title:'🌙 أذكار قبل النوم والملك',body:'اختم يومك بأذكار النوم والوضوء قبل المنام.',targetTab:'worship',worshipIntent:{sub:'adhkar',cat:'أذكار النوم والاستيقاظ'}},
  {id:'fasting_mon',cat:'smartFasting',enabled:true,hour:20,minute:30,weekday:1,title:'🌿 تذكير بصيام غدٍ الاثنين',body:'غداً الاثنين يوم تُعرض فيه الأعمال على الله، هنيئاً للصائمين.',targetTab:'worship',worshipIntent:{sub:'prayers'}},
  {id:'fasting_thu',cat:'smartFasting',enabled:true,hour:20,minute:30,weekday:4,title:'🌿 تذكير بصيام غدٍ الخميس',body:'غداً الخميس سنة نبوية مباركة في الصيام، نذكّرك بنيّة الصيام والسحور.',targetTab:'worship',worshipIntent:{sub:'prayers'}},
  {id:'friday_kahf',cat:'smartAdhkar',enabled:true,hour:9,minute:30,weekday:6,title:'📖 جمعة مباركة — نور سورة الكهف',body:'من قرأ سورة الكهف يوم الجمعة أضاء له من النور ما بين الجمعتين (اضغط لفتح ص 293).',targetTab:'worship',worshipIntent:{sub:'quran',page:293}},
  // No adhkar category here: ADHKAR_CATS has no salawat set, and the press must not land on a
  // category the notice never names (it opened «الاستخارة وأدعية الحاجة والفرج» while the words say
  // salawat and du'a). With no intent the press opens the worship section itself, and the notice's
  // own words stay exactly as they are (Ahmed's call, 09/12/2026: no new religious content).
  {id:'friday_salawat',cat:'smartGeneral',enabled:true,hour:15,minute:30,weekday:6,title:'✨ ساعة استجابة يوم الجمعة',body:'أكثروا من الصلاة على النبي ﷺ والدعاء في آخر ساعة من عصر الجمعة.',targetTab:'worship'},
  ...(HEALTH_FEATURES?[{id:'family_daily_tip',cat:'smartFamily',enabled:true,hour:13,minute:0,weekday:0,title:'👨‍👩‍👧 نصيحة رفيق التربوية والصحية',body:'متابعة جدول تطعيمات ونمو طفلك وشرب الماء بانتظام يحميه ويقوّي مناعته.',targetTab:'family'}]:[]),
  {id:'services_tip',cat:'smartServices',enabled:true,hour:18,minute:0,weekday:0,title:'📋 خدماتك وفواتيرك بدون طوابير',body:'راجع خطوات وأوراق المصالح الحكومية أو احسب فاتورة الكهرباء والمياه من رفيق.',targetTab:'services'}
]

export const DEFAULT_NOTIF_PREFS={
  prayers:{Fajr:'adhan',Dhuhr:'adhan',Asr:'adhan',Maghrib:'adhan',Isha:'adhan'},
  adhanStyle:'voice',
  // Default is the phone's system default tone (9 Dec 2026): a full adhan sounds only when the
  // person picks one. 'cairo_abdulbasit' was the old default and names no muezzin that ships.
  muezzin:'default',
  duaAfterAdhan:false,
  appTone:'default',
  vibration:true,
  fasting:true,
  family:true,
  general:true,
  renewalReminders:false,
  smartAdhkar:'silent',
  smartFasting:'silent',
  smartFamily:'off',
  smartServices:'off',
  smartGeneral:'off',
  quietHours:{enabled:true,from:'23:00',to:'06:30'}
}

// Reminders the user sets up himself (medicine, vaccines, documents) and prayer times are never
// limited by these rules. Advice, tips and promotions are opt-in, capped per day and held back
// during quiet hours.
export const MAX_ADVICE_PER_DAY=3
const ADVICE_PRIORITY={smartAdhkar:1,smartFasting:2,smartServices:3,smartFamily:4,smartGeneral:5}

// Which advice templates stay scheduled. Rank each template against the others that fire on
// the same weekdays and keep it only if it is inside the daily cap on all of its days.
export function pickAdviceTemplates(list,max=getAdvicePolicy().maxPerDay){
  const rows=list.map((tpl,idx)=>({tpl,idx,pr:ADVICE_PRIORITY[tpl?.cat||'smartGeneral']||5,days:Number(tpl?.weekday)>=1&&Number(tpl?.weekday)<=7?[Number(tpl.weekday)]:[1,2,3,4,5,6,7]}))
  const keep=new Set()
  for(const r of rows){
    const ok=r.days.every(d=>{
      const day=rows.filter(o=>o.days.includes(d)).sort((a,b)=>a.pr-b.pr||a.idx-b.idx)
      return day.indexOf(r)<max
    })
    if(ok)keep.add(r.idx)
  }
  return list.filter((_,i)=>keep.has(i))
}

const NOTIF_MIGRATION_KEY='rfq_notif_migrated_v2_10'
// One time, on first launch of this version: advice categories become opt-in again.
// Prayer settings and the user's own reminders are left as they were.
function migrateNotifPrefs(p){
  try{
    if(localStorage.getItem(NOTIF_MIGRATION_KEY))return p
    localStorage.setItem(NOTIF_MIGRATION_KEY,'1')
    const next={...p,smartFamily:'off',smartServices:'off',smartGeneral:'off',quietHours:p.quietHours||DEFAULT_NOTIF_PREFS.quietHours}
    localStorage.setItem(KEY,JSON.stringify(next))
    return next
  }catch{return p}
}

function adviceDefaultsFromPolicy(){
  const pol=getAdvicePolicy()
  return {quietHours:pol.quiet,...pol.categoryDefaults}
}

export function getNotifPrefs(){
  const remote=getRemoteAudioConfig()
  const defStyle=remote.defaultPrayerStyle==='silent'?'silent':'voice'
  const defTone=APP_TONES.some(t=>t.id===remote.defaultAppTone)?remote.defaultAppTone:'default'
  try{
    const raw=localStorage.getItem(KEY)
    if(!raw)return {...DEFAULT_NOTIF_PREFS,...adviceDefaultsFromPolicy(),adhanStyle:defStyle,appTone:defTone}
    const p=migrateNotifPrefs(JSON.parse(raw))
    const style=p.adhanStyle==='silent'?'silent':'voice'
    const tone=APP_TONES.some(t=>t.id===p.appTone)?p.appTone:defTone
    return{
      prayers:{...DEFAULT_NOTIF_PREFS.prayers,...(p.prayers||{})},
      adhanStyle:style,
      // An unknown or legacy muezzin id (e.g. 'cairo_abdulbasit') falls back to the default tone,
      // never to a voice file the person did not pick.
      muezzin:(p.muezzin === 'default' || findMuezzin(p.muezzin)) ? p.muezzin : 'default',
      duaAfterAdhan:p.duaAfterAdhan===true,
      appTone:tone,
      vibration:p.vibration!==undefined?!!p.vibration:true,
      fasting:p.fasting!==undefined?!!p.fasting:true,
      family:p.family!==undefined?!!p.family:true,
      general:p.general!==undefined?!!p.general:true,
      renewalReminders:p.renewalReminders===true,
      quietHours:p.quietHours&&typeof p.quietHours==='object'?p.quietHours:adviceDefaultsFromPolicy().quietHours,
      smartAdhkar:['sound','silent','off'].includes(p.smartAdhkar)?p.smartAdhkar:getAdvicePolicy().categoryDefaults.smartAdhkar,
      smartFasting:['sound','silent','off'].includes(p.smartFasting)?p.smartFasting:(p.fasting===false?'off':getAdvicePolicy().categoryDefaults.smartFasting),
      smartFamily:['sound','silent','off'].includes(p.smartFamily)?p.smartFamily:getAdvicePolicy().categoryDefaults.smartFamily,
      smartServices:['sound','silent','off'].includes(p.smartServices)?p.smartServices:getAdvicePolicy().categoryDefaults.smartServices,
      smartGeneral:['sound','silent','off'].includes(p.smartGeneral)?p.smartGeneral:getAdvicePolicy().categoryDefaults.smartGeneral
    }
  }catch{
    return {...DEFAULT_NOTIF_PREFS,adhanStyle:defStyle,appTone:defTone}
  }
}

export function saveNotifPrefs(prefs){
  try{localStorage.setItem(KEY,JSON.stringify(prefs))}catch{}
  if(typeof window!=='undefined')window.dispatchEvent(new Event('rfq_notification_prefs'))
}


export function isWithinQuietHours(hour, minute, qh) {
  if (!qh?.enabled) return false
  const [fh, fm] = String(qh.from || '23:00').split(':').map(Number)
  const [th, tm] = String(qh.to || '07:00').split(':').map(Number)
  if (![fh, fm, th, tm].every(Number.isFinite)) return false
  const cur = (Number(hour) || 0) * 60 + (Number(minute) || 0)
  const start = fh * 60 + fm
  const end = th * 60 + tm
  if (start === end) return false
  return start < end ? (cur >= start && cur < end) : (cur >= start || cur < end)
}

