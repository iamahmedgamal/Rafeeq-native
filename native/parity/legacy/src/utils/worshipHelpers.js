import { localDateKey, prayerInstant } from './prayerCalendar.js'

const KAABA={lat:21.4225,lng:39.8262}

export function calcQiblaAngle(lat,lng){
  const r=d=>(d*Math.PI)/180
  const deg=rad=>(rad*180)/Math.PI
  const dLng=r(KAABA.lng-lng)
  const phi1=r(lat),phi2=r(KAABA.lat)
  const y=Math.sin(dLng)*Math.cos(phi2)
  const x=Math.cos(phi1)*Math.sin(phi2)-Math.sin(phi1)*Math.cos(phi2)*Math.cos(dLng)
  const brng=Math.round((deg(Math.atan2(y,x))+360)%360)
  const dirs=['شمال','شمال شرق','شرق','جنوب شرق','جنوب','جنوب غرب','غرب','شمال غرب']
  const dirLabel=dirs[Math.round(brng/45)%8]
  return{degrees:brng,dirLabel}
}

export function getFastingReminder(hijriDateStr='',now=new Date(),timezone){
  const parts=String(hijriDateStr||'').split('-').map(Number)
  const hDay=parts[0]||0,hMonth=parts[1]||0
  const wd=timezone?new Date(localDateKey(now,timezone)+'T12:00:00Z').getUTCDay():now.getDay() // 0=Sun, 1=Mon, 3=Wed, 4=Thu

  if(hMonth===9)return{title:'شهر رمضان المبارك',detail:'نسأل الله أن يتقبل صيامكم وقيامكم.',kind:'ramadan'}
  if(hMonth===12&&hDay===9)return{title:'صيام يوم عرفة',detail:'يكفّر السنة الماضية والباقية بإذن الله.',kind:'arafah'}
  if((hMonth===12&&hDay>=10&&hDay<=13)||(hMonth===10&&hDay===1))return null
  if(hMonth===1&&hDay===10)return{title:'صيام يوم عاشوراء',detail:'يكفّر السنة الماضية، ويُستحب صيام تاسوعاء أو الحادي عشر معه.',kind:'ashura'}
  if(hMonth===1&&hDay===9)return{title:'تاسوعاء (وغداً عاشوراء)',detail:'فرصة لصيام يومي تاسوعاء وعاشوراء.',kind:'ashura'}
  if([13,14,15].includes(hDay))return{title:`الأيام البيض (${hDay} هجرياً)`,detail:'من صيام ثلاثة أيام من كل شهر، كصيام الدهر.',kind:'white'}
  if(hDay===12)return{title:'غداً بداية الأيام البيض (13 هجرياً)',detail:'ذكّر نفسك بصيام 13 و14 و15 من الشهر الهجري.',kind:'white'}
  if(wd===1||wd===4)return{title:wd===1?'صيام الاثنين':'صيام الخميس',detail:'تُعرض الأعمال يومي الاثنين والخميس.',kind:'sunnah'}
  if(wd===0||wd===3)return{title:wd===0?'صيام غدًا الاثنين':'صيام غدًا الخميس',detail:'سُنة مستحبة — انوِ الصيام قبل الفجر.',kind:'sunnah',tomorrow:true}
  return null
}

const PRAYER_LIST=[
  ['Fajr','الفجر'],
  ['Dhuhr','الظهر'],
  ['Asr','العصر'],
  ['Maghrib','المغرب'],
  ['Isha','العشاء']
]

function parseMins(hhmm){
  const m=String(hhmm||'').match(/(\d{1,2}):(\d{2})/)
  if(!m)return null
  const hours = Number(m[1]), minutes = Number(m[2])
  return hours < 24 && minutes < 60 ? hours * 60 + minutes : null
}

export function getNextPrayer(timings,now=new Date(),tomorrowTimings=timings){
  if(!timings)return null
  const cur=now.getHours()*60+now.getMinutes()
  for(const [k,label] of PRAYER_LIST){
    const pm=parseMins(timings[k])
    if(pm!==null&&pm>cur)return{key:k,label,time:timings[k],minsLeft:pm-cur}
  }
  const fajr=parseMins(tomorrowTimings?.Fajr)
  if(fajr!==null)return{key:'Fajr',label:'الفجر',time:tomorrowTimings.Fajr,minsLeft:(24*60-cur)+fajr}
  return null
}

