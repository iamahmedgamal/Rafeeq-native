import * as T from './transit.js'
import fs from 'fs'
const {METRO_LINES,METRO_STATIONS,LRT_AND_MONORAIL,TRAIN_STATIONS,TRAIN_CLASSES,TRAINS,TRANSIT_SOURCES,BRT_ROUTE,MICROBUS_HUBS,PUBLIC_BUSES,METRO_SUBSCRIPTIONS,INTERCITY_BUSES,CTA_EPAYMENT_FARES,GIZA_INTERNAL_SERVICE_SHEET,CTA_STUDENT_NOTE}=T
const data={TRANSIT_SOURCES,METRO_LINES,METRO_STATIONS,LRT_AND_MONORAIL,TRAIN_STATIONS,TRAIN_CLASSES,TRAINS,BRT_ROUTE,MICROBUS_HUBS,PUBLIC_BUSES,METRO_SUBSCRIPTIONS,INTERCITY_BUSES,CTA_EPAYMENT_FARES,GIZA_INTERNAL_SERVICE_SHEET,CTA_STUDENT_NOTE}
fs.writeFileSync('transit_data.json',JSON.stringify(data))
// fixtures
const names=[...new Set(Object.values(METRO_LINES).flatMap(l=>[...l.stations,...(l.branch||[])]))]
const metro=[]
let n=0
for(let i=0;i<names.length;i+=1)for(let j=0;j<names.length;j+=3){ // dense sample
  for(const l4 of [false,true]){const r=T.solveMetroRoute(names[i],names[j],l4);metro.push({a:names[i],b:names[j],l4,r})}}
const brt=[];const bs=BRT_ROUTE.stations
for(let i=0;i<bs.length;i++)for(let j=0;j<bs.length;j++)brt.push({a:bs[i],b:bs[j],r:T.solveBrtRoute(bs[i],bs[j])})
const lrt=[]
for(const net of LRT_AND_MONORAIL){const s=net.stations.map(x=>x.name);for(let i=0;i<s.length;i++)for(let j=0;j<s.length;j++)lrt.push({id:net.id,a:s[i],b:s[j],r:T.solveLrtOrMonorailRoute(net.id,s[i],s[j])})}
lrt.push({id:'nope',a:'x',b:'y',r:null})
fs.writeFileSync('fx_solvers.json',JSON.stringify({metro,brt,lrt}))
console.log(metro.length,brt.length,lrt.length,Object.keys(data).map(k=>k+':'+(Array.isArray(data[k])?data[k].length:typeof data[k])).join(' '))
