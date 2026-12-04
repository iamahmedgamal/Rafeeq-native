import * as T from './transit.js'
import {routePriceLabel,routePriceValid} from './routePrice.js'
import {normalizeTransitHub,hubMatchesCity,hubMatchesSearch} from './transitHubs.js'
import * as M from './transitModeration.js'
import {metroRouteLegs} from './metroPresentation.js'
import {catalogSearchKey,hasCatalogCoordinates,trainDeparturePeriod,trainLeg} from './catalogBrowse.js'
import {nearestAcross,distanceLabel,haversineKm,mapsDirectionsUrl} from './nearest.js'
import {dmy} from './dateFormat.js'
import fs from 'fs'
const out={}
const prices=[...T.TRAINS,...T.INTERCITY_BUSES,{startFrom:50,priceTravelDate:'2026-12-05',priceFetchedAt:'2026-12-01',priceClass:'VIP'},{startFrom:'45',priceTravelDate:'2026-12-05',priceFetchedAt:'2026-12-01'},{startFrom:0,priceTravelDate:'2026-12-05',priceFetchedAt:'2026-12-01'},{startFrom:12.5,priceTravelDate:'2026-12-05',priceFetchedAt:'2026-12-01'},{startFrom:'x',priceTravelDate:'2026-12-05',priceFetchedAt:'2026-12-01'},{startFrom:20,priceTravelDate:'bad',priceFetchedAt:'2026-12-01'},{},{startFrom:null},{startFrom:10,priceTravelDate:'2026-12-05',priceFetchedAt:'2026-12-01',priceClass:''}]
out.prices=prices.map(r=>({r,label:routePriceLabel(r),valid:routePriceValid(r)}))
const hubsIn=[...T.MICROBUS_HUBS,{id:'x',area:'مدينة نصر',lines:['a',3,'b']},{city:'الجيزة',routes:'no'},null,{}]
const cities=['الكل',...new Set(T.MICROBUS_HUBS.flatMap(h=>[h.city,h.area]).filter(Boolean))].slice(0,12)
const qs=['','  ','ترام','رمسيس','A','مدينة','1','الجيزة ']
out.hubs=hubsIn.map((h,i)=>({h,i,n:normalizeTransitHub(h,i),c:cities.map(c=>hubMatchesCity(normalizeTransitHub(h,i),c)),s:qs.map(q=>hubMatchesSearch(normalizeTransitHub(h,i),q))}))
out.hubQ={cities,qs}
out.mod={vote:[['r1',2,'u'],['r1',undefined,'u'],['r1',0,'u'],['r1','3','u'],['r',1.5,'u']].map(a=>[a,M.makeVoteId(...a)]),
 status:[],can:[],fare:[]}
for(const s of ['unconfirmed','verified','rejected','stale',undefined])for(const c of [0,1,3,5])for(const r of [0,1,2,3])out.mod.status.push([s??null,c,r,M.computeNextRouteStatus(s,c,r)])
for(const l of [null,0,1000,50000])for(const now of [1000,31000,60000])out.mod.can.push([l,now,M.canSubmitTransitAction(l,30000,now)])
out.mod.fareRows=[{fare:'5',fareReview:{verifiedAt:'x',evidence:'y',fare:'5'}},{fare:' 5 ',fareReview:{verifiedAt:'x',evidence:'y',fare:'5'}},{fare:5,fareReview:{verifiedAt:'x',evidence:'y',fare:'5'}},{fare:'5'},{fare:'',fareReview:{}},{fare:'6',fareReview:{verifiedAt:'x',evidence:'y',fare:'5'}},null].map(r=>[r,M.fareReviewed(r)])
const legs=JSON.parse(fs.readFileSync('fx_solvers.json')).metro.filter(x=>x.r).filter((_,i)=>i%7==0).map(x=>({steps:x.r.steps,legs:metroRouteLegs(x.r)}))
out.legs=legs
const keys=['أحمد','إبراهيم  آمن','مصر ١٢٣ ۴۵','مَدينة','ـطويل','ى ة','Ａbc','',null,'  x  y ','ٱلله']
out.keys=keys.map(k=>[k,catalogSearchKey(k)])
out.coords=[{lat:1,lng:2},{lat:'1.5',lng:' '},{lat:91,lng:0},{lat:'x',lng:0},{lat:90,lng:180},null,{lat:null,lng:1}].map(i=>[i,hasCatalogCoordinates(i)])
out.period=['06:00','5:59','12:00','17:59','18:00','٠٧:٣٠','12:00 ص','12:00 م','13:00 م','00:60','24:00','9:05 pm','x',null,'7:00 am','11:59 PM'].map(t=>[t,trainDeparturePeriod(t)??null])
const pairs=[]
for(const t of T.TRAINS){const s=t.stops||[];const c=[['الكل','الكل'],[s[0],'الكل'],['الكل',s[s.length-1]],[s[0],s[s.length-1]],[s[s.length-1],s[0]],['x','الكل'],[s[1],s[s.length-1]]];for(const [f,to] of c)pairs.push({t,f,to,r:trainLeg(t,f,to)})}
out.legsT=pairs.map(p=>({t:p.t,f:p.f,to:p.to,r:p.r}))
const pools=[{kind:'metro',label:'مترو',items:T.METRO_STATIONS},{kind:'train',label:'قطر',items:T.TRAIN_STATIONS},{kind:'brt',label:'brt',items:(T.BRT_ROUTE.stations||[]).map(n=>({name:n}))},{kind:'x',label:'x',items:[{name:'near',lat:'30.05',lng:'31.25'}]}]
out.pools=pools
out.near=[[30.05,31.25],[31.2,29.9],[26.8,30.8],[NaN,1],[30,31]].map(([a,b])=>({a,b,r:[[1,3],[2,5],[1,1]].map(([pk,tot])=>nearestAcross(pools,a,b,{perKind:pk,total:tot}).map(h=>({kind:h.kind,label:h.label,name:h.name,km:h.km,url:h.url}))) }))
out.dist=[0,0.0004,0.9996,0.5,1,1.25,1.05,12.349,12.35,NaN,2.675,0.0005].map(k=>[k,distanceLabel(k),distanceLabel(k,'en')])
out.dmy=['2026-12-05','x 2026-12-05 y','2026-12-05T10','12026-12-05','a2026-12-05b','2026-12-05 و 2025-01-02',''].map(s=>[s,dmy(s)])
out.hav=[[30,31,31,32],[0,0,0,0],[29.9,31.2,30.1,31.3]].map(a=>[a,haversineKm(...a),mapsDirectionsUrl(a[2],a[3])])
fs.writeFileSync('fx_logic.json',JSON.stringify(out,(k,v)=>typeof v==='number'&&!isFinite(v)?'NaN':v))
console.log('ok',Object.keys(out).join(','))