export function formatDateKey(d=new Date()){
  const y=d.getFullYear(),m=String(d.getMonth()+1).padStart(2,'0'),day=String(d.getDate()).padStart(2,'0')
  return `${y}-${m}-${day}`
}

export function getMonthPrayerCalendar(log={},year,month){
  const first=new Date(year,month,1)
  const daysInMonth=new Date(year,month+1,0).getDate()
  const cells=[]
  for(let d=1;d<=daysInMonth;d++){
    const key=`${year}-${String(month+1).padStart(2,'0')}-${String(d).padStart(2,'0')}`
    const dayObj=log[key]||{}
    const done=PRAYER_LIST.filter(([k])=>!!dayObj[k]).length
    cells.push({day:d,key,done,total:5})
  }
  return{startWeekday:first.getDay(),cells}
}

export function getPrayerIntervalProgress(timings, now = new Date(), tomorrowTimings = timings) {
  if (!timings) return null
  const cur = now.getHours() * 60 + now.getMinutes()
  const mins = PRAYER_LIST.map(([k, label]) => ({ k, label, m: parseMins(timings[k]) })).filter(x => x.m !== null)
  if (!mins.length) return null
  let nextIdx = mins.findIndex(x => x.m > cur)
  let prev, next, elapsed, total
  if (nextIdx === -1) {
    prev = mins[mins.length - 1]
    const fajr = parseMins(tomorrowTimings?.Fajr)
    if (fajr === null) return null
    next = { k: 'Fajr', label: 'الفجر', m: fajr }
    elapsed = cur - prev.m
    total = (1440 - prev.m) + next.m
  } else if (nextIdx === 0) {
    prev = mins[mins.length - 1]
    next = mins[0]
    elapsed = (1440 - prev.m) + cur
    total = (1440 - prev.m) + next.m
  } else {
    prev = mins[nextIdx - 1]
    next = mins[nextIdx]
    elapsed = cur - prev.m
    total = next.m - prev.m
  }
  const pct = total > 0 ? Math.max(0, Math.min(100, Math.round((elapsed / total) * 100))) : 0
  const minsLeft = Math.max(0, total - elapsed)
  const urgencyColor = pct >= 85 ? '#DC2626' : pct >= 65 ? '#EA580C' : pct >= 40 ? '#F59E0B' : '#10B981'
  return { prevLabel: prev.label, nextLabel: next.label, nextKey: next.k, nextTime: nextIdx === -1 ? tomorrowTimings.Fajr : timings[next.k], minsLeft, pct, urgencyColor }
}


export function getDatedPrayerState(snapshot, calendar, now = new Date()) {
  const days = new Map()
  const timezone = snapshot?.timezone || calendar?.find?.(day => day?.timezone)?.timezone || 'Africa/Cairo'
  const todayKey = localDateKey(now, timezone)
  const date = Date.parse(`${todayKey}T00:00:00Z`)
  const nearbyKeys = [-1, 0, 1].map(offset => new Date(date + offset * 86400000).toISOString().slice(0, 10))
  if (Array.isArray(calendar)) {
    for (const day of calendar) {
      if (day?.timings && nearbyKeys.includes(day.dateKey)) days.set(day.dateKey, day)
    }
  }
  if (snapshot?.timings && nearbyKeys.includes(snapshot.dateKey)) days.set(snapshot.dateKey, snapshot)

  const prayers = [...days.values()].flatMap(day => PRAYER_LIST.map(([key, label]) => ({
    key, label, dateKey: day.dateKey, time: day.timings[key],
    at: prayerInstant(day.dateKey, day.timings[key], day.timezone || timezone)
  }))).filter(prayer => prayer.at).sort((a, b) => a.at - b.at)
  const upcoming = prayers.find(prayer => prayer.at > now)
  const previous = prayers.filter(prayer => prayer.at <= now).pop()
  const next = upcoming ? { ...upcoming, minsLeft: Math.ceil((upcoming.at - now) / 60000) } : null
  const pct = next && previous ? Math.round(100 * (now - previous.at) / (next.at - previous.at)) : null
  const urgencyColor = pct >= 85 ? '#DC2626' : pct >= 65 ? '#EA580C' : pct >= 40 ? '#F59E0B' : '#10B981'
  return {
    todayKey, timezone, today: days.get(todayKey), next,
    progress: pct === null ? null : { nextLabel: next.label, minsLeft: next.minsLeft, pct, urgencyColor }
  }
}
