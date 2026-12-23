// Clip each segment to the padded label. A bent route can pass underneath
// a room number even if both its endpoints are far from that room.
function coversTrail(box, points, pad = 8) {
  for (let i = 1; i < points.length; i++) {
    const [x,y] = points[i-1], [u,v] = points[i]
    const left = box.left-pad, right = box.right+pad
    const top = box.top-pad, bottom = box.bottom+pad
    if (Math.max(x,u)<left || Math.min(x,u)>right || Math.max(y,v)<top || Math.min(y,v)>bottom) continue
    if (x===u || y===v) return true
    const a = (left-x)/(u-x), b = (right-x)/(u-x)
    const c = (top-y)/(v-y), d = (bottom-y)/(v-y)
    if (Math.max(0,Math.min(a,b),Math.min(c,d)) <= Math.min(1,Math.max(a,b),Math.max(c,d))) return true
  }
  return false
}

function guideLabelLayout(signs, rooms, controls, view, active, path) {
  const taken = [...controls]
  const blocked = r => taken.some(b => r.right+5>b.left && r.left<b.right+5 &&
    r.top<b.bottom+5 && r.bottom+5>b.top)
  // Prefer a narrow clearance over hiding a turn on small screens.
  function penalty(rect) {
    if (!coversTrail(rect,active,11)) return coversTrail(rect,path) ? 100 : 0
    if (!coversTrail(rect,active,6)) return 1000
    return coversTrail(rect,active,0) ? 10000 : 3000
  }
  const measure = node => ({node,box:node.getBoundingClientRect()})
  const labels = signs.map(measure), numbers = rooms.map(measure)
  // Reserve the next-floor button before placing the return label.
  for (const {node,box} of labels.reverse()) {
    const start = node.classList.contains('fromHere')
    const [x,y] = start ? active[0] : active.at(-1)
    const stem = parseFloat(node.style.getPropertyValue('--stem')) || 0
    const half = box.width/2
    let best
    function tryVertical(above,extra) {
      const gap = 15 + extra + (above ? stem : 0)
      const top = above ? y-gap-box.height : y+gap
      const bottom = top+box.height
      if (top<view.top+3 || bottom>view.bottom-3) return
      let min = view.left+half+4, max = view.right-half-4
      for (const ctl of controls) {
        if (top>=ctl.bottom+5 || bottom+5<=ctl.top) continue
        if (ctl.left>(view.right+view.left)/2) max = Math.min(max,ctl.left-half-5)
        else min = Math.max(min,ctl.right+half+5)
      }
      if (min>max) return
      for (const dx of [0,13-half,half-13]) {
        const center = Math.max(min,Math.min(max,x+dx))
        const rect = {top,bottom,left:center-half,right:center+half}
        if (blocked(rect)) continue
        const score = Math.abs(center-x) + (above===start ? 40 : 0) + extra*8 + penalty(rect)
        if (!best || score<best.score) best = {score,rect,above,center,extra}
      }
    }
    tryVertical(!start,0)
    tryVertical(start,0)
    // At a hairpin both the approach and the exit may be directly above
    // and below the pin. A side label keeps the last turn visible.
    if (!best || best.score>=1000) for (const side of ['left','right']) {
      const center = x + (side==='left' ? -1 : 1)*(half+15)
      const rect = {top:y-box.height/2,bottom:y+box.height/2,left:center-half,right:center+half}
      if (rect.left<view.left+3 || rect.right>view.right-3 ||
          rect.top<view.top+3 || rect.bottom>view.bottom-3 || blocked(rect)) continue
      const score = penalty(rect)+65
      if (!best || score<best.score) best = {rect,center,side,score}
    }
    // Extend the leader only when all four adjacent positions are obstructed.
    for (let extra=15; extra<=60 && (!best || best.score>=1000); extra+=15) {
      tryVertical(!start,extra)
      tryVertical(start,extra)
    }
    if (!best) {
      node.remove()
      continue
    }
    const {rect,above,center} = best
    taken.push(rect)
    node.classList.toggle('above',!!above)
    if (best.side) node.classList.add('on-'+best.side)
    const offset = Math.max(13-half,Math.min(half-13,x-center))
    const leader = (above ? stem : 0) + (best.extra || 0)
    if (leader) {
      node.classList.add('extended')
      node.style.setProperty('--stem',leader+'px')
      // Keep the return control and room numbers clear of the connector.
      const lineX = center+offset
      taken.push({left:lineX-1,right:lineX+1,
        top:above ? rect.bottom : y+8,bottom:above ? y-8 : rect.top})
    }
    node.style.left = center+'px'
    node.style.top = (above ? rect.bottom : rect.top)+'px'
    node.style.setProperty('--offset',offset+'px')
  }
  for (const {node,box} of numbers) {
    if (blocked(box) || coversTrail(box,path)) node.remove()
    else taken.push(box)
  }
}
