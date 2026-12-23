// Indices in each surveyed level's stairs array. The short steps by the
// right wing and the raked auditorium do not connect adjacent floors.
const upperStairIndices = {
  2:{west:5, east:0, dining:2},
  3:{west:5, east:2, dining:3},
  4:{west:2, east:0},
  5:{west:2, east:0},
}

// Photographs face the opposite way to the ground-floor map. Register each
// plan at the central stair and its corridor, keeping both wings to scale.
class CampusAtlas {
  constructor(plans) {
    this.floors = {}
    this.rooms = new Map()
    for (const [key, text] of Object.entries(plans)) {
      const source = JSON.parse(text)
      const level = Number(key)
      const [ox, oy] = source.origin
      const width = source.contour.map(p => p[0])
      const unit = 1348 / (Math.max(...width) - Math.min(...width))
      const X = x => 487 + (ox - x) * unit
      const Y = y => 624 + (oy - y) * unit
      const point = ([x,y]) => [X(x), Y(y)]
      const box = ([x,y,u,v]) => [X(u), Y(v), (u-x)*unit, (v-y)*unit]
      const rooms = source.rooms.map(([number,...bounds]) => {
        const [x,y,w,h] = box(bounds)
        const id = /^\d/.test(number) ? '1-'+number : null
        const room = {number, id, level, name:id?.replace('-', '‑'), x,y,w,h, center:[x+w/2,y+h/2]}
        if (id) this.rooms.set(id, room)
        return room
      })
      const stairs = source.stairs.map(box)
      const central = stairs.find(([x,,w]) => x < 487 && x+w > 487)
      const shafts = (source.shafts||[]).map(box)
      const vertical = source.v.map(([x,a,b,...g])=>[X(x), Y(b), Y(a), g.reverse().map(Y)])
      const horizontal = source.h.map(([y,a,b,...g])=>[Y(y), X(b), X(a), g.reverse().map(X)])
      this.floors[key] = {
        rooms, stairs, central, shafts, vertical, horizontal, contour:source.contour.map(point),
        flights:stairs.map((stair,i) => {
          const side = i === upperStairIndices[level]?.dining
          return stairGeometry(stair, shafts, side ? horizontal : vertical, side)
        }),
        landing:central && central[1]+8,
        labels:rooms.filter(r=>r.number).sort((a,b)=>
          Number(b.id==='1-312')-Number(a.id==='1-312')||b.w*b.h-a.w*a.h),
        voids:source.voids.map(box), columns:source.columns.map(point),
        door:source.targetDoor && point(source.targetDoor),
      }
    }
    this.orderedRooms=[...this.rooms.values()].sort((a,b)=>a.number<b.number?-1:1)
  }

}

// The renderer and router use the same tread and handrail extents. Keep the
// landing clear at the two short flights on level 3 and beside the 406А door.
function stairGeometry(stair, shafts, walls, side) {
  // The dining stair opens on the right. Work along the flight, then map
  // the treads and the rail endpoints back into the plan's coordinates.
  const orient = side ? ([x,y,w,h]) => [y,x,h,w] : box => box
  const [x,y,w,h] = orient(stair)
  if (w > 75) return {stair, treads:[[x+3,y+3,w-6,h-6]], rails:[]}
  const shaft = shafts.find(box => {
    const [u,v] = orient(box)
    return u>x && u<x+w && v>y && v<y+h
  })
  const [sx,,sw] = shaft ? orient(shaft) : [x+w/2-1,y,2,h]
  const inset = Math.min(11,h*.22)
  const top = y + (h < 20 ? 1.5 : inset)
  let bottom = y+h - (h < 20 ? 9 : inset*.6)
  for (const [axis,,,doors] of walls) {
    if (Math.abs(axis-x) > .01 && Math.abs(axis-x-w) > .01) continue
    for (const door of doors) {
      if (door > y+h/2 && door < y+h) bottom = Math.min(bottom,door-5.5)
    }
  }
  const treads = [[x+2,top,sx-x-2,bottom-top], [sx+sw,top,x+w-sx-sw-2,bottom-top]]
  const rails = [x+2,sx,sx+sw,x+w-2].map(u => [...orient([u,top,u,bottom]),1.8])
  return {stair, shaft, side, treads:treads.map(orient), rails}
}

