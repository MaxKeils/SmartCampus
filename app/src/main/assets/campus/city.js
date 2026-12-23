// The native controls select a camera. This page only handles the 3D scene.
connect((options, send, receive) => {
  const canvas = document.querySelector('canvas')
  const labels = document.querySelector('#labels')
  const viewer = Vyat.init(canvas)
  const roads = [[213,367,'Защитников Отечества',-90],[605,208,'Владимирская',-90],
    [366,65,'Преображенская',0],[365,634,'Спасская',0],[671,373,'Московская',0]]
  const pointers = new Map()
  let preset = options.preset, a = options.camera || Vyat.views[preset].slice()
  let moved = !!options.camera, tracking, streets = options.streets
  let rendered, frame, quickFrame, timer
  const clamp = (v, min, max) => Math.max(min, Math.min(v, max))
  function snapshot() {
    const [x,y] = viewer.project(362,513.2,2.5)
    return {preset,moved,a,x:x/100,y:y/100}
  }
  function updateLabels() {
    if (labels.childElementCount) labels.replaceChildren()
    if (rendered?.preset !== 7 || rendered.moved || !streets) return
    for (const [x,z,title,angle] of roads) {
      let [u,v] = viewer.project(x,z,.1)
      if ((angle === 0 && v < 3) || v > 96) continue
      if (title === 'Московская') u = Math.min(87,u)
      const label = document.createElement('span')
      label.textContent = title
      label.style.cssText = 'left:'+u+'%;top:'+v+'%;rotate:'+angle+'deg'
      labels.append(label)
    }
  }
  function draw(quick, entering = false) {
    const w = canvas.clientWidth, h = canvas.clientHeight
    if (!w || !h) return
    const sameView = rendered && rendered.w === w && rendered.h === h &&
      rendered.preset === preset && a.every((v,i) => v === rendered.a[i])
    // The renderer preserves its buffer. Never downgrade a settled, unchanged view.
    if (!sameView || (!quick && rendered.quick)) {
      const ratio = Math.min(quick ? .82 : 2, (quick ? 620 : 1340) / Math.max(w, h))
      const camera = a.slice()
      camera[3] *= Math.max(preset === 7 ? 1.18 : 1, w / h * (preset === 7 ? 1.19 : .91))
      viewer.draw(camera, Math.round(w * ratio), Math.round(h * ratio), quick)
    } else if (moved === rendered.moved) {
      return
    } else {
      quick = rendered.quick
    }
    const first = !rendered
    rendered = {w,h,preset,moved,quick,a:a.slice()}
    updateLabels()
    if (!quick && !entering) send('camera',snapshot())
    if (first) send('ready')
  }
  function schedule(quick) {
    // The last input wins, including a release or preset before the next vsync.
    quickFrame = quick
    if (frame == null) frame = requestAnimationFrame(() => {
      frame = null
      draw(quickFrame)
    })
  }
  function finish(entering = false) {
    if (frame != null) cancelAnimationFrame(frame)
    frame = null
    clearTimeout(timer)
    draw(false, entering)
  }
  function change(manual=true) {
    a[3] = clamp(a[3],48,575)
    a[5] = clamp(a[5],26,89.99)
    moved = manual
    schedule(manual)
    clearTimeout(timer)
    // A stationary finger should get the same detail as a released drag.
    if (manual) timer=setTimeout(()=>schedule(false),230)
  }
  function zoom(k) {
    const distance = a[3] / k
    const front = Math.cos((a[4]-180)*Math.PI/180) > .64 && a[5] < 73
    if (k>1 && (preset===0 || preset===8) && distance<65 && front) {
      // Project only after committing this exact camera. 'inside' includes the camera state.
      a[3] = Math.max(65,Math.min(a[3],74))
      moved = true
      finish(true)
      const door = snapshot()
      if (door.x>.04 && door.x<.96 && door.y>.04 && door.y<.96) {
        pointers.clear()
        send('inside',door)
        return
      }
    }
    a[3] = distance
    change()
  }
  function begin() {
    const [p,q] = pointers.values()
    tracking = p && {x:p.x, y:p.y, theta:a[4], phi:a[5],
      span:q?Math.hypot(q.x-p.x,q.y-p.y):0}
  }
  canvas.onpointerdown=e=>{
    canvas.setPointerCapture(e.pointerId)
    pointers.set(e.pointerId,e)
    begin()
  }
  canvas.onlostpointercapture=e=>{
    if (!pointers.delete(e.pointerId)) return
    begin()
    if (!pointers.size) schedule(false)
  }
  function cancelGesture() {
    pointers.clear()
    begin()
    finish()
  }
  window.addEventListener('blur',cancelGesture)
  document.addEventListener('visibilitychange',()=>{
    if (document.hidden) cancelGesture()
  })
  canvas.onpointermove=e=>{
    if (!pointers.has(e.pointerId)) return
    pointers.set(e.pointerId,e)
    if (tracking.span) {
      const prev=tracking.span
      begin()
      if (tracking.span !== prev) zoom(tracking.span/prev)
    } else {
      const theta = tracking.theta - (e.x-tracking.x)*.35
      const phi = clamp(tracking.phi + (e.y-tracking.y)*.23,26,89.99)
      if (a[4] === theta && a[5] === phi) return
      a[4] = theta
      a[5] = phi
      change()
    }
  }
  canvas.onwheel=e=>{e.preventDefault();zoom(Math.exp(clamp(-e.deltaY*.003,-.15,.15)))}
  canvas.addEventListener('webglcontextlost',()=>send('error'),{once:true})
  receive(({type,value})=>{
    switch (type) {
      case 'preset': preset=value; a=Vyat.views[value].slice(); change(false);break
      case 'street': streets=value; updateLabels();break
      case 'turn': a[4]+=value; change();break
      case 'zoom': zoom(value);break
    }
  })
  new ResizeObserver(()=>{
    if (rendered?.w !== canvas.clientWidth || rendered?.h !== canvas.clientHeight) {
      schedule(moved && pointers.size > 0)
    }
  }).observe(canvas)
  draw(false)
})
