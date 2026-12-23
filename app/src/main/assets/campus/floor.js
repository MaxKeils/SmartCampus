// Plan geometry and interactive controls, derived from the approved Хвоя indoor map.
connect((options,send,receive)=>{

"use strict";
// Start fetching the two UI fonts (Cyrillic and Latin subsets) before building the SVG.
const fonts = Promise.allSettled(['Golos','Geologica'].map(face=>document.fonts.load('600 16px '+face,'А0')))
const $=s=>document.querySelector(s),$$=s=>[...document.querySelectorAll(s)],ns='http://www.w3.org/2000/svg'
const ic=(i,w=20)=>`<svg aria-hidden="true" width="${w}" height="${w}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.95" stroke-linecap="round" stroke-linejoin="round"><use href="#ic${i}"/></svg>`
function btn(action,txt,cl='',label=''){return `<button type="button" data-act="${action}" class="${cl}"${label?' aria-label="'+label+'" title="'+label+'"':''}>${txt}</button>`}
const ib=(a,i,t)=>btn(a,ic(i),'ib',t)
const spots=options.spots
let whole=false,flat=false,step=-1,open=false,W,H,projection,tx=0,ty=0,scale=1,baseScale=1
const device=(width=W,height=H)=>width<740&&!(width>=510&&height<=510)
const stage=$('#stage'),canvas=$('#canvas'),plan=$('#plan'),markers=$('#marks')
const rnd=n=>Math.round(n*10)/10
let seed=47
const random=()=>{seed=(Math.imul(seed,1664525)+1013904223)>>>0;return seed/4294967296}
function project(x,y,z=0,exact=false){
 const {co,si,ys,zs}=projection
 const u=co*x+si*y,v=(co*y-si*x)*ys-z*zs
 return exact?[u,v]:[rnd(u),rnd(v)]
}
function worldPoint(u,v,{co,si,ys}=projection){
 v/=ys
 return [co*u-si*v,si*u+co*v]
}
const xy=p=>project(...p).join(',')
const rect=(x,y,w,h,z=0)=>[[x,y,z],[x+w,y,z],[x+w,y+h,z],[x,y+h,z]]
const poly=(p,col,extra='')=>`<polygon points="${p.map(xy).join(' ')}" fill="${col}" ${extra}/>`
const tile=(x,y,w,h,c,z=0,extra='')=>poly(rect(x,y,w,h,z),c,extra)
function stroke(p,color,width,d=''){return `<polyline points="${p.map(xy).join(' ')}" fill="none" stroke="${color}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round" ${d}/>`}
function ellipse(x,y,z,rx,ry,col,extra=''){const [u,v]=project(x,y,z);return `<ellipse cx="${u}" cy="${v}" rx="${rx}" ry="${ry}" fill="${col}" ${extra}/>`}
function block(x,y,w,h,t,color='#fff',l='#abb6bf',r='#c6cfd8',z=0){
 const v=rect(x,y,w,h,z), u=rect(x,y,w,h,t+z)
 return (flat?'':poly([v[0],v[3],u[3],u[0]],l)+poly([v[3],v[2],u[2],u[3]],r))+poly(u,color)
}
const label=(x,y,name,size=11,c='#6c797c',z=0)=>{
 const [u,v]=project(x,y,z);return `<text x="${u}" y="${v}" font-size="${size}" text-anchor="middle" dominant-baseline="central" font-family="Onest, sans-serif" font-weight="720" fill="${c}">${name}</text>`
}
const groundContour=[[-306,343],[-161,343],[-161,552],[181,552],[181,530],[286,530],[286,428],[405,428],[405,531],[518,531],[518,560],[896,560],[896,542],[930,542],[930,412],[868,412],[868,267],[1042,267],[1042,686],[449,686],[449,746],[249,746],[249,684],[-306,684]]
// Координаты правого крыла следуют тактильной схеме. Общий план развёрнут и подогнан по лестницам и тамбуру.
let walls=[],floors=[],decor=[],trees=[]
function wall(x,y,X,Y,w=4,z=10){
 const x0=Math.min(x,X)-w/2,y0=Math.min(y,Y)-w/2
 walls.push([x0,y0,Math.abs(x-X)+w,Math.abs(y-Y)+w,z])
}
function hor(y,from,to,gaps=[],w=4,z=10){
 let x=from
 for(let g of gaps){if(!Array.isArray(g))g=[g-5.5,g+5.5];if(g[0]>x)wall(x,y,g[0],y,w,z);x=g[1]}
 if(x<to)wall(x,y,to,y,w,z)
}
function vert(x,from,to,gaps=[],w=4,z=10){
 let y=from
 for(let g of gaps){if(!Array.isArray(g))g=[g-5.5,g+5.5];if(g[0]>y)wall(x,y,x,g[0],w,z);y=g[1]}
 if(y<to)wall(x,y,x,to,w,z)
}
function zone(x,y,w,h,color){floors.push(tile(x,y,w,h,color))}
function add(x,y,g){decor.push([project(x,y)[1],g])}
function steps(x,y,w,h,n=8,side=false){
 zone(x,y,w,h,'#d7e0e5')
 for(let a=0;a<n;a++){
 let X=x+(side?w*a/n:0),Y=y+(side?0:h*a/n),sw=side?w/n:w,sh=side?h:h/n
 add(X+sw/2,Y+sh/2,block(X,Y,sw-.15,sh-.15,(n-a)*.82,'#fafbfb','#a5b4c4','#b5c3d1')+stroke([[X,Y,(n-a)*.82],side?[X,Y+sh,(n-a)*.82]:[X+sw,Y,(n-a)*.82]],'#b1bdc5',.65))
 }
}
function table(x,y,angle=0){
 let s=ellipse(x+1,y+2,0,9,5,'#a2763930')
 for(let t=0;t<4;t++){const a=t*1.571+angle,X=x+Math.cos(a)*9,Y=y+Math.sin(a)*9
 s+=block(X-2.5,Y-2.5,5,5,3.4,'#bd7740','#955128','#aa622e')}
 s+=ellipse(x,y,3,6.5,6.5*projection.ys,'#c78b46')+ellipse(x,y,5,6.5,6.5*projection.ys,'#fff7df')
 add(x,y,s)
}
function seats(x,y,n,m,w=14,g=12){
 for(let i=0;i<n;i++)for(let j=0;j<m;j++){
 let X=x+i*w,Y=y+j*g
 add(X,Y,block(X,Y,w-3,4.5,2.5,'#f4edff','#766cc2','#988cd3')+block(X+1,Y+5.5,w-5,3,2,'#9184d6','#766bc0','#7f74c9'))
 }
}
function plant(x,y){
 add(x,y,ellipse(x+1,y+2,0,6,4,'#31512822')+ellipse(x,y,2,4,3,'#ac8267')+ellipse(x,y,6,5,4.7,'#43865d')+ellipse(x-1,y-1,8,3,3,'#78b16b'))
}
function east(){
 // Вход и холл
 zone(249,685,200,61,'#e1eeff');zone(305,591,91,44,'#f6f8fa')
 hor(744,250,449,[],7,15);vert(250,686,744,[[694,736]],6,14);vert(449,686,744,[[694,736]],6,14)
 hor(683,181,449,[[271,280],[314,414]],7,15)
 for(const x of [337,363,392,418])wall(x,675,x,684,6,14)
 for(let x=265;x<440;x+=18)wall(x,742,x,744,2.5,14)
 zone(182,621,130,58,'#e0e7ed');vert(312,622,682,[],4);wall(280,659,280,682);hor(675,280,312,[295],3)
 // Аудитория 128, проходы по двум сторонам
 zone(286,428,119,130,spots[1].pad)
 hor(428,286,405,[],7,16);vert(286,428,591,[],7,16);vert(405,428,586,[],7,16)
 hor(558,285,405,[[294,310],[380,393]],3)
 zone(315,558,60,34,'#e1e5eb')
 vert(317,558,592,[],3);vert(376,558,592,[[568,581]],3);hor(592,316,375,[348],3);wall(346,572,346,592,2.4)
 for(let j=0;j<5;j++)add(347,453+j*9,block(294,453+j*9,103,7.6,5-j*.9,'#d6cff8','#b7ade7','#b8b1e4'))
 seats(300,455,3,5,14,9);seats(354,455,3,5,14,9)
 add(346,538,block(327,534,38,8,4,'#f3edff','#9e95d0','#a79ed5'))
 zone(183,530,103,61,'#e5e9f0')
 hor(530,181,286,[],6,14);vert(225,530,591,[],4);hor(591,180,296,[270],4)
 // Ближняя лестница
 zone(405,531,113,81,'#e0e7ec')
 hor(531,405,518,[487],7,15);vert(518,531,612,[598],6);vert(456,532,612,[588],6)
 hor(582,405,456,[],4);wall(422,584,422,610,4);hor(613,399,456,[414],5)
 hor(554,456,518,[487],3);steps(462,566,21,28);steps(490,566,22,28)
 // Коридор и учебные помещения
 hor(561,518,895,[],7,15)
 zone(518,561,369,53,'#e1e7ee')
 zone(423,635,615,50,'#dfe7ee')
 for(let x of [550,576,655,681,731,755,780,814,835,889])vert(x,563,x===780?594:x===814?593:613,[],3.2)
 hor(592,518,550,[],4)
 hor(613,518,834,[572,[602,618],665,691,737,766,790,806,827],4)
 hor(634,424,917,[442,493,522,567,584,646,690,744,[783,797],[853,867],902],4)
 for(let x of [424,499,545,574,597,655,677,701,750,775,917])vert(x,636,683,[],3)
 zone(577,563,76,48,spots[2].pad)
 seats(583,569,2,3,14,12);seats(620,569,2,3,14,12)
 zone(777,637,138,45,spots[3].pad)
 seats(781,645,3,3,13,11);seats(829,645,3,3,13,11);seats(878,645,2,3,13,11)
 // Дальняя лестница, санузлы, медпункт
 zone(836,562,51,54,spots[5].pad)
 hor(616,835,890,[852,870],3);vert(862,565,607,[],2)
 for(let x of [844,877])for(let j=0;j<4;j++)wall(x-5,575+j*7,x+5,575+j*7,1.8,5)
 hor(544,892,929,[907],5)
 vert(893,545,615,[[552,565]],4);vert(924,543,611,[],5)
 for(const flight of eastFlights)steps(...flight)
 zone(946,564,91,54,'#dfe6ed')
 hor(618,948,1038,[1003],5);vert(947,563,616,[594],4);vert(989,561,614,[585],4);hor(602,950,989,[961],3)
 vert(1038,542,684,[[549,563],[597,609],[621,635]],6,16)
 hor(636,917,1040,[937,960,[979,993],1013],4)
 for(let x of [944,975,1001])vert(x,637,684,[],3)
 zone(977,639,22,42,spots[4].pad)
 hor(684,448,1038,[],7,15)
 // Столовая, подсобные помещения и колонны
 zone(930,340,108,217,spots[0].pad)
 vert(930,271,559,[[370,381],[392,400]],6,15);vert(1038,267,544,[],7,15)
 hor(559,926,1038,[[927,947],[1016,1027]],6,13)
 
 for(let x of [959,994])for(let y of [414,445,476,507,538])wall(x,y,x,y,7.2,15)
 for(let x of [941,977,1017])for(let y of [428,460,492,523])table(x,y,.3)
 zone(872,343,58,68,'#e0e6eb');zone(871,267,166,74,'#e3eaf0')
 hor(342,872,930,[],6);vert(872,342,412,[394],6);hor(411,871,930,[],6)
 wall(872,377,915,377,4);wall(913,349,913,375,3)
 steps(...diningFlight,7,true)
 hor(267,870,1039,[],7,15);vert(870,267,342,[],6,15)
 hor(293,872,931,[906],3);hor(317,872,920,[883],3)
 vert(944,267,341,[282],4);vert(987,279,340,[300,328],3)
 hor(281,988,1038,[1002],3);hor(298,999,1037,[],3);hor(319,988,1037,[1004],3)
 hor(342,931,1038,[[963,980]],4)
 vert(998,342,412,[388],4);hor(380,930,1037,[[970,1006]],4)
 for(let [x,y] of [[290,672],[310,644],[409,646],[419,566],[452,606],[525,604],[896,607],[1024,544],[949,390],[1009,397]])plant(x,y)
}


function west(){
 // Контур второго крыла по общему плану
 zone(-305,554,485,58,'#e1e7ec');zone(-304,635,490,46,'#e2e8ed')
 zone(-305,345,143,201,'#e2e8ec')
 hor(344,-306,-161,[],7,14);vert(-306,343,684,[503,616],7,15);vert(-161,343,553,[514],7,16)
 hor(553,-161,181,[],7,14);vert(181,531,553,[],6)
 hor(683,-306,181,[],7,15)
 hor(635,-305,184,[-276,-206,-174,-134,-61,43,72,117,154],4)
 hor(612,-167,182,[-141,-107,-72,-22,9,61,86,111,147],4)
 for(let x of [-208,-183,-159,-65,28,57,76,125])vert(x,637,683,[],3.5)
 for(let x of [-136,-112,-89,-18,27,58,83,150])vert(x,555,612,[],3.4)
 wall(-160,655,-210,655,3);hor(591,28,83,[52],3);vert(42,555,589,[],3)
 for(const flight of westFlights)steps(...flight)
 hor(543,-306,-207,[-274,-223],4);hor(498,-306,-161,[-247,-212],5)
 hor(463,-306,-161,[-228,-259],5);hor(445,-306,-166,[-221,-248],3.5)
 vert(-249,351,463,[443],4);vert(-221,347,464,[427],4)
 hor(379,-218,-162,[-201],3);vert(-242,498,546,[],4);vert(-269,546,596,[],3)
 hor(598,-305,-227,[-281,-245],4);vert(-216,542,613,[585],4)
 for(let [x,y] of [[-132,603],[-185,365],[74,643],[173,644]])plant(x,y)
}
function ground(){
 let g='', sh=''
 for(let [x,y,w,h] of [[-320,763,1800,44],[67,490,106,12],[1073,185,26,781],[713,409,122,13]]){
 g+=tile(x,y,w,h,'#fffdf47a')+tile(x,y,w,1.2,'#ffffffbc')
 }
 g+=tile(139,685,373,82,'#f4f3eb')+tile(339,749,56,190,'#faf8ee')+tile(585,516,345,16,'#f7f6ef')+tile(-317,802,1608,2,'#fff')
 for(let i=0;i<7;i++)g+=tile(342,814+i*11,48,6,'#fcfcf5')
 for(let [x,y,n] of [[-134,720,11],[606,716,14],[586,494,8],[-91,509,8],[1126,288,10],[-377,353,9],[793,308,4],[156,455,3],[540,295,4]]){
 let vertical=x>1100||x< -350
 for(let j=0;j<n;j++)trees.push([x+(vertical?random()*9:31*j),y+(vertical?31*j:random()*14),10+random()*11])
 }
 for(let p of [[65,337,29],[100,368,18],[136,360,26],[186,378,14],[180,302,27],[254,393,15],[229,382,23],[541,433,28],[560,399,24],[596,409,19],[673,347,25],[702,364,17],[783,376,22],[829,413,15],[803,410,11],[879,465,18],[969,751,19],[1002,740,14],[120,857,26],[143,829,18],[171,846,11],[485,855,17],[521,868,24],[573,877,26],[740,875,24],[785,870,17],[836,877,13],[-96,322,31],[-42,381,22]])trees.push(p)
 for(let [x,y,r] of trees){
 const v=random(),warm=v>.87
 const [X,Y]=project(x,y,r*.9)
 sh+=ellipse(x+5,y+6,-10,r*1.12,r*.77,'#51674a16')
 g+=ellipse(x,y,-4,r*.91,r*.71,'#657e5c22')+`<g transform="translate(${X} ${Y})"><circle cy="2" r="${r}" fill="${warm?'url(#yellow)':v<.41?'url(#sage)':'url(#tree)'}"/><ellipse cx="${-r*.24}" cy="${-r*.19}" rx="${r*.56}" ry="${r*.55}" fill="#fffffa1c"/></g>`
 }
 return sh+g
}
const defs=`<defs>
 <radialGradient id="tree" cx="27%" cy="20%" r="79%"><stop stop-color="#c8dda2"/><stop offset=".65" stop-color="#a7c589"/><stop offset="1" stop-color="#789f73"/></radialGradient>
 <radialGradient id="sage" cx="28%" cy="15%" r="85%"><stop stop-color="#accfa5"/><stop offset=".68" stop-color="#88b191"/><stop offset="1" stop-color="#68937c"/></radialGradient>
 <radialGradient id="yellow" cx="30%" cy="20%" r="83%"><stop stop-color="#f5de8b"/><stop offset=".72" stop-color="#ecd07d"/><stop offset="1" stop-color="#ccae61"/></radialGradient>
 </defs>`
let sceneKey = '', groundWalls
function getGroundWalls(){
 if(!groundWalls){
   // On restore the first viewport can be upstairs. Collect the same wall
   // rectangles used by the renderer, without touching the live SVG.
   const old={projection,walls,floors,decor}
   projection={co:1,si:0,ys:1,zs:0}
   walls=[];floors=[];decor=[]
   try{
     east();west()
     groundWalls=walls
   }finally{
     ;({projection,walls,floors,decor}=old)
   }
 }
 return [...groundWalls,...eastFlights,diningFlight,...westFlights]
}
function projectionFor(mobile){
 const theta=guiding()?(flat?0:(trip.levels.length>1?29:mobile?54:23))*Math.PI/180:(flat?(mobile?90:0):mobile?59:whole?14:24)*Math.PI/180
 return {theta,co:Math.cos(theta),si:Math.sin(theta),ys:flat?1:[mobile?.85:.79,.64,.955][slant],zs:flat?0:[.88,1.28,.56][slant]}
}
function scene(){
 const floor = atlas.floors[level]
 const building=level===1?groundContour:floor.contour
 const mobile=device(),next=projectionFor(mobile)
 // Keep the SVG intact while panning, resizing or stepping within the same floor.
 const highlighted=guiding()?trip.target.id:selected?.id
 const stairs=guiding()?trip.stairs:atLanding
 const activeStair=stairs?.levels[level]?.stair
 const key = [next.theta,level,flat,slant,mobile,guiding(),highlighted,stairs?.id].join(':')
 if (sceneKey === key) return
 sceneKey = key
 projection=next
 seed=29;walls=[];floors=[];decor=[];trees=[]
 if(level===1){
   east();west();vestibule()
   groundWalls=walls
   if(stairs?.id==='central')landing()
   else if(activeStair){
     const [x,y,w,h]=activeStair
     zone(x-2,y-2,w+4,h+4,'#f8dfad')
   }
 }else drawUpperFloor(floor, highlighted,
     {zone,tiles,hor,vert,wall,steps,plant,table,seats,add,block,stroke,label},activeStair)
 let g=defs+`<g id="campus">${ground()}</g>`
 let v=building.map(([x,y])=>[x,y,-11])
 // Layered contours avoid a full-map blur buffer on mobile GPUs.
 for (const depth of [2,6,12,20]) {
  g+=`<g transform="translate(${depth*.45} ${depth})">${poly(v,'#314c5c11','stroke="#314c5c0a" stroke-width="5" stroke-linejoin="round"')}</g>`
 }
 if(!flat)building.forEach((p,i)=>{
 let j=(i+1)%building.length
 g+=poly([p,building[j],v[j],v[i]],i%2?'#afbfc7':'#bdcbd0')
 })
 g+=poly(building,'#fcfcfb','stroke="#d9e0e3" stroke-width="1.8"')+floors.join('')
 // Контактная тень и отдельные векторные стены
 g+=`<g transform="translate(2 3)">`+walls.map(([x,y,w,h])=>tile(x,y,w,h,'#46556930')).join('')+`</g>`
 for(let [x,y,w,h,z] of walls){
 let front=h>w
 add(x+w/2,y+h/2,block(x,y,w,h,z,flat?'#647f79':'#fdfdfb',front?'#9eacba':'#a6b5c0',front?'#b9c4ce':'#bcc8d2')+(flat?'':poly(rect(x,y,w,h,z),'none','stroke="#b9c5cc" stroke-width=".37"')))
 }
 g+=decor.sort((a,b)=>a[0]-b[0]).map(v=>v[1]).join('')
 plan.innerHTML=g
}
const badge=sp=>`<span class="badge" style="--c:${sp.col};--bg:${sp.bg}">${ic(sp.icon,21)}</span>`
function header(){
 $('#mast').innerHTML=`<div class="building"><span class="logo">${ic("Map",25)}</span><div><b>Корпус №1</b><small>ВятГУ, Московская, 36</small></div>${ib('palette','Layers','Вид и масштаб карты')}</div>
 <div class="find">${ic('Search',20)}<input id="query" autocomplete="off" placeholder="Аудитория или место" aria-label="Поиск по корпусу №1" aria-expanded="false" aria-controls="hits"><button aria-label="Закрыть поиск" data-act="close" class="close">${ic('X',18)}</button><kbd>/</kbd></div>
 <div id="hits" hidden></div>`
 $('#zoom').innerHTML=ib('plus','Plus','Приблизить')+ib('minus','Minus','Отдалить')+ib('focus','Focus','Сбросить масштаб')+ib('tilt','Box','Изменить наклон')
}
function controls(){
 document.body.classList.toggle('upperFloor',level>1&&!guiding())
 document.body.classList.toggle('guiding',guiding());document.body.classList.toggle('walking',step>=0)
 document.body.classList.toggle('picking',picking)
 $('#query').placeholder=picking?'Откуда идём?':'Аудитория или место'
 if(guiding())return guideControls()
 stage.setAttribute('aria-label',`Интерактивный план, ${level}-й этаж`)
 plan.setAttribute('aria-label',`Корпус №1, ${level}-й этаж`)
 $('#zoom [data-act=focus]').title='Сбросить масштаб'
 $('#zoom [data-act=focus]').setAttribute('aria-label','Сбросить масштаб')
 $('#pathTools').innerHTML='';$('#levels').innerHTML=''
 document.body.classList.toggle('walking',step>=0)
 $('#extent').innerHTML=level===1?btn('wing','Правое крыло',!whole?'active':'')+btn('floor','Весь этаж',whole?'active':''):
   btn('floor','Весь этаж',selected||atLanding?'':'active')+btn('stairs',ic('Focus',16)+'Лестница',atLanding?'active':'')
 $('#style').innerHTML=btn('volume',ic('Box',17)+'Объём',!flat?'active':'')+btn('flat',ic('Layers',17)+'Сверху',flat?'active':'')
 $$('.switch button').forEach(b=>b.setAttribute('aria-pressed',String(b.classList.contains('active'))))
 const tabs=[1,2,3,4,5].map(n=>choice('browse:'+n,n,n===level,n+'-й этаж')).join('')
 const row=picking
   ?btn('search',ic('Search',18)+'<span><small>Начало маршрута</small><b>На карте или в поиске</b></span>','pickPlace','Найти начало маршрута')+
    btn('entry','Вход','entryChoice','От главного входа')+ib('cancelPick','X','Отменить выбор начала')
   :btn(selected?'plan':'search','<span><small>'+level+'-й этаж'+'</small><b>'+(selected?'Маршрут в '+selected.name:'Выбрать место')+'</b></span>'+ic(selected?'Route':'LayoutGrid',20),'pickPlace',selected?'Маршрут в '+selected.name:'Выбрать место')+
    (selected?ib('floor','X','Снять выделение'):btn('origin',ic('MapPin',16)+(origin.id==='entry'?'Откуда':origin.id==='point'?'Старт, '+origin.level+'-й':origin.short),'originChip','Изменить начало маршрута'))
 $('#nav').innerHTML=`<div class="levelTabs" role="group" aria-label="Этаж корпуса">${tabs}</div><div class="browseActions">${row}</div>`
 if(level>1){markers.innerHTML='';return}
 const content=spots.map(sp=>btn('spot:'+sp.id,ic(sp.icon,17)+`<b>${sp.short}</b>`,'pin tag'+(sp.id===origin.id?' startRoom':''),sp.name).replace('class="pin','style="--c:'+sp.col+';--p:'+sp.bg+'" class="pin')).join('')
 const entry=ic('DoorOpen',17)+'Вход'
 markers.innerHTML=content+(picking?btn('entry',entry,'pin from','Главный вход'):'<span class="pin from">'+entry+'</span>')+'<div id="ties"></div>'
}
function search(init=false){
 open=true
 const q=$('#query')
 $('#mast').classList.add('search');if(init){q.value='';q.focus({preventScroll:true})}
 const string=v=>v.toLowerCase().replace(/a/g,'а').replace(/b/g,'б').replace(/v/g,'в')
   .replace(/[\s№.·,\p{Pd}]/gu,'').replace(/^ауд(?:итория)?(?=\d)/,'')
 const query=string(q.value)
 const aliases={wc:['туалет','санузел','уборная'],eat:['еда','кафе','обед'],med:['врач','медицинский пункт']}
 const list=spots.filter(s=>[s.name,s.short,s.cat,...(aliases[s.id]||[])]
   .some(field=>field&&string(field).includes(query))||(/^\d/.test(s.short)&&string('1-'+s.short).startsWith(query)))
 q.setAttribute('aria-expanded','true')
 $('#hits').hidden=false
 const current=picking?origin.id:trip?.target.id
 const groundHits=list.map(s=>btn('spot:'+s.id,badge(s)+`<span>${s.name}</span>`+ic(s.id===current?'Check':'ChevronRight',17),'hit'+(s.id===current?' chosen':''))).join('')
 const upperHits=atlas.orderedRooms
   .filter(room=>string(room.name).includes(query)||query==='аудитория')
   .sort((a,b)=>Number(b.level===level)-Number(a.level===level))
   .map(room=>btn('locate:'+room.id,ic('GraduationCap',19)+
       `<span>${room.name}, ${room.level}-й этаж</span>`+ic('ChevronRight',17),'hit roomHit')).join('')
 const entryHit=picking&&'главныйвход'.includes(query)?btn('entry',ic('DoorOpen',19)+'<span>Главный вход</span>','hit roomHit'):''
 const groundGroup=groundHits?'<div class="hitsTitle">Правое крыло первого этажа</div>'+groundHits:''
 const upperGroup=upperHits?'<div class="hitsTitle">Аудитории корпуса №1</div>'+upperHits:''
 $('#hits').innerHTML=entryHit+(level===1?groundGroup+upperGroup:upperGroup+groundGroup)||
   `<div class="nope">Место не найдено. Попробуйте «106» или «столовая».${btn('search','Все места')}</div>`
 $('#hits').scrollTop=0
}
function closeSearch(){
 open=false;$('#mast').classList.remove('search');$('#query').value='';$('#query').setAttribute('aria-expanded','false');$('#hits').hidden=true;$('#query').blur()
}
function fit(saved){
 if(guiding())guideFit()
 else overviewFit()
 if(saved?.scale&&saved.W&&saved.H&&((level===1&&!guiding())||saved.manual)){
  const previous=device(saved.W,saved.H)
  if(previous===device()){
   scale=saved.scale;tx=saved.tx+(W-saved.W)/2;ty=saved.ty+(H-saved.H)/2
  }else if(saved.manual){
   // Across layout modes the building rotates. Preserve the floor point
   // under the centre, without accumulating the SVG's coordinate rounding.
   scale=saved.scale
   const [x,y]=worldPoint((saved.W/2-saved.tx)/scale,(saved.H/2-saved.ty)/scale,projectionFor(previous))
   const [u,v]=project(x,y,0,true)
   tx=W/2-u*scale;ty=H/2-v*scale
  }
 }
 draw()
}
function overviewFit(){
 const mobile=device()
 if(level>1)return upperFit()
 const range=whole?groundContour:[[283,428],[402,428],[930,265],[1043,265],[1043,687],[249,746],[449,748],[205,675],[198,530]]
 const projected=range.map(p=>project(...p)),xs=projected.map(p=>p[0]),yscreen=projected.map(p=>p[1])
 const x0=Math.min(...xs),y0=Math.min(...yscreen),dw=Math.max(...xs)-x0,dh=Math.max(...yscreen)-y0
 const panel=$('#nav').getBoundingClientRect()
 const top=mobile?$('#modes').getBoundingClientRect().bottom+24:Math.max(110,$('#modes').getBoundingClientRect().bottom+38),
 bottom=mobile?panel.top-33:(whole||flat&&W<1300)?panel.top-22:H-47,
 left=mobile?16:whole?62:W<1100?68:134,
 right=mobile?W-20:W-81
 if(H<=510&&W>=510){
  const l=232,r=W-63,u=82,b=H-28
  baseScale=Math.max(.18,Math.min((r-l)/dw,(b-u)/dh))
  scale=baseScale;tx=(l+r)/2-(x0+dw/2)*scale;ty=(u+b)/2-(y0+dh/2)*scale
  return
 }
 baseScale=Math.max(.17,Math.min((right-left)/dw,(bottom-top)/dh))
 scale=baseScale;tx=(left+right)/2-(x0+dw/2)*scale;ty=(top+bottom)/2-(y0+dh/2)*scale
 if(!mobile&&!whole&&!flat)tx+=Math.min((right-left-dw*scale)/2,Math.max(0,W*.05))
}
function getPos(x,y,z=0){let [a,b]=project(x,y,z);return [a*scale+tx,b*scale+ty]}
function upperArea(){
 const wide=W>=740, short=W>=510&&H<=510
 const toolbar=$('#modes').getBoundingClientRect()
 const top=short?toolbar.bottom+10:toolbar.bottom+16
 return {left:short?236:wide?$('#mast').getBoundingClientRect().right+12:12,
   right:W-(wide||short?70:12), top, bottom:wide||short?H-20:$('#nav').getBoundingClientRect().top-12}
}
function stairCenter([x,y,w,h]){
 return [x+w/2,y+h/2]
}
function upperFit(){
 const floor=atlas.floors[level]
 const {left,right,top,bottom}=upperArea()
 const w=Math.max(80,right-left),h=Math.max(72,bottom-top)
 const points=floor.contour.map(p=>project(...p))
 const xs=points.map(p=>p[0]), ys=points.map(p=>p[1])
 const x=Math.min(...xs),y=Math.min(...ys),dx=Math.max(...xs)-x,dy=Math.max(...ys)-y
 baseScale=Math.max(.09,Math.min(w/(dx+22),h/(dy+28)))
 scale=baseScale
 let u=x+dx/2,v=y+dy/2
 if(selected||atLanding){
   const center=selected?.center||stairCenter(atLanding.levels[level].stair)
   ;[u,v]=project(...center)
   const span=selected?Math.max(selected.w,selected.h):0
   scale=Math.max(baseScale,Math.min(2.6,w/Math.max(158,span+95),h/Math.max(125,span+72)))
 }
 tx=(left+right)/2-u*scale
 ty=(top+bottom)/2-v*scale
}
function upperLabels(){
 const floor=atlas.floors[level], used=[$('#zoom'),$('#nav'),$('#modes'),$('#mast')].map(el=>el.getBoundingClientRect())
 let html=''
 function pin(center,text,kind,action='',aria=text){
   const [x,y]=getPos(...center)
   const target=kind==='activeRoom'||kind==='startRoom'
   const w=target?84:kind==='landingPin'?34:Math.max(32,10+text.length*8),h=target?42:28
   const left=x-w/2,right=x+w/2,top=y-h/2,bottom=y+h/2
   if(left<2||right>W-2||top<2||bottom>H-2)return
   if(!target&&used.some(b=>right+3>b.left&&left<b.right+3&&bottom+3>b.top&&top<b.bottom+3))return
   used.push({left,right,top,bottom})
   const style=`style="left:${rnd(x)}px;top:${rnd(y)}px"`
   html+=action?btn(action,text,'planPin '+kind,aria).replace('type="button"',style+' type="button"'):
    `<span class="planPin ${kind}" ${style} role="img" aria-label="${aria}">${text}</span>`
 }
 if(selected)pin(selected.center,selected.name,'activeRoom','locate:'+selected.id,selected.name)
 const startRoom=origin.level===level&&!selected?atlas.rooms.get(origin.id):null
 if(startRoom)pin(startRoom.center,startRoom.name,'startRoom','locate:'+startRoom.id,'Начало маршрута, '+startRoom.name)
 for(const stairs of router.stairs){
   const bounds=stairs.levels[level]?.stair
   if(bounds)pin(stairCenter(bounds),stairIcon,'landingPin','',stairs.name)
 }
 for(const room of floor.labels){
   if(room===selected||room===startRoom)continue
   if(!room.id)pin(room.center,room.number,'facility')
   else pin(room.center,room.number,'roomNumber','locate:'+room.id,'Аудитория '+room.name)
 }
 markers.innerHTML=html
}
function pins(){
 if(guiding())return guidePins()
 if(level>1)upperLabels()
 else groundLabels()
 if(origin.id==='point'&&origin.level===level){
   const [x,y]=getPos(origin.x,origin.y)
   let marker=$('#manualStart')
   if(!marker){
     markers.insertAdjacentHTML('beforeend','<span id="manualStart" role="img" aria-label="Начало маршрута"></span>')
     marker=$('#manualStart')
   }
   marker.style.left=x+'px';marker.style.top=y+'px'
 }
}
function groundLabels(){
 const s=[...spots,{id:'entry',center:[377,714]}],areas=[],links=[]
 const mob=device(),sm=scale<.86
 const m=$$('.pin')
 for(let e of m)e.classList.toggle("sm",sm||mob)
 // Read dimensions together before moving any pins, avoiding a layout per label.
 const sizes=m.map(e=>[e.offsetWidth,e.offsetHeight])
 const protectedBoxes=['#mast','#modes','#nav','#zoom'].filter(id=>getComputedStyle($(id)).visibility!=='hidden').map(id=>$(id).getBoundingClientRect()).map(({left,right,top,bottom})=>[left-4,top-4,right+4,bottom+4])
 const order=[0,spots.length,...spots.slice(1).map((_,i)=>i+1)]
 for(let i of order){
 const el=m[i],pt=s[i],[x,y]=getPos(...pt.center,1)
 const [w,h]=sizes[i]
 let dy=i==6?28:i===3||i===4?29:i===0?-39:-26
 if(!sm&&!mob){dy*=1.17}
 if(x<-34||y<-32||x>W+34||y>H+35){el.style.visibility='hidden';continue}
 const side=i===3||i===4||i===6?1:-1,depth=Math.sign(dy)
 const X=mob?(pt.id==='entry'?5:side*20):0
 let trials=[[X,dy],[side*34,dy],[0,dy+depth*22],[0,0],[w*.58+8,0],[-w*.58-8,0],[0,-dy],[0,dy+depth*39],[side*41,-dy],[-side*43,dy],[-side*49,0],[side*58,dy+depth*18]]
 if(i===6&&mob&&flat)trials.unshift([0,38],[0,-36])
 if(i===4&&mob)trials.unshift([19,-35],[34,-28])
 trials.push([-33,-46],[33,-46],[-44,42],[0,58],[0,-58],[-57,-28],[57,28],[63,-22],[-63,22],[0,74],[0,-74])
 let winner=null,score=Infinity
 // Every penalty is non-negative. Later candidates cannot beat a lower score.
 for(let j=0;j<trials.length&&j<score;j++){
  const [a,b]=trials[j],left=Math.min(W-w-8,Math.max(8,x+a-w/2)),top=Math.max(5,y+b-h/2)
  const right=left+w,bottom=top+h
  const intersects=([x0,y0,x1,y1])=>left<x1+4&&right>x0-4&&top<y1+4&&bottom>y0-4
  const n=j+areas.filter(intersects).length*150+protectedBoxes.filter(intersects).length*85+(bottom>H-7?150:0)
  if(n<score){score=n;winner=[left,top,right,bottom]}
 }
 if(score>=85){
  const radius=Math.max(100,w*1.3)
  for(let r=32;r<=radius&&r*.49<score;r+=9)for(let k=0;k<16;k++){
   let a=k*Math.PI/8, L=x+r*Math.cos(a)-w/2,T=y+r*Math.sin(a)-h/2
   if(L<6||L+w>W-6||T<6||T+h>H-6)continue
   if(areas.concat(protectedBoxes).some(([x0,y0,x1,y1])=>L<x1+3&&L+w>x0-3&&T<y1+3&&T+h>y0-3))continue
   const n=r*.49
   if(n<score){score=n;winner=[L,T,L+w,T+h]}
  }
 }
 if(score>=85){el.style.visibility='hidden';continue}
 el.style.visibility='visible';areas.push(winner)
 const [l,t]=winner;el.style.left=Math.round(l)+"px";el.style.top=Math.round(t)+"px"
 const dx=l+w/2-x,dy2=t+h/2-y
 if(Math.abs(dy2)>h*.52||Math.abs(dx)>w*.52)links.push(`<path d="M${rnd(x)} ${rnd(y)}l${rnd(dx)} ${rnd(dy2)}" stroke="${pt.col||'#2349b6'}" stroke-width="1.7" fill="none"/><circle cx="${rnd(x)}" cy="${rnd(y)}" r="${i===6?0:3.6}" fill="${pt.col}" stroke="white" stroke-width="1.2"/>`)
 }
 $('#ties').innerHTML=`<svg width="${W}" height="${H}">${links.join('')}</svg>`
}
// The grounds and trees span under 2200 plan units at any angle. At overview
// scale let the compositor move this single layer without padding the bitmap.
// At high zoom, WebView downsamples oversized layers, so clip to a viewport
// plus a swipe margin and refresh before exposing an edge.
let padX,padY,planAt,painted,previewFrame=0,wheelTimer
function sizePlan(){
 const swipe=Math.min(W,H)*.88
 const limit=3584/(window.devicePixelRatio||1)
 const clipped=scale*2200>limit
 const margin=side=>Math.ceil(Math.min(swipe,Math.max(32,(limit-side)/2))/8)*8
 padX=clipped?margin(W):0;padY=clipped?margin(H):0
 plan.style.overflow=clipped?'hidden':'visible'
 plan.style.left=-padX+'px';plan.style.top=-padY+'px'
 plan.style.width=W+2*padX+'px';plan.style.height=H+2*padY+'px'
}
function outside({x,y},k){
 return padX>0&&(x>padX*k||y>padY*k||x+(W+padX)*k<W||y+(H+padY)*k<H)
}
// Keep both layers on the same physical pixel grid. The camera and the
// pinch focal point retain their original precision across gestures.
function offset(origin,k,point){
 let x=(point?.tx??tx)-origin.tx*k,y=(point?.ty??ty)-origin.ty*k
 if(k===1){
  const ratio=window.devicePixelRatio||1
  x=Math.round(x*ratio)/ratio;y=Math.round(y*ratio)/ratio
 }
 return {x,y}
}
function transform({x,y},k){
 return !x&&!y&&k===1?'':`translate3d(${x}px,${y}px,0) scale(${k})`
}
function clearPreview(shift=''){
 cancelAnimationFrame(previewFrame);previewFrame=0
 clearTimeout(wheelTimer)
 canvas.style.transform=shift;markers.style.transform=''
 document.body.classList.toggle('moved',manual)
}
function draw(){
 clearPreview()
 painted={tx,ty,scale}
 clearTimeout(saver);saver=setTimeout(()=>saveCamera(),130)
 planAt=painted
 sizePlan()
 const box=[-(tx+padX)/scale,-(ty+padY)/scale,(W+2*padX)/scale,(H+2*padY)/scale].join(' ')
 if(plan.getAttribute('viewBox')!==box)plan.setAttribute('viewBox',box)
 document.body.classList.toggle('overview',whole)
 document.body.classList.toggle('walking',step>=0)
 pins()
}
function preview(){
 if(previewFrame)return
 previewFrame=requestAnimationFrame(()=>{
  previewFrame=0
  const k=scale/planAt.scale
  if(k>1.35||k<1/1.35)return draw()
  const layer=offset(planAt,k)
  if(outside(layer,k))return draw()
  const labelScale=scale/painted.scale
  let labels=layer
  if(planAt!==painted){
   // Subtract the existing shift *after* snapping, or two individually
   // rounded shifts can move a label one pixel ahead of its floor.
   if(k===1&&labelScale===1){
    const shift=offset(planAt,1,painted)
    labels={x:layer.x-shift.x,y:layer.y-shift.y}
   }else labels=offset(painted,labelScale)
  }
  document.body.classList.add('moved')
  canvas.style.transform=transform(layer,k)
  // A long drag can bring previously hidden rooms and stairs into view.
  // Refresh just their labels, without rebuilding the floor beneath them.
  if(labelScale>1.35||labelScale<1/1.35||Math.abs(labels.x)>W*.28||Math.abs(labels.y)>H*.18){
   markers.style.transform=''
   painted={tx,ty,scale}
   pins()
  }else markers.style.transform=transform(labels,labelScale)
 })
}
function settle(){
 if(painted){
  const sameScale=scale===painted.scale
  const samePoint=Math.abs(tx-painted.tx)<.0001&&Math.abs(ty-painted.ty)<.0001
  if(sameScale&&samePoint){tx=painted.tx;ty=painted.ty}
  const shift=offset(planAt,1)
  if(scale!==planAt.scale||outside(shift,1))draw()
  else{
   clearPreview(transform(shift,1))
   if(!samePoint||!sameScale){painted={tx,ty,scale};pins()}
  }
 }
 saveCamera()
}
function prepare(){
 W=stage.clientWidth;H=stage.clientHeight
 scene();controls()
}
function reset(saved){prepare();fit(saved)}
function zoom(k,x=W/2,y=H/2,render=draw){manual=true;
 if(options.zoomOut&&!picking&&level===1&&!guiding()&&k<1&&scale*k<baseScale*.71){
   cancelGesture()
   send('exit'); return
 }
 const next=Math.max(baseScale*.7,Math.min(Math.max(4.8,baseScale*4),scale*k))
 tx=x-(x-tx)*next/scale;ty=y-(y-ty)*next/scale;scale=next
 render()
}
function handle(cmd,arg){
 if(guideCommand(cmd,arg))return
 queueMicrotask(()=>saveCamera())
 if(cmd==='palette'){document.body.classList.toggle('paletteOpen');document.body.classList.remove('longHint');draw();return}
 if(cmd==='recenter'){manual=false;fit();return}
 if(cmd==='foldText'){document.body.classList.remove('paletteOpen');let expanded=document.body.classList.toggle('longHint');$('.foldHint').setAttribute('aria-expanded',String(expanded));$('.foldHint').textContent=expanded?'Свернуть':'Текст шага';$('#nav').scrollTop=0;return}
 document.body.classList.remove('longHint')
 if(cmd==='tilt'){slant=(slant+1)%3;flat=false;reset();return}
 if(['plus','minus'].includes(cmd))manual=true
 if(['focus','floor','wing'].includes(cmd))manual=false
 if(!['tilt','volume','flat','plus','minus','floor','wing','focus'].includes(cmd))document.body.classList.remove('paletteOpen')
 if(!manual)document.body.classList.remove('moved')

 if(cmd!=='search')closeSearch()
 switch(cmd){
 case 'focus':slant=0;return reset()
 case 'plus':return zoom(1.26,W*.52,device()?H*.475:H*.50)
 case 'minus':return zoom(1/1.26,W*.52,device()?H*.475:H*.50)
 case 'volume':case 'flat':flat=cmd==='flat';return reset()
 case 'wing':case 'floor':whole=cmd==='floor';return reset()
 case 'search':return search(true)
 case 'close':return
 }
 controls();fit()
}
document.addEventListener('click',e=>{
 // WebView may assign another pointerId to a compatibility click. Leave
 // activation by keyboard, accessibility services and button.click() intact.
 if(ignorePinClick&&e.detail&&e.target.closest('#marks button'))return
 const b=e.target.closest('[data-act]')
 if(b)handle(...b.dataset.act.split(':'))
 else if(e.target.matches('dialog')){
 const box=e.target.getBoundingClientRect()
 if(e.clientX<box.left||e.clientX>box.right||e.clientY<box.top||e.clientY>box.bottom)e.target.close()
 }
})
document.addEventListener('pointerdown',e=>{if(open&&!e.target.closest('#mast'))closeSearch()})
document.addEventListener('keydown',e=>{
 if($('dialog[open]'))return
 if(e.key==='Escape'){e.preventDefault();back(false);return}
 if(e.key==='/'&&!open&&!guiding()){e.preventDefault();search(true);return}
 if(open&&e.key==='Enter'&&e.target.id==='query'){const b=$('.hit');if(b)b.click();return}
 if(open||e.target.matches('input'))return
 if(e.key==='+'||e.key==='=')return zoom(1.3)
 if(e.key==='-')return zoom(1/1.3)
 if(e.key==='0')return fit()
 const arrow={ArrowLeft:[38,0],ArrowRight:[-38,0],ArrowUp:[0,38],ArrowDown:[0,-38]}[e.key]
 if(arrow){manual=true;tx+=arrow[0];ty+=arrow[1];draw()}
})
const pointers=new Map()
let drag=null,tap=null,panning=false,ignorePinClick=false
const withinTap=e=>tap&&Math.hypot(e.clientX-tap[0],e.clientY-tap[1])<5
function dropPointers(){
 pointers.clear();drag=tap=null;panning=false
 stage.classList.remove('dragging')
}
function cancelGesture(){
 dropPointers()
 settle()
}
function hit(x,y){if(guiding())return null
 const [X,Y]=worldPoint((x-tx)/scale,(y-ty)/scale)
 if(level>1)return atlas.floors[level].rooms.find(r=>r.id&&X>=r.x&&X<=r.x+r.w&&Y>=r.y&&Y<=r.y+r.h)
 return spots.find(({box:[a,b,c,d]})=>X>=a&&X<=c&&Y>=b&&Y<=d)
}
stage.addEventListener('pointerup',e=>{
 if(pointers.size!==1||!pointers.has(e.pointerId))return
 if(withinTap(e)){
  const pin=e.target.closest('button')
  if(pin){
   // Chromium can omit click immediately after a pan, even though both
   // pointer events reached the pin. Some Android events have no tool type.
   if(e.pointerType!=='mouse'&&pin.dataset?.act){
    ignorePinClick=true
    pin.click()
   }
   return
  }
  if(picking){
   const [x,y]=worldPoint((e.clientX-tx)/scale,(e.clientY-ty)/scale)
   acceptOrigin({id:'point',level,x:rnd(x),y:rnd(y)})
  }else{
   const room=hit(e.clientX,e.clientY)
   if(room)handle(level===1?'spot':'locate',room.id)
  }
 }else if(tap||panning){
  // A flick can cross the threshold only on release. A pinch has no tap.
  if(e.target.closest('button'))ignorePinClick=true
  manual=true;tx+=e.clientX-drag[0];ty+=e.clientY-drag[1]
 }
 tap=null
})
function gesture(){
 let [a,b]=[...pointers.values()]
 if(!a)return null
 if(!b)return [...a,0]
 return [(a[0]+b[0])/2,(a[1]+b[1])/2,Math.hypot(a[0]-b[0],a[1]-b[1])]
}
stage.addEventListener('pointerdown',e=>{
 const label=e.target.closest('button')
 if(e.button!==0)return
 panning=false;ignorePinClick=pointers.size>0
 tap=pointers.size?null:[e.clientX,e.clientY]
 pointers.set(e.pointerId,[e.clientX,e.clientY]);drag=gesture()
 if(!label||pointers.size>1){
  for(const id of pointers.keys())stage.setPointerCapture(id)
  stage.classList.add('dragging')
 }
})
stage.addEventListener('pointermove',e=>{
 if(!pointers.has(e.pointerId)){stage.classList.toggle('over',!!hit(e.clientX,e.clientY));return}
 pointers.set(e.pointerId,[e.clientX,e.clientY])
 if(withinTap(e))return
 if(tap&&e.target.closest('button')){
  ignorePinClick=true
  stage.setPointerCapture(e.pointerId)
  stage.classList.add('dragging')
 }
 tap=null
 panning=pointers.size===1
 const g=gesture()
 manual=true;tx+=g[0]-drag[0];ty+=g[1]-drag[1]
 const oldDistance=drag[2]
 drag=g
 if(g[2]&&oldDistance)zoom(g[2]/oldDistance,g[0],g[1],preview);else preview()
})
for(let name of ['pointerup','pointercancel','lostpointercapture'])stage.addEventListener(name,e=>{
 // Transferring implicit capture from a pin to the stage also bubbles a loss.
 if(name==='lostpointercapture'&&e.target!==stage&&stage.hasPointerCapture(e.pointerId))return
 if(!pointers.delete(e.pointerId))return
 drag=gesture()
 if(!drag)cancelGesture()
})
stage.addEventListener('wheel',e=>{
 e.preventDefault()
 clearTimeout(wheelTimer);wheelTimer=setTimeout(settle,100)
 zoom(Math.exp(-Math.min(200,Math.max(-200,e.deltaY))*(e.ctrlKey?.009:.0016)),e.clientX,e.clientY,preview)
},{passive:false})
const startAt=options.state
const atlas=new CampusAtlas(options.plans)
const router=new IndoorRouter(atlas,groundContour,getGroundWalls)
const directions=new FloorDirections(atlas,spots,options.legs,router)
const linked=!!startAt.route
const guiding=()=>!!trip&&!picking
let picking=!!startAt.picking&&!(linked&&startAt.changed)
let beforePick=picking?startAt.beforePick:undefined
let origin=directions.resolve(startAt.origin)||directions.resolve('entry')
const target=directions.resolve(startAt.targetId||startAt.place)||(linked?directions.resolve('1-312'):null)
let trip=linked||startAt.targetId||target?.level===1?directions.build(origin,target):null
if(linked&&!trip){
 origin=directions.resolve('entry')
 trip=directions.build(origin,target)
}
// A saved camera and step index belong to the previous staircase. Keep
// an open start picker where it was but refit its underlying trip on cancel.
// Snapshots predating stair selection always used the central staircase.
const legacyStair=startAt.targetId&&startAt.scale&&trip?.stairs?'central':null
const savedStair=startAt.stairId??legacyStair
const rerouted=trip&&savedStair&&savedStair!==trip.stairs?.id
const refit=view=>({...view,manual:false,step:view?.step>=0?0:-1})
if(rerouted&&picking&&beforePick)beforePick=refit(beforePick)
let initialCamera=rerouted&&!picking?refit(startAt):startAt
let slant=startAt.slant||0,manual=!!initialCamera.manual,saver
let selected=trip||picking?null:atlas.rooms.get(startAt.place)
let level=selected?.level||Number(startAt.level)||1
if(!atlas.floors[level])level=1
if(guiding()&&!trip.levels.includes(level))level=trip.origin.level
if(guiding()&&!startAt.level)level=trip.origin.level
function restoreLanding(view){
 if(!view?.atLanding||level===1||selected||guiding())return null
 const id=view.landingId??'central'
 return router.stairs.find(s=>s.id===id&&s.levels[level])||router.nearest(origin,level)
}
let atLanding=restoreLanding(startAt)
whole=level>1&&!guiding()||!!startAt.whole
flat=!!startAt.flat
let historySteps=rerouted?{}:startAt.historySteps||{}
function section(){return trip.legs[level]}
function stepOnFloor(value){
 return Math.max(-1,Math.min(value??-1,section().hints.length-1))
}
step=guiding()?stepOnFloor(initialCamera.step):-1
function activeSegment(points){
 if(step<0)return points
 const [a,b]=section().ranges?.[step]||[step,step+1]
 return points.slice(a,b+1)
}
function tiles(x,y,w,h,d=10){
 let out=''
 for(let i=x+d;i<x+w;i+=d)out+=stroke([[i,y],[i,y+h]],'#91aa9b36',.48)
 for(let j=y+d;j<y+h;j+=d)out+=stroke([[x,j],[x+w,j]],'#91aa9b36',.48)
 floors.push(out)
}
function vestibule(){
 zone(253,688,192,52,'#edece2')
 tiles(254,688,192,52);tiles(318,596,79,86);tiles(400,615,465,18)
 for(const x of [338,362,392,417]){
 add(x,680,block(x-2,673,4,12,4,'#7e9b91','#6c8177','#90a9a1')+block(x-1,675,2,2,5,'#c6efaf'))
 }
 for(const x of [265,401]){
 add(x,703,block(x,693,29,7,3,'#bb9161','#826343','#92694b')+block(x,692,29,2,7,'#ebc989'))
 }
 plant(266,730);plant(431,729)
}
function landing(){
 zone(459,556,56,55,'#f8dfad')
 for(const x of [460,486,513]){
 const bar=(z,c,w)=>stroke([[x,566,z+6],[x,594,z]],c,w)
 add(x,588,bar(7,'#936933',1.7)+bar(8,'#ffdb89',.75))
 }
}
document.body.insertAdjacentHTML('beforeend','<dialog id="reading" aria-labelledby="readHeading"></dialog><div id="pathTools"></div><div id="levels"></div>')
const viewState=()=>({level,whole,flat,slant,manual,tx,ty,scale,W,H,atLanding:!!atLanding,landingId:atLanding?.id,step})
window.snapshot=()=>({
 place:selected?.id||trip?.target.id||'none',targetId:trip?.target.id,stairId:trip?.stairs?.id,route:linked,
 origin:origin.id==='point'?{id:'point',x:origin.x,y:origin.y,level:origin.level}:{id:origin.id},
 ...viewState(),picking,beforePick,lastStep:guiding()?section().hints.length-1:-1,historySteps
})
const stairIcon=`<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-linejoin="round" stroke-linecap="round" stroke-width="2"><path d="M2 21h5v-5h5v-5h5V6h5M3 12l8-9M4 3h7v7"/></svg>`
function choice(act,name,selected,label){
 return btn(act,name,selected?'picked':'',label).replace('type="button"',`type="button" aria-pressed="${selected}"`)
}
function guideControls(){
 const leg=section(),trail=step>=0,last=step===leg.hints.length-1
 const index=trip.levels.indexOf(level),nextLevel=trip.levels[index+1],prior=trip.levels[index-1]
 const transition=nextLevel&&(!trail||last)
 plan.setAttribute('aria-label',`Корпус №1, ${level}-й этаж`)
 stage.setAttribute('aria-label',`Интерактивная карта, ${leg.name}, ${level}-й этаж`)
 $('#zoom [data-act=focus]').title='К маршруту'
 $('#zoom [data-act=focus]').setAttribute('aria-label','К маршруту')
 $('#pathTools').innerHTML=`<div class="glass pair">${choice('stop','Весь путь',!trail,'Весь путь на этаже')}${choice('start','По шагам',trail)}</div>`+
 btn(flat?'volume':'flat',ic(flat?'Box':'Layers',19)+(flat?'Объём':'Сверху'),'glass angle')
 $('#levels').innerHTML=trip.levels.length>1?`<div class="glass">${trip.levels.slice().sort((a,b)=>b-a).map(n=>choice('level:'+n,n,n===level,n+'-й этаж')).join('')}<\/div>`:''
 const main=transition?'На '+nextLevel+'-й этаж':!trail?(linked?'К аудитории':'По шагам'):last?(linked?'Я на месте':'Готово'):'Дальше'
 const next=trail?'next':nextLevel?'up':'start'
 const previous=trail&&(step>0||prior)?ib('prev','ChevronLeft','Предыдущий шаг'):!trail&&prior?ib('down',trip.direction>0?'ChevronDown':'ChevronUp','На '+prior+'-й этаж'):''
 const hint=trail?leg.hints[step]:nextLevel?
   trip.stairs.name+', '+trip.target.level+'-й этаж, '+trip.target.name:
   prior?leg.hints[0]:''
 const title=trail&&nextLevel?trip.stairs.name:leg.name
 const large=parseFloat(document.documentElement.style.getPropertyValue('--fontRate'))>1.25
 const bar=trail&&leg.hints.length>1?`<div class="segSteps">${leg.hints.map((h,i)=>`<span class="${i<=step?'pastPoint':''}"></span>`).join('')}</div>`:''
 const start=btn('origin',ic('MapPin',16)+'Откуда: '+origin.name+ic('ChevronDown',14),'routeOrigin','Изменить начало маршрута')
 const icon=transition?stairSign():ic(last?'Check':'ArrowRight')
 $('#nav').innerHTML=`<div class="guideTitle"><div><small>${level}‑й этаж${trail&&leg.hints.length>1?', шаг '+(step+1)+' из '+leg.hints.length:''}</small><h1>${title}</h1></div>${!linked?ib('unselect','X','Закрыть маршрут и показать все места'):''}</div>${bar}
 ${start}
 ${hint?btn('read','<span aria-live="polite">'+(large?'Показать подсказку':hint)+'</span>'+ic('Maximize2',16),'guideHint','Развернуть подсказку, '+hint):''}
 <div class="guideRow">${previous}${btn(next,main+icon,'forward')}${!linked?ib('search','LayoutGrid','Выбрать место'):''}</div>`
 if(linked&&startAt.changed){
 const missing=startAt.changed==='missing'
 $('#pathTools').innerHTML='';$('#levels').innerHTML=''
 document.body.classList.add('outdated')
 $('#nav').innerHTML='<div class="guideTitle"><div><small>Маршрут в '+trip.target.name+' устарел</small><h1>'+(missing?'Занятие не найдено':'Место изменилось')+'</h1></div></div><p>'+(missing?'Занятия больше нет в расписании':'Теперь занятие в '+String(startAt.changed).replace(/[^0-9А-Яа-я‑-]/g,'')+'. Проверьте новый адрес.')+'</p><div class="guideRow">'+btn('newPlace',(missing?'К расписанию':'Открыть новое место')+ic('ArrowRight'),'forward')+'</div>'
 }
 $('#nav').scrollTop=0
 const stack=$('#levels .glass'),active=stack?.querySelector?.('.picked')
 if(active&&stack.scrollHeight>stack.clientHeight){
   stack.scrollTop=active.offsetTop-(stack.clientHeight-active.offsetHeight)/2
 }
 markers.innerHTML=''
}
function stairSign(){
 return trip.direction<0?stairIcon.replace('<svg ','<svg style="transform:scaleY(-1)" '):stairIcon
}
let noticeTimer
function notice(text){
 const el=$('#routeNotice')
 clearTimeout(noticeTimer)
 el.hidden=!text
 el.textContent=text||''
 if(text)noticeTimer=setTimeout(()=>{el.hidden=true},2900)
}
function refreshRoute(camera){
 closeSearch()
 manual=!!camera?.manual
 document.body.classList.remove('paletteOpen','longHint')
 reset(camera)
 saveCamera()
}
function beginTrip(from,to){
 const result=directions.build(from,to)
 if(!result){
   notice(from.id===to.id?'Вы уже в этом месте. Выберите другую точку.':'Отсюда нет прохода. Выберите точку в комнате или коридоре.')
   return
 }
 origin=from;trip=result;level=from.level
 selected=null;atLanding=null;picking=whole=false;step=-1
 historySteps={};beforePick=undefined
 notice()
 refreshRoute()
}
function acceptOrigin(ref){
 const point=directions.resolve(ref)
 if(!point||point.id==='point'&&!router.walkable(point)){
   notice('Здесь нет прохода. Нажмите в комнате или коридоре.')
   return
 }
 closeSearch()
 if(trip)return beginTrip(point,trip.target)
 // A searched room can be far outside the current viewport, even on
 // the same floor. Only an exact tap should keep the picker's camera.
 const camera=point.id==='point'?{...viewState(),manual:true}:null
 origin=point;level=point.level;picking=false;atLanding=null
 if(!camera)whole=level>1
 beforePick=undefined
 refreshRoute(camera)
 notice('Теперь выберите, куда идти')
}
function editEndpoints(cmd,arg){
 let camera
 if(cmd==='origin'&&!picking){
   beforePick=viewState()
   if(trip){
     level=origin.level
     whole=level!==1||origin.id==='point'
     atLanding=null
   }else camera=beforePick
   picking=true;step=-1
 }else if(cmd==='cancelPick'&&picking){
   picking=false
   camera=beforePick
   beforePick=undefined
   level=camera?.level||trip?.origin.level||1
   atLanding=restoreLanding(camera)
   step=trip?stepOnFloor(camera?.step):-1
   whole=!!camera?.whole;flat=!!camera?.flat;slant=camera?.slant||0
 }else if(picking&&['entry','spot','locate'].includes(cmd)){
   acceptOrigin(cmd==='entry'?'entry':arg)
   return true
 }else if((cmd==='browse'&&(!linked||picking))||
   (!linked&&!picking&&(cmd==='locate'||cmd==='unselect'))||
   (cmd==='floor'&&level>1&&!guiding())){
   const room=cmd==='locate'?atlas.rooms.get(arg):null
   const next=cmd==='browse'?Number(arg):room?.level||level
   if(next!==1&&!atlas.floors[next])return true
   if(!picking)trip=null
   selected=room;level=next;whole=level!==1;step=-1;atLanding=null
 }else if(cmd==='stairs'&&!guiding()&&level>1){
   atLanding??=router.nearest(selected?directions.resolve(selected.id):origin,level)
   if(!atLanding){notice('На этом этаже нет доступной лестницы');return true}
   selected=null
 }else if(!linked&&(cmd==='spot'||cmd==='plan')){
   beginTrip(origin,directions.resolve(cmd==='spot'?arg:selected?.id))
   return true
 }else return false
 notice()
 refreshRoute(camera)
 return true
}
function guideCommand(cmd,arg){
 if(cmd==='readClose'){$('#reading').close();return true}
 if(cmd==='newPlace'){send("resolve");return true}
 if(editEndpoints(cmd,arg))return true
 if(!guiding())return false
 const leg=section(),last=step===leg.hints.length-1
 const index=trip.levels.indexOf(level),prior=trip.levels[index-1],next=trip.levels[index+1]
 if(cmd==='read'){
 const dialog=$('#reading')
 const hint=step>=0?leg.hints[step]:leg.hints.join(' ')
 const stair=trip.stairs?'<strong>'+trip.stairs.name+'</strong>':''
 dialog.innerHTML='<h2 id="readHeading">'+leg.name+'</h2>'+stair+'<p>'+hint+'</p>'+btn('readClose','К карте','go')
 dialog.showModal();return true
 }
 const active=document.activeElement?.dataset?.act
 function choose(n,at){
 if(!trip.levels.includes(n))return
 if(step>=0)historySteps[level]=step
 level=n
 step=stepOnFloor(at??(step<0?-1:historySteps[level]??0))
 }
 switch(cmd){
 case 'start':step=step<0?stepOnFloor(historySteps[level]??0):step;break
 case 'stop':if(step>=0)historySteps[level]=step;step=-1;break
 case 'prev':if(step>0)step--;else if(prior)choose(prior,trip.legs[prior].hints.length-1);else step=-1;break
 case 'level':choose(+arg);break
 case 'door':if(!next)step=leg.hints.length-1;break
 case 'down':choose(prior);break
 case 'up':choose(next,step<0?-1:0);break
 case 'next':
 if(!last)step++
 else if(next)choose(next,0)
 else if(linked){send("arrived",snapshot());return true}
 else return editEndpoints('unselect')
 break
 case 'flat':case 'volume':flat=cmd==='flat';break
 case 'focus':break
 default:return false
 }
 refreshRoute()
 if(active&&document.body.matches(':focus-within')===false){
 const el=['flat','volume'].includes(active)?$('#pathTools .angle'):$$('[data-act="'+active+'"]').find(b=>b.offsetWidth)||$('.forward')||$('#nav button')
 if(el&&el.getBoundingClientRect().width)el.focus({preventScroll:true})
 }
 return true
}
function guideBounds(){
 const nav=$('#nav').getBoundingClientRect()
 const top=$('#pathTools').getBoundingClientRect().bottom
 const left=W>=560&&H<=510?nav.right:0,bottom=left?H:nav.top
 document.body.style.setProperty('--mid',Math.round((top+bottom)/2)+'px')
 return {left,top,bottom,span:bottom-top}
}
function guideFit(){
 const {left,top,bottom,span}=guideBounds()
 const leg=section(),trail=step>=0
 const all=leg.path.map(p=>project(...p))
 const part=activeSegment(all)
 // Keep the full flight in frame when the step starts or ends at the landing.
 const arrives=level!==trip.origin.level&&(!trail||step===0)
 const leaves=level!==trip.target.level&&(!trail||step===leg.hints.length-1)
 if(arrives||leaves){
   const [x,y,w,h]=trip.stairs.levels[level].stair
   for(const corner of rect(x,y,w,h))part.push(project(...corner))
 }
 let xs=part.map(a=>a[0]),ys=part.map(a=>a[1]),x1=Math.min(...xs),x2=Math.max(...xs),y1=Math.min(...ys),y2=Math.max(...ys)
 const availableX=Math.max(85,W-left-(trip.levels.length>1?174:135))
 const availableY=Math.max(48,span-137)
 scale=Math.min(trail?2.7:level===2?3.05:level===1&&linked?1.47:2.4,availableX/Math.max(1,x2-x1),availableY/Math.max(1,y2-y1))
 baseScale=scale
 tx=(W+left)*.5-(linked?0:10)-(x1+x2)/2*scale
 ty=(top+bottom)/2+6-(y1+y2)/2*scale
}
function guidePins(){
 if(linked&&startAt.changed){markers.innerHTML='';return}
 const {left,top,bottom,span}=guideBounds()
 const leg=section(),trail=step>=0,pts=leg.path.map(p=>getPos(...p))
 const active=activeSegment(pts)
 const [ax,ay]=active[0],[bx,by]=active.at(-1)
 const line=points=>points.map(([x,y],i)=>`${i?'L':'M'}${rnd(x)} ${rnd(y)}`).join('')
 const color='#08795d'
 let arrows=''
 for(let j=1;j<active.length;j++){
 const [x,y]=active[j-1],[u,v]=active[j],d=Math.hypot(u-x,v-y)
 let n=d<33?0:Math.max(1,Math.floor(d/60))
 for(let i=1;i<=n;i++){
 const t=i/(n+1)
 arrows+=`<path d="M-2 -2.5L1 0 -2 2.5" transform="translate(${rnd(x+(u-x)*t)} ${rnd(y+(v-y)*t)}) rotate(${Math.atan2(v-y,u-x)*180/Math.PI})" stroke="#dbffec" stroke-width="1.85"/>`
 }}
 const index=trip.levels.indexOf(level),prior=trip.levels[index-1],next=trip.levels[index+1]
 const end=(!trail||step===leg.hints.length-1)
 const drawDot=(x,y,fill,r=7)=>`<circle cx="${x}" cy="${y}" r="${r+7}" fill="${fill}" opacity=".16"/><circle cx="${x}" cy="${y}" r="${r}" fill="${fill}" stroke="white" stroke-width="3"/>`
 const path=`<svg class="inkPath" width="${W}" height="${H}" aria-hidden="true"><g stroke-linejoin="round" stroke-linecap="round" fill="none"><path d="${line(pts)}" stroke="#fff" stroke-width="10"/><path d="${line(pts)}" stroke="#8cab9c" stroke-width="5" stroke-dasharray="5 6"/>
 <path d="${line(active)}" stroke="#fff" stroke-width="14"/><path d="${line(active)}" stroke="${color}" stroke-width="9" class="legLine"/>${arrows}</g>
 ${drawDot(ax,ay,color,8)}${drawDot(bx,by,end&&next?'#d38221':'#0d443b')}</svg>`
 
 const tag=(text,x,y,kind,act,aria)=>{
 const up=kind.includes('above')
 const tooClose=y<(top+16)||y>(bottom-15)||x<left+40||x>W-40
 if(tooClose)return ''
 const dx=Math.max(left+62,Math.min(W-62,x))
 let stem=0
 if(kind.includes('stairsPin')||(prior&&!next&&kind==='fromHere')){
   // Move the sign above the flight so the handrails and landing stay visible.
   const stairTop=Math.min(...rect(...trip.stairs.levels[level].stair).map(p=>getPos(...p)[1]))
   const bends=next?active.filter(([u])=>Math.abs(x-u)<57):[]
   const above=Math.min(stairTop,...bends.map(([,v])=>v))
   stem=Math.max(0,Math.min(y-top-67,y-above))
 }
 const py=up?y-15-stem:y+14
 const style=`style="left:${dx}px;top:${py}px;--offset:${x-dx}px;--stem:${stem}px"`
 return act?btn(act,text,'sign '+kind,aria).replace('type="button"',style+' type="button"'):`<span ${style} class="sign ${kind}" role="img" aria-label="${aria}">${text}</span>`
 }
 const from=prior?(prior===2?'Со ':'С ')+prior+'-го':origin.short
 const startIcon=prior?(trip.direction>0?'ChevronDown':'ChevronUp'):origin.icon
 let signs=(!trail||step===0)?tag(ic(startIcon,16)+from,ax,ay,'fromHere',prior?'down':'',prior?trip.stairs.name+', '+from+' этажа':from):''
 if(end){
 const badge=next?stairSign()+leg.short:ic(trip.target.icon,17)+trip.target.short
 const aria=next?trip.stairs.name+', '+(trip.direction>0?'Подняться':'Спуститься')+' на '+next+'-й этаж':!trail?'Последний шаг к '+trip.target.name:trip.target.name
 signs+=tag(badge,bx,by,next?'stairsPin above':'arrPin above',next?'up':!trail?'door':'',aria)
 }
 const labels=level===1?[[382,540,'128'],[617,583,'100А'],[844,661,'106'],[855,585,'WC'],[990,464,'Столовая']]:atlas.floors[level].rooms.filter(r=>r.number).map(r=>[...r.center,r.number])
 if(scale>.5)for(let [x,y,t] of labels){
 const [u,v]=getPos(x,y)
 if(u<left+33||u>W-32||v<top+18||v>bottom-16||Math.hypot(ax-u,ay-v)<48||Math.hypot(bx-u,by-v)<78)continue
 
 signs+=`<span class="roomTag" role="img" aria-label="${t}" style="left:${u}px;top:${v}px">${t}</span>`
 }
 markers.innerHTML=path+signs
 const controls=[$('#zoom'),$('#levels')].map(b=>b.getBoundingClientRect())
 guideLabelLayout($$('.sign'),$$('.roomTag'),controls,{left,right:W,top,bottom},active,pts)
}


window.hideLayer=()=>{
 if($('#reading').open){$('#reading').close();return true}
 if(open){closeSearch();return true}
 if(document.body.classList.contains('longHint')){handle('foldText');return true}
 if(document.body.classList.contains('paletteOpen')){document.body.classList.remove('paletteOpen');return true}
 return false
}
window.leaveSteps=()=>{if(step>=0){handle('stop');return true}return false}
header()
$('#query').addEventListener('focus',()=>{if(!open)search()})
$('#query').addEventListener('input',()=>search())
function saveCamera(){
 if(!painted)return
 clearTimeout(saver)
 const next=snapshot()
 if(options.zoomOut){
  const [x,y]=getPos(377,714)
  next.x=x/W;next.y=y/H
 }
 send('camera',next)
}
document.addEventListener('visibilitychange',()=>{if(document.hidden)cancelGesture()})
window.addEventListener('blur',cancelGesture)
let resizeTimer=0
// A retained entrance belongs to the current campus screen. On exit discard
// selections and gestures, but leave an untouched overview completely intact.
function atEntranceOverview(){
 return level===1&&!picking&&origin.id==='entry'&&!guiding()&&!whole&&!flat&&!slant&&!manual&&step===-1
}
function resetEntrance(){
 if(!options.zoomOut||linked)return
 initialCamera=null
 if(drag)dropPointers()
 if($('#reading').open)$('#reading').close()
 notice()
 if(open)closeSearch()
 if($('#hits').childElementCount)$('#hits').replaceChildren()
 if(document.activeElement!==document.body)document.activeElement?.blur()
 historySteps={}
 const changed=!atEntranceOverview()||
   document.body.matches('.longHint,.paletteOpen')||stage.clientWidth!==W||stage.clientHeight!==H
 if(changed){
  selected=null;trip=null;picking=false;origin=directions.resolve('entry');beforePick=undefined;atLanding=null;step=-1;level=1;slant=0;whole=flat=manual=false
  document.body.classList.remove('longHint','paletteOpen')
  document.body.style.removeProperty('--mid')
  if(painted)reset()
  else prepare()
 }else if(painted){
  // A restored camera can be offset after a rotation even if the user never panned.
  overviewFit()
  if(tx!==painted.tx||ty!==painted.ty||scale!==painted.scale)draw()
 }
 saveCamera()
}
window.addEventListener('resize',()=>{
 clearTimeout(resizeTimer)
 resizeTimer=setTimeout(()=>{
  if(!painted||W===stage.clientWidth&&H===stage.clientHeight)return
  if(drag)cancelGesture()
  // The native toolbar can return one frame after resetEntrance. Fit the
  // clean overview to its new bounds without discarding any manual camera.
  reset(options.zoomOut&&atEntranceOverview()?null:snapshot())
 },70)
})
function back(full){
 if(hideLayer())return
 if(picking)return handle('cancelPick')
 if(full)return send('collapse')
 if(!linked&&leaveSteps())return
 if(!linked&&guiding())return handle('unselect')
 if(!guiding()&&(selected||atLanding))return handle('floor')
 if(!linked&&level>1)return handle('browse','1')
 send('back')
}
receive(msg=>{
 if(msg.type==='resetEntrance')return resetEntrance()
 if(msg.type==='back')back(msg.value)
})
// Load the controls' fonts while the scene is prepared, then paint the first
// viewBox once, using the final label sizes and (if present) saved camera.
canvas.hidden=true
document.body.inert=true
prepare()
fonts.then(()=>{
 if(W!==stage.clientWidth||H!==stage.clientHeight)prepare()
 fit(initialCamera)
 canvas.hidden=false
 document.body.inert=false
 // A hidden entrance may not receive an animation frame until Compose reveals it.
 // fit() has already drawn the plan and resolved the vestibule in viewport coordinates.
 function announceReady(){
  const [x,y]=getPos(377,714)
  send('ready',{x:x/W,y:y/H});saveCamera()
 }
 if(options.zoomOut)announceReady()
 else requestAnimationFrame(announceReady)
})
})