// Reuse the ground-floor projection, depth ordering, lighting and furniture.
// Rooms describe finishes only. Wall runs preserve recesses and shared doors.
function drawUpperFloor(data, destination, painter, activeStair = null) {
  const {zone,tiles,hor,vert,wall,steps,plant,table,seats,add,block,stroke,label} = painter
  const {contour,rooms,flights,columns,voids,vertical,horizontal} = data
  const palette = ['#e3e6f6','#dcebe5','#f5e7ce','#dce9f1','#e4ece4']
  const xs = contour.map(p=>p[0])
  const left = Math.min(...xs), right = Math.max(...xs)
  zone(left,615,right-left,18,'#fff7e6')
  tiles(left+1,615,right-left-2,18,13)
  for (let i=0;i<contour.length;i++){
    const [x,y] = contour[i], [u,v] = contour[(i+1)%contour.length]
    wall(x,y,u,v,6.2,14)
  }
  for (const line of horizontal) hor(...line,3.3,10)
  for (const line of vertical) vert(...line,3.3,10)
  rooms.forEach(({id,number,x,y,w,h},i)=>{
    const wc = number==='WC'
    const tint = wc?'#caece7':number?palette[i%palette.length]:'#e5ebe9'
    zone(x+1,y+1,w-2,h-2,id && id===destination?'#92dbb9':tint)
    if (wc || w<24 || h<26) return
    if (w>98 && h>73) {
      for (let u=x+20;u<x+w-12;u+=34) for(let v=y+18;v<y+h-12;v+=32) table(u,v,.23)
      plant(x+w-9,y+9)
    } else if (w>=43 && h>=37 && i%4!==1) {
      const n=Math.min(6,Math.floor((w-9)/13)), m=Math.min(3,Math.floor((h-13)/12))
      seats(x+(w-13*n)/2+1,y+(h-12*m)/2,n,m,13,12)
      add(x+w/2,y+6,block(x+w*.24,y+4,w*.52,2.3,5,'#568371','#386957','#4b786b'))
    } else if (w>=32 && h>=33) {
      table(x+w/2,y+h/2,i*.13)
      if(w>43) plant(x+7,y+8)
    }
  })
  for(const [x,y] of columns) add(x,y,block(x-2.5,y-2.5,5,5,12,'#fffef9','#99adae','#c1cfc9'))
  for(const [x,y,w,h] of voids){
    zone(x+2,y+2,w-4,h-4,'#bad1cf')
    zone(x+5,y+5,w-10,h-10,'#e8f0f0')
    const hatch=[]
    for(let d=12;d<w+h-12;d+=12){
      const start=Math.max(6,d-h+6),end=Math.min(w-6,d-6)
      if(start<end)hatch.push(stroke([[x+start,y+d-start],[x+end,y+d-end]],'#7c9e9d45',1))
    }
    add(x+w/2,y+h/2,hatch.join('')+label(x+w/2,y+h/2,'Нет прохода',10,'#41685e'))
  }
  for(const {stair,treads,rails,shaft,side} of flights) {
    const [x,y,w,h]=stair, active = stair===activeStair
    zone(x+1,y+1,w-2,h-2,active?'#f4d49c':'#ede5cc')
    for (const tread of treads) steps(...tread,8,side)
    if(shaft) {
      const [sx,sy,sw,sh]=shaft
      const line=(a,b)=>stroke([[a,sy,9],[b,sy+sh,9]],'#6d8387',1.25)
      add(sx+sw/2,sy+sh,block(sx,sy,sw,sh,9,'#d1e1e2','#a3b6b8','#95abae')+
        line(sx,sx+sw)+line(sx+sw,sx))
    }
    for (const [x1,y1,x2,y2,width] of rails) {
      const bar = z=>[[x1,y1,z+6],[x2,y2,z]]
      add(x2,y2,stroke(bar(6),'#936933',width)+stroke(bar(7),'#ffdfa1',.95))
    }
  }
}
