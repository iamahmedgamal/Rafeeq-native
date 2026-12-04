import * as P from './cp_full/communityProfile.js'
import * as U from './cp_full/usernames.js'
import * as C from './cp_full/communityComments.js'
import * as S from './cp_full/communitySaved.js'
import * as E from './cp_full/postEditWindow.js'
import {filterPostsByRoom} from './cp_full/communityRooms.js'
import {communityFeedErrorText} from './cp_full/communityFeedError.js'
import {normalizeCommunityTags} from './cp_full/communityTags.js'
import {communityDeletePrompt} from './cp_full/communityDelete.js'
import * as Cos from './cp_full/cosmetics.js'
import {buildReport} from './cp_full/reportDraft.js'
import fs from 'fs'
const o={}
const names=['Ahmed Gamal','  X  Y ','أحمد','abc','ab_c-d!','UPPER_case_123','averyveryverylongusernamethatexceeds',null,undefined,'',' a b ','ADMIN','adm1n','supp0rt','r4feeq','rafeeq_x','___admin','aaa','abc123','0123','012','zzz','egypt','allah','mohamed_ali','user_5','1234567890','abcdefghijklmnopqrstuvwxyz','ab']
o.names=names.map(n=>({n,norm:P.normalizeUsername(n),res:U.isReservedUsername(n),stored:U.isStoredUsername(n),admin:U.adminUsername(n),cfg:U.isReservedUsername(n,['mohamed_ali',' User_5 '])}))
o.profU=[['abcde','abcde'],['AbCdE','abcde'],['abc',undefined],[undefined,'abcdef'],['abcdef','abcdef'],['x','abcdef'],[null,'abcdef'],['a b c d e f','zzz'],['averyveryverylongusernamethatexceeds','q'],['ab','ab']].map(([r,c])=>({r:r===undefined?'__undef':r,c:c===undefined?null:c,out:U.profileUsername(r,c)}))
const texts=['','hi @ahmed and @Bob_1','@a@b','x@y.com','@averyveryverylongusernamethatexceeds_____________________________________________','@one @two @three @four @five @six @one','مرحبا @ahmed!','@ahmed@','(@abc) @_x @1','email me@home @ok',null,undefined]
o.mentions=texts.map(t=>({t,r:U.usernameMentions(t===undefined?undefined:t)}))
o.mentions.forEach((m,i)=>{if(texts[i]===undefined)m.t='__undef'})
o.tiers=[-5,0,24,25,74,75,199,200,499,500,10000,'x',null,undefined,12.7].map(p=>[p??null,P.getTierForPoints(p).id])
o.fmt=[0,1,999,999.5,1000,1099,1100,1500,12345,1e6,-3,'x',null,undefined,1999.9,9999,10000,10049].map(n=>[n??null,P.formatPoints(n)])
const stats=[{},{postsCount:1},{commentsCount:5,manualBadges:['x','first_post']},{bestAnswersCount:1,likesReceived:10,points:200,isPro:true},{manualBadges:'no',postsCount:2}]
o.badges=stats.map(s=>[s,P.computeEarnedBadges(s)])
const uids=['','abc','uid_12345','Zz9','عربي','a'.repeat(40)]
o.defAv=uids.map(u=>[u,P.pickDefaultAvatar(u).id])
o.sugg=[['Ahmed Gamal','a@b.com','uidABCD1234',5,false],['','john.doe@x.com','u1',5,false],['','','',5,false],['Al','xx@y','AbCd',5,true],['averylongnamewithmorethan16','','abc',5,false],['ab','','uid-xyz9',3,false],['Ahmed','a@b','',5,false]].filter(a=>a[2]!=='').map(a=>[a,P.suggestUsername(...a)])
// comments
const mkdoc=(id,data)=>({id,data:()=>data})
const raw=[['c1',{status:'active',text:'a'}],['c2',{status:'active',parentCommentId:'c1'}],['c3',{status:'active',parentCommentId:'c2'}],['c4',{status:'hidden'}],['c5',{status:'active',deletedByUser:true}],['c6',{status:'active',parentCommentId:'zz'}],['c7',{status:'active',parentCommentId:'c7'}],['c8',{status:'active',parentCommentId:'c1'}]]
const docs=[];for(let i=0;i<30;i++)docs.push(mkdoc('d'+i,{status:i%7==0?'hidden':'active',parentCommentId:i>3&&i%3==0?'d'+(i-1):undefined}))
const rawDocs=raw.map(([id,d])=>mkdoc(id,d))
o.commentPageIn=[docs,rawDocs,docs.slice(0,25),[]].map(ds=>({docs:ds.map(d=>({id:d.id,data:d.data()})),r:(()=>{const p=C.commentPage(ds);return {rows:p.rows,cursor:p.cursor?p.cursor.id:null,hasMore:p.hasMore}})()}))
const rows=C.commentPage(rawDocs).rows
o.threads={rows,r:C.commentThreads(rows)}
const th2=C.commentPage(docs).rows;o.threads2={rows:th2,r:C.commentThreads(th2)}
// saved
const bm=[['b1',{postId:'p1'}],['b2',{postId:'bad id'}],['b3',{postId:5}],['b4',{postId:'p_2-x'}],['b5',{}],['b6',{postId:'p1'}]]
o.savedIn=bm.map(([id,d])=>({id,d}))
const sp=S.savedBookmarkPage(bm.map(([id,d])=>mkdoc(id,d)));o.saved={checked:sp.checked,entries:sp.entries,cursor:sp.cursor?.id??null,hasMore:sp.hasMore}
o.merge=[[[{id:'a',v:1},{id:'b',v:1}],[{id:'b',v:2},{id:'c',v:3}]],[[],[]],[[{id:'a'}],[{id:'a',x:1}]]].map(([a,b])=>({a,b,r:S.mergeSavedPosts(a,b)}))
// edit window
const now=1_800_000_000_000
const cr=[null,undefined,0,now,now-60000,now-15*60000,now-15*60000-1,now+60000,now+60001,{seconds:(now-1000)/1000},{seconds:now/1000+500},'2027-01-15T08:00:00Z','garbage',{toDate:()=>new Date(now-5000)}]
o.edit=cr.map((c,i)=>({c:c&&typeof c.toDate==='function'?{__toDateMs:now-5000}:c??null,idx:i,now,free:E.postEditAllowed(c,false,now),pro:E.postEditAllowed(c,true,now)}))
o.rooms=[[[{room:'a'},{room:'b'},{},null,{room:'a',x:1}],'all'],[[{room:'a'},{room:'b'},{}],'a'],[[{room:'a'}],''],[[{room:'a'}],undefined],[[{room:'a'}],'zz']].map(([p,f])=>({p,f:f===undefined?'__undef':f,r:filterPostsByRoom(p,f)}))
o.feedErr=[['failed-precondition',false],['permission-denied',false],['unavailable',false],['x',false],[undefined,false],['failed-precondition',true],['permission-denied',true],['unavailable',true],['other',true]].map(([c,en])=>[c??null,en,communityFeedErrorText(c,en)])
o.tags=[[null],[[{id:'ab',label:'x'},{id:'ab',label:'dup'},{id:'a',label:'short'},{id:'ok_1',label:'  '},{id:'good-2',label:'y'.repeat(60),color:'c'},{id:'bad id',label:'z'},null,{label:'noid'}]],[[]],[Array.from({length:40},(_,i)=>({id:'t'+i+'x',label:'L'+i}))],['str']].map(([a])=>({a:a??null,r:P&&normalizeCommunityTags(a)}))
const dp=[['post','hello'],['comment','  hi\nthere  '],['post',''],['post','x'.repeat(100)],['post',null],['post','y'.repeat(70)],['post','z'.repeat(71)]]
o.del=dp.map(([t,p])=>[t,p,communityDeletePrompt(t,p)])
const jpeg='data:image/jpeg;base64,/9j/'+'A'.repeat(100)
o.avImg=[jpeg,jpeg+'==',jpeg+'===','data:image/png;base64,/9j/AAAA',null,5,'data:image/jpeg;base64,/9j/'+'A'.repeat(40000),'data:image/jpeg;base64,/9j/ab c','DATA:IMAGE/JPEG;BASE64,/9J/AAAA'].map(v=>[v,Cos.validAvatarImage(v)])
const nowC=1_800_000_000_000
const fut=new Date(nowC+86400000).toISOString(),past=new Date(nowC-86400000).toISOString()
const profs=[{},{isPro:true,proAppearanceUntil:fut,avatarId:'av_5',frameId:'gold',nameColor:'#fff',badges:['pro_supporter','pro_leader','first_post']},{isPro:true,proAppearanceUntil:past,avatarId:'av_5',frameId:'gold',badges:['pro_supporter','first_post']},{avatarId:'av_5',frameId:'gold',avatarRewardUntil:fut,frameRewardUntil:past,badges:'x'},{isPro:true,proAppearanceUntil:fut,avatarId:'av_vip_1',frameId:'vip_royal'},{avatarId:'av_1',frameId:'emerald'},{avatarId:'nope',frameId:'nope'}]
o.appear=profs.map(p=>({p,now:nowC,r:Cos.publicAppearance(p,nowC)}))
o.report=[{},{text:'abc'},{text:'  hello   world  \r\n\n\n\nbye ',kind:'bug',appVersion:'2.10.53'},{text:'x'.repeat(1000),kind:'zzz',appVersion:'v'.repeat(50)},{text:null},{text:'12345',kind:'idea'}].map(a=>({a,r:buildReport(a)}))
o.ids={av:P.AVATARS.map(a=>a.id)}
fs.writeFileSync('fx_comm.json',JSON.stringify(o,(k,v)=>v===undefined?'__undef':v))
console.log('ok')
