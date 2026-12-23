// node tools/previewFloors.mjs /path/to/preview.html
// Package the same HTML, styles, plans and renderer as the Android WebView.
import { readFileSync, writeFileSync } from 'node:fs'

const dir=new URL('../app/src/main/assets/campus/',import.meta.url)
const asset=name=>readFileSync(new URL(name,dir),'utf8')
const inline=(name,type)=>'data:'+type+';base64,'+readFileSync(new URL(name,dir)).toString('base64')
const plans=Object.fromEntries([2,3,4,5].map(n=>[n,
  readFileSync(new URL('../data/src/main/assets/campus/level'+n+'.json',import.meta.url),'utf8')]))
const spots=JSON.parse(asset('ground.json'))
for(const spot of spots)spot.name=spot.cat==='Аудитория'?'Аудитория 1‑'+spot.short:spot.short
const input={spots,plans,legs:JSON.parse(asset('route.json'))}

function preview(start,options){
 const root=document.documentElement
 root.dataset.mode=matchMedia('(prefers-color-scheme:dark)').matches?'night':'light'
 root.dataset.paint='pine'
 root.style.setProperty('--fontRate',1)
 const preset=/^#231-(301|305|312|338)$/.exec(location.hash)
 const route=!!preset||location.hash==='#route'
 const level=preset?2:Number(location.hash.slice(1))||1
 function open(hash){
   if(hash===location.hash)return
   location.hash=hash
 }
 window.addEventListener('hashchange',()=>location.reload())
 function send(type){
   if(type==='arrived')open('#3')
   if(type==='back'&&route)open('#3')
 }
 start({...options,state:{level,route,origin:preset?'1-231':'entry',targetId:preset?'1-'+preset[1]:route?'1-312':undefined}},send,()=>{})
 if(route){
   // Android supplies a native back arrow. In the standalone file keep
   // the corresponding control in the card, clear of the floor selector.
   const back=document.createElement('button')
   back.className='ib'
   back.setAttribute('aria-label','К плану')
   back.title='К плану'
   back.innerHTML='<svg width="21" height="21" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20 12H4m7-7-7 7 7 7"/></svg>'
   back.onclick=()=>open('#3')
   const place=()=>document.querySelector('.guideTitle')?.prepend(back)
   new MutationObserver(place).observe(document.querySelector('#nav'),{childList:true})
   place()
 }
}
const connection='function connect(start){('+preview.toString()+')(start,'+JSON.stringify(input)+')}'
const html=asset('floor.html')
 .replace(/<link rel="stylesheet" href="([^"]+)">/g,(_,file)=>'<style>'+asset(file)
    .replace(/url\((font\d+\.woff2)\)/g,(_,name)=>'url('+inline(name,'font/woff2')+')')+'</style>')
 .replace(/<script src="([^"]+)"><\/script>/g,(_,file)=>'<script>'+(file==='channel.js'?connection:asset(file))+'</script>')
writeFileSync(process.argv[2],html)
