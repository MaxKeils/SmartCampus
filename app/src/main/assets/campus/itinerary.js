// Named endpoints are always resolved against the current plans. Only a point
// explicitly picked on the map needs coordinates in saved state.
class FloorDirections {
  constructor(atlas, spots, authored, router) {
    this.router = router
    this.atlas = atlas
    this.spots = spots
    this.authored = authored
  }

  resolve(ref) {
    const id = typeof ref==='string' ? ref : ref?.id
    if (id==='entry') return {id,level:1,x:377,y:714,name:'Главный вход',short:'Вход',icon:'DoorOpen'}
    if (id==='point') {
      const {level,x,y}=ref
      if (!Number.isInteger(level)||level<1||level>5||!Number.isFinite(x)||!Number.isFinite(y)) return null
      return {id,level,x,y,name:'Точка, '+level+'-й этаж',short:'Старт',icon:'MapPin'}
    }
    const room=this.atlas.rooms.get(id)
    if (room) {
      const [x,y]=room.center
      return {id,level:room.level,x,y,name:room.name,short:room.name,icon:'GraduationCap'}
    }
    const spot=this.spots.find(item=>item.id===id)
    if (!spot) return null
    const [x,y]=spot.path.at(-1)
    const name=spot.cat==='Аудитория'?'1‑'+spot.short:spot.short
    return {id,level:1,x,y,name,short:name,icon:spot.icon}
  }

  build(origin, target) {
    if (!origin||!target||origin.id===target.id) return null
    const direction=Math.sign(target.level-origin.level)
    const levels=Array.from({length:Math.abs(target.level-origin.level)+1},(_,i)=>origin.level+i*direction)
    const fromEntry=origin.id==='entry'
    if (fromEntry && target.level===1) {
      const ground=this.spots.find(spot=>spot.id===target.id)
      return ground?{origin,target,levels,direction,legs:{1:ground},stairs:null}:null
    }

    const journey=this.router.journey(origin,target)
    if (!journey) return null
    const {path,stairs}=journey
    // Landmark instructions may annotate a walk, but must never replace the
    // geometry whose length won the comparison. Fall back to generated steps
    // if the plan changes and the known segments no longer fit.
    const landmarks=fromEntry && target.id==='1-312' && stairs?.id==='central'
    const legs={}
    for (const n of levels) {
      const notes=landmarks && this.authored?.[n]
      if (notes?.ranges?.at(-1)?.[1]===path[n].length-1) {
        legs[n]={...notes,path:path[n]}
        continue
      }
      const next=n===target.level?null:n+direction
      const fromStair=n!==origin.level
      const {ranges,hints}=this.steps(path[n],fromStair,target.name,next,direction,stairs)
      legs[n]={name:next?(direction>0?'Подъём':'Спуск')+' на '+next+'-й этаж':
        (target.icon==='GraduationCap'?'Аудитория ':'')+target.name,
        path:path[n],short:next?'На '+next+'-й':target.short,ranges,hints}
    }
    return {origin,target,levels,direction,legs,stairs}
  }

  // Combine short jogs at doorways into the same instruction. The highlighted
  // segment still follows every vertex in the navigable polyline.
  steps(points,fromStair,end,next,direction,stairs) {
    const last=points.length-1, turns=[0], hints=[], ranges=[]
    const verb=direction>0?'Поднимитесь':'Спуститесь'
    if(fromStair&&next){
      return {hints:['На площадке перейдите к следующему пролёту. '+verb+' на '+next+'-й этаж.'],ranges:[[0,last]]}
    }
    let distance=0
    for(let i=1;i<last;i++){
      const [x,y]=points[i], [a,b]=points[i-1], [u,v]=points[i+1]
      distance+=Math.hypot(x-a,y-b)
      const angle=Math.abs(Math.atan2((x-a)*(v-y)-(y-b)*(u-x),(x-a)*(u-x)+(y-b)*(v-y)))
      // Keep a sharp corridor turn even if the previous turn was just
      // inside a doorway. Minor bends around a jamb can stay together.
      const remaining=Math.hypot(x-points[last][0],y-points[last][1])
      if((angle>1.22 && distance>=5 && remaining>4)||(angle>.55 && distance>=18 && remaining>10)){
        turns.push(i)
        distance=0
      }
    }
    turns.push(last)
    for(let i=0;i<turns.length-1;i++){
      const a=turns[i],b=turns[i+1]
      ranges.push([a,b])
      let lead=fromStair?'Выйдите с лестничной площадки. ':''
      if(a>0){
        const [x,y]=points[a], [p,q]=points[a-1], [u,v]=points[a+1]
        const cross=(x-p)*(v-y)-(y-q)*(u-x)
        lead=cross===0?'':cross>0?'Поверните направо. ':'Поверните налево. '
      }
      if (b===last && next) {
        const approach=last===1&&Math.hypot(points[0][0]-points[1][0],points[0][1]-points[1][1])<4?
          '':'Пройдите '+stairs.approach+'. '
        hints.push(lead+approach+verb+' на '+next+'-й этаж.')
      } else if (b===last) hints.push(lead+'Пройдите до отметки «'+end+'».')
      else hints.push(lead+(a===0&&!fromStair?'Идите до первого поворота.':'Следуйте до следующего поворота.'))
    }
    return {hints,ranges}
  }
}
