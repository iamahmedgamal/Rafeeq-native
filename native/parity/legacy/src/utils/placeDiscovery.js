import {hasCatalogCoordinates} from './catalogBrowse.js'
import {isValidHttpsUrl,isValidIsoDate} from './dataValidation.js'
export function placePinVerified(place,now=Date.now()){
 const date=place?.coordinateVerifiedAt
 return place?.coordinatesVerified===true&&hasCatalogCoordinates(place)&&isValidHttpsUrl(place.coordinateSourceUrl)&&isValidIsoDate(date)&&Date.parse(date)<=now&&now-Date.parse(date)<=180*86400000
}
export function placeMapUrl(place){
 if(placePinVerified(place))return `https://www.google.com/maps/dir/?api=1&destination=${place.lat},${place.lng}`
 return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent([place?.name,place?.address,place?.area,place?.gov].filter(Boolean).join(' '))}`
}
// 9 Dec (Ahmed, item 21): no more «search the map» buttons. Where a row carries coordinates the button
// opens the maps app straight at those coordinates, verified or not — the unverified warning rides
// alongside the button, it is not a reason to send the reader to search. No coordinates: no button
// (null), never a name search. placeMapUrl above keeps its old search fallback only because the
// place-discovery tests pin it and NearestOffice still uses it; new buttons use this one.
export function placeDirectMapUrl(place){
 if(!hasCatalogCoordinates(place))return null
 return `https://www.google.com/maps/dir/?api=1&destination=${place.lat},${place.lng}`
}
// What the screen may say about a pin. `source` is the display label stamped on the data rows
// (places.js / schools.js / schoolsEgyptSchoolsInfo.js): every pin is unverified until a source
// documents it, and a future verification must set coordinatesVerified:true AND replace the source.
export function placeCoordinateStatus(place){
 const verified=placePinVerified(place)
 return {verified,source:verified?(place.coordinateSource||'موثّق'):(place.coordinateSource||'غير موثّق — يحتاج توثيق')}
}
// The offices list has a count above it and the rows under it. A governorate chip narrows the rows, so the count
// states the rows the view actually holds and, when a filter hides some, the total it was narrowed from. A count
// that keeps printing the unfiltered total while the list shows a filtered 11 is the header arguing with the list.
export function officesToggleLabel(shown,total){
 const s=Number.isFinite(shown)?shown:0,t=Number.isFinite(total)?total:0
 return s<t?`كل المكاتب (${s} من ${t})`:`كل المكاتب (${t})`
}
export function nearestPlace(list,lat,lng){
 const rad=x=>x*Math.PI/180
 return (Array.isArray(list)?list:[]).filter(hasCatalogCoordinates).map(p=>{const dlat=rad(Number(p.lat)-lat),dlng=rad(Number(p.lng)-lng),a=Math.sin(dlat/2)**2+Math.cos(rad(lat))*Math.cos(rad(Number(p.lat)))*Math.sin(dlng/2)**2;return {p,km:6371*2*Math.atan2(Math.sqrt(a),Math.sqrt(1-a))}}).sort((a,b)=>a.km-b.km)[0]||null
}
