// Run from the Android project with node --test tools/tests/floor.test.mjs
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import { runInNewContext } from 'node:vm'

const asset = name => readFileSync(new URL('../../app/src/main/assets/campus/' + name, import.meta.url), 'utf8')
const scripts = [...asset('floor.html').matchAll(/<script src="([^"]+)"/g)].map(match=>match[1])
const source = scripts.filter(file=>file!=='channel.js').map(asset).join('\n')

test('the Android map resource filter accepts all script and stylesheet names', () => {
  for (const page of ['floor.html','city.html']) {
    for (const [,file] of asset(page).matchAll(/<(?:script|link) [^>]*(?:src|href)="([^"]+)"/g)) {
      assert.match(file,/^[a-z0-9.-]+\.(?:js|css)$/,page+' includes a blocked resource '+file)
      assert.ok(asset(file).length)
    }
  }
})
const plans = Object.fromEntries([2,3,4,5].map(n=>[n,
  readFileSync(new URL(`../../data/src/main/assets/campus/level${n}.json`, import.meta.url), 'utf8')]))
const spots = JSON.parse(asset('ground.json'))

// Drive the shipped pointer handlers, camera and SVG in a simulated viewport.
async function floor(state = {}, width = 400, height = 800) {
  const frames = new Set(), events = new Map(), boxes = [], cameras = [], nodes = new Map()
  const timers = new Set(), messages = []
  const noop = () => {}
  function node(key) {
    if (!nodes.has(key)) {
      const attrs = new Map()
      nodes.set(key, {
        clientWidth: width, clientHeight: height, offsetWidth: 68, offsetHeight: 30,
        style: {setProperty: noop, removeProperty:noop,getPropertyValue: () => ''}, classList: {contains:()=>false,add: noop, remove: noop, toggle: noop},
        getBoundingClientRect() {return {left: 0, top: key === '#nav' ? (nodes.get('#stage')?.clientHeight??height)-100 : 0, right: 400, bottom: 90}},
        getAttribute: name => attrs.get(name),
        setAttribute(name, value) {
          attrs.set(name, value)
          if (key === '#plan' && name === 'viewBox') boxes.push(value.split(' ').map(Number))
        },
        insertAdjacentHTML: noop, setPointerCapture: noop, blur: noop, focus: noop, closest: () => null, matches:()=>false,replaceChildren:noop,
        addEventListener(type, fn) {
          if (key === '#query' && type === 'input') this.input=fn
          if (key !== '#stage') return
          if (!events.has(type)) events.set(type, [])
          events.get(type).push(fn)
        }
      })
    }
    return nodes.get(key)
  }
  const pins = Array.from({length: 7}, (_, i) => node('pin' + i))
  let click, onResize, command
  const document = {
    documentElement: node('html'), body: node('body'), fonts: {load: noop},
    addEventListener(type, fn) { if (type === 'click') click = fn },
    querySelector: node, querySelectorAll: query => query === '.pin' ? pins : []
  }
  const context = {
    document, devicePixelRatio: 2.625, queueMicrotask,
    addEventListener(type, fn) { if (type === 'resize') onResize = fn },
    getComputedStyle: () => ({visibility: 'visible'}),
    setTimeout(fn) { timers.add(fn); return fn },
    clearTimeout(fn) { timers.delete(fn) },
    requestAnimationFrame(fn) { frames.add(fn); return fn },
    cancelAnimationFrame(fn) { frames.delete(fn) },
    connect(fn) {
      fn({spots, state, plans, legs: JSON.parse(asset('route.json')), zoomOut: true}, (type, args) => {
        if (type === 'camera') cameras.push(args)
        else messages.push({type, args})
      }, fn=>{command=fn})
    }
  }
  context.window = context
  runInNewContext(source, context, {timeout: 3000})
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(boxes.length, 1)
  return {
    boxes, cameras, messages, frames, node, pins, click, command, action(name) {
      click({target:{closest:()=>({dataset:{act:name}})}})
    }, snapshot: context.snapshot,
    resize(w, h) {
      Object.assign(node('#stage'), {clientWidth: w, clientHeight: h})
      onResize()
      for (const fn of timers) { timers.delete(fn); fn() }
    },
    pointer(type, x, y = 400, id = 1, target = node('#stage'), pointerType = 'touch') {
      for (const fn of events.get(type === 'lostpointercapture' ? type : 'pointer' + type)) {
        fn({button: 0, target, pointerId: id, pointerType, clientX: x, clientY: y})
      }
    },
    tick() { for (const fn of [...frames]) { frames.delete(fn); fn() } }
  }
}

test('rotation keeps a manually centred entrance on screen, including after recreation', async () => {
  for (const state of [{}, {flat: true}, {place: 'eat'}]) {
    const f = await floor(state)
    const {x, y} = f.cameras.at(-1)
    f.pointer('down', 400*x, 800*y)
    f.pointer('up', 200, 400)
    const centred = f.cameras.at(-1)
    f.resize(800, 400)
    const restored = await floor(centred, 800, 400)
    for (const {cameras} of [f, restored]) {
      const camera = cameras.at(-1)
      assert.equal(camera.scale, centred.scale)
      assert.ok(Math.abs(camera.x - .5) * camera.W < .25)
      assert.ok(Math.abs(camera.y - .5) * camera.H < .25)
    }
    f.resize(400, 800)
    assert.ok(Math.abs(f.snapshot().tx - centred.tx) < 1e-8)
    assert.ok(Math.abs(f.snapshot().ty - centred.ty) < 1e-8)
  }
})

test('switching between a wing and the whole floor in landscape uses the same projection as reopening', async () => {
  const f = await floor({}, 800, 400)
  for (const act of ['floor', 'wing']) {
    const target = { dataset: {act}, closest: selector => selector === '[data-act]' ? target : null }
    f.click({target, detail: 0})
    const fresh = await floor({whole: act === 'floor'}, 800, 400)
    assert.equal(f.node('#plan').innerHTML === fresh.node('#plan').innerHTML, true)
    assert.deepEqual(f.boxes.at(-1), fresh.boxes.at(-1))
  }
})

test('a clean overview refits to the new orientation instead of restoring a manual centre', async () => {
  const f = await floor()
  const saved = f.snapshot()
  f.resize(800, 400)
  const restored = await floor(saved, 800, 400)
  const fresh = await floor({}, 800, 400)
  assert.deepEqual(f.boxes.at(-1), fresh.boxes.at(-1))
  assert.deepEqual(restored.boxes.at(-1), fresh.boxes.at(-1))
})

test('pan preview shares a physical-pixel transform and commits the exact release point', async () => {
  const {pointer, tick, frames, node, boxes, cameras} = await floor()
  const start = cameras.at(-1)
  pointer('down', 200)
  pointer('move', 214)
  pointer('move', 223.68)
  assert.equal(frames.size, 1)
  tick()
  const transform = node('#canvas').style.transform
  assert.equal(node('#marks').style.transform, transform)
  assert.equal(transform, `translate3d(${62 / 2.625}px,0px,0) scale(1)`)
  assert.equal(boxes.length, 1)
  pointer('up', 226.375, 404.5)
  assert.equal(cameras.at(-1).tx, start.tx + 26.375)
  assert.equal(cameras.at(-1).ty, start.ty + 4.5)
  assert.equal(boxes.length, 1)
  assert.equal(node('#canvas').style.transform, `translate3d(${69 / 2.625}px,${12 / 2.625}px,0) scale(1)`)
  assert.equal(node('#marks').style.transform, '')
  assert.equal(frames.size, 0)
})

test('returning to the starting point neither rebuilds the SVG nor drifts after repeated gestures', async () => {
  const {pointer, tick, node, boxes, cameras, frames} = await floor()
  const start = cameras.at(-1), plan = node('#plan').innerHTML
  assert.ok(plan.includes('<radialGradient') && plan.includes('<polygon'))
  const original = node('#ties').innerHTML
  for (let i = 0; i < 3; i++) {
    pointer('down', 170.5)
    pointer('move', 240.1)
    tick()
    pointer('move', 157.6)
    pointer('up', 170.5)
    assert.equal(frames.size, 0)
    assert.equal(cameras.at(-1).tx, start.tx)
    assert.equal(cameras.at(-1).ty, start.ty)
    assert.equal(boxes.length, 1)
    assert.equal(node('#canvas').style.transform, '')
    assert.equal(node('#marks').style.transform, '')
    assert.equal(node('#ties').innerHTML, original)
    assert.equal(node('#plan').innerHTML, plan)
  }
})

test('cancel ignores synthetic release coordinates and a large pan keeps its layer', async () => {
  assert.match(asset('floor.html'), /id="plan"[^>]+overflow="hidden"/)
  assert.match(asset('floor0.css'), /#stage\{[^}]+overflow:hidden/)
  const {pointer, tick, boxes, cameras} = await floor()
  const start = cameras.at(-1)
  pointer('down', 140)
  pointer('move', 310)
  tick()
  assert.equal(boxes.length, 1)
  pointer('move', 340)
  pointer('cancel', 0, 0)
  assert.equal(cameras.at(-1).tx, start.tx + 200)
  assert.equal(cameras.at(-1).ty, start.ty)
  assert.equal(boxes.length, 1)
})

test('the bounded SVG covers the viewport after crossing each edge, including release before repaint', async () => {
  for (const preview of [true, false]) {
    for (const [x, y] of [[390, 0], [-390, 0], [0, 390], [0, -390]]) {
      const {pointer, tick, node, boxes, cameras} = await floor({W:400, H:800, scale:2.5, tx:0, ty:0, manual:true})
      const start = cameras.at(-1)
      const plan = node('#plan').style
      assert.equal(plan.overflow, 'hidden')
      for (const side of ['width', 'height']) assert.ok(parseFloat(plan[side]) * 2.625 < 3650)
      const px = x > 0 ? 5 : 395
      pointer('down', px, 400)
      if (preview) {
        pointer('move', px + x, 400 + y)
        tick()
      }
      pointer('up', px + x, 400 + y)
      assert.equal(boxes.length, 2)
      assert.equal(node('#canvas').style.transform, '')
      const end = cameras.at(-1)
      assert.equal(end.tx, start.tx + x)
      assert.equal(end.ty, start.ty + y)
      const [left, top, width, height] = boxes.at(-1)
      assert.ok(left * end.scale + end.tx < 0 && (left + width) * end.scale + end.tx > 400)
      assert.ok(top * end.scale + end.ty < 0 && (top + height) * end.scale + end.ty > 800)
    }
  }
})

test('pinch preserves the focal point without treating either release as a pan', async () => {
  const {pointer, tick, cameras, node} = await floor()
  const start = cameras.at(-1)
  pointer('down', 150)
  pointer('move', 160)
  pointer('down', 240, 400, 2)
  pointer('move', 260, 400, 2)
  tick()
  assert.equal(node('#canvas').style.transform, node('#marks').style.transform)
  assert.match(node('#canvas').style.transform, /scale\(1\.25\)/)
  pointer('up', 265, 400, 2)
  pointer('up', 157)
  const end = cameras.at(-1)
  assert.equal(end.scale, start.scale * 1.25)
  assert.ok(Math.abs((210 - end.tx) / end.scale - (190 - start.tx) / start.scale) < 1e-8)
  assert.ok(Math.abs((400 - end.ty) / end.scale - (400 - start.ty) / start.scale) < 1e-8)
})


test('a pan followed by direction reversals keeps the original viewport and exact gesture origin', async () => {
  const {pointer, tick, node, boxes, cameras} = await floor()
  pointer('down', 200)
  pointer('move', 290)
  pointer('up', 290)
  const start = cameras.at(-1)
  assert.equal(boxes.length, 1)
  pointer('down', 200)
  for (const x of [218, 240, 294, 229, 157, 106, 298, 114]) {
    pointer('move', x)
    tick()
    const shift = parseFloat(node('#canvas').style.transform.split('(')[1]) || 0
    const actual = shift + parseFloat(node('#plan').style.left) - boxes.at(-1)[0] * start.scale
    assert.ok(Math.abs(actual - start.tx - (x - 200)) * 2.625 <= .500001)
  }
  pointer('up', 200)
  assert.equal(cameras.at(-1).tx, start.tx)
  assert.equal(boxes.length, 1)
  assert.equal(node('#canvas').style.transform, `translate3d(${Math.round(90*2.625)/2.625}px,0px,0) scale(1)`)
})

test('labels after a pan match a fresh render for the same camera on all floors', async () => {
  for (const state of [{}, {place: 'eat'}, ...[1,2,3].map(level => ({level, route: true}))]) {
    const f = await floor(state)
    f.pointer('down', 200)
    f.pointer('move', 262, 418)
    f.tick()
    f.pointer('up', 267, 422)
    const fresh = await floor(f.cameras.at(-1))
    const positions = ({pins}) => pins.map(({style}) => style.visibility === 'visible' ? [style.left,style.top] : null)
    assert.deepEqual(positions(f), positions(fresh))
    for (const id of ['#marks','#ties','#plan']) {
      assert.equal(f.node(id).innerHTML, fresh.node(id).innerHTML)
    }
  }
})

test('pinching a translated plan settles on an exact new viewport and clears both transforms', async () => {
  const {pointer, tick, cameras, node, boxes} = await floor()
  pointer('down', 150)
  pointer('move', 224)
  pointer('up', 224)
  const start = cameras.at(-1)
  pointer('down', 150)
  pointer('down', 250, 400, 2)
  pointer('move', 270, 400, 2)
  tick()
  pointer('up', 270, 400, 2)
  pointer('up', 150)
  const end = cameras.at(-1)
  assert.ok(Math.abs((210 - end.tx) / end.scale - (200 - start.tx) / start.scale) < 1e-8)
  assert.equal(boxes.length, 2)
  assert.ok(Math.abs(boxes.at(-1)[0] * end.scale + end.tx - parseFloat(node('#plan').style.left)) < 1e-8)
  assert.equal(node('#canvas').style.transform, '')
  assert.equal(node('#marks').style.transform, '')
})

test('successive fractional pans do not round the labels and floor in opposite directions', async () => {
  const {pointer, tick, node} = await floor()
  const start = 140
  const distance = 35.48 / 2.625
  pointer('down', start)
  pointer('move', start + distance)
  pointer('up', start + distance)
  const x = id => parseFloat(node(id).style.transform.split('(')[1])
  const initial = x('#canvas')
  pointer('down', start)
  pointer('move', start + distance)
  tick()
  assert.equal(x('#canvas') - initial, x('#marks'))
})

test('a flick that crosses the threshold on release includes the whole motion, tap jitter is ignored', async () => {
  const {pointer, cameras, frames} = await floor()
  const start = cameras.at(-1)
  pointer('down', 200)
  pointer('move', 203)
  assert.equal(frames.size, 0)
  pointer('up', 280)
  assert.equal(cameras.at(-1).tx, start.tx + 80)
})

test('a pin keeps native taps but transfers a drag to the stage without losing the pointer', async () => {
  const {pointer, node, cameras, tick} = await floor()
  const start = cameras.at(-1)
  const label = {closest: selector => selector === 'button' ? label : null}
  let capture
  const stage = node('#stage')
  stage.setPointerCapture = id => { capture = id }
  stage.hasPointerCapture = id => capture === id
  const touch = (type, x) => pointer(type, x, 400, 7, label)
  touch('down', 100)
  touch('move', 103)
  touch('up', 102)
  assert.equal(capture, undefined)
  assert.equal(cameras.at(-1).tx, start.tx)
  touch('down', 100)
  touch('move', 128)
  assert.equal(capture, 7)
  touch('lostpointercapture', 128)
  pointer('move', 201, 400, 7)
  tick()
  pointer('up', 210, 400, 7)
  assert.equal(cameras.at(-1).tx, start.tx + 110)
})

test('returning from a long pan refreshes route labels before release without repainting the SVG', async () => {
  for (const level of [2, 3]) {
    const {pointer, tick, node, boxes} = await floor({level, route: true})
    const original = node('#marks').innerHTML
    assert.ok(original.length)
    pointer('down', 320)
    pointer('move', 40)
    tick()
    assert.notEqual(node('#marks').innerHTML, original)
    pointer('up', 40)
    pointer('down', 40)
    pointer('move', 320)
    tick()
    assert.equal(node('#marks').innerHTML, original)
    assert.equal(boxes.length, 1)
    pointer('up', 320)
  }
})

function roomPin(click) {
  return {
    dataset: {act: 'spot:eat'},
    click() { click({target: this, detail: 0}) },
    closest(selector) { return ['button', '#marks button', '[data-act]'].includes(selector) ? this : null }
  }
}

test('a generated click with a different id after dragging a pin is ignored, keyboard activation works', async () => {
  const {pointer, click, snapshot} = await floor()
  const pin = roomPin(click)
  pointer('down', 100, 400, 3, pin)
  pointer('up', 153, 400, 3, pin)
  click({target: pin, pointerId: 4, detail: 1})
  assert.equal(snapshot().place, 'none')
  click({target: pin, pointerId: -1, detail: 0})
  assert.equal(snapshot().place, 'eat')
})

test('an immediate tap after dragging a marker works once with or without a WebView click', async () => {
  for (const type of ['touch', '', 'pen', 'mouse']) {
    const {pointer, click, snapshot, cameras} = await floor()
    const pin = roomPin(click)
    pointer('down', 230, 400, 2, pin, type)
    pointer('move', 166, 400, 2, pin, type)
    pointer('up', 166, 400, 2)
    pointer('down', 166, 400, 3, pin, type)
    pointer('up', 166, 400, 3, pin, type)
    assert.equal(snapshot().place, type === 'mouse' ? 'none' : 'eat')
    const count = cameras.length
    click({target: pin, pointerId: 4, detail: 1})
    assert.equal(snapshot().place, 'eat')
    if (type !== 'mouse') assert.equal(cameras.length, count)
  }
})

test('a two-finger pan with slight zoom reveals the stairs and finishes at the exact scale', async () => {
  for (const level of [2, 3]) {
    const {pointer, tick, node, boxes, cameras} = await floor({level, route: true})
    const signs = () => (node('#marks').innerHTML.match(/class="sign /g) ?? []).length
    const initial = signs()
    assert.equal(initial, 2)
    pointer('down', 320)
    pointer('move', 40)
    pointer('up', 40)
    assert.ok(signs() < initial)
    const scale = cameras.at(-1).scale
    pointer('down', 40)
    pointer('down', 100, 400, 2)
    for (let i = 1; i <= 28; i++) {
      pointer('move', 40 + i * 10)
      pointer('move', 101 + i * 10, 400, 2)
      tick()
    }
    assert.equal(signs(), initial)
    assert.equal(boxes.length, 1)
    pointer('up', 381, 400, 2)
    pointer('up', 320)
    assert.equal(boxes.length, 2)
    assert.ok(Math.abs(cameras.at(-1).scale - scale * 61 / 60) < 1e-8)
    assert.equal(node('#canvas').style.transform, '')
  }
})

test('reversing a pinch after moving the labels keeps their scale bounded independently', async () => {
  const {pointer, tick, node, boxes} = await floor({level: 2, route: true})
  pointer('down', 205, 205)
  pointer('down', 305, 205, 2)
  function move(x, y, distance) {
    pointer('move', x - distance / 2, y)
    pointer('move', x + distance / 2, y, 2)
    tick()
    const transform = node('#marks').style.transform
    const ratio = Number(transform.match(/scale\(([^)]+)\)/)?.[1] ?? 1)
    assert.ok(ratio <= 1.35 && ratio >= 1 / 1.35)
  }
  for (let i = 1; i <= 30; i++) move(255 - 6 * i, 205 - 54 * i / 30, 100 - 25 * i / 30)
  for (let i = 1; i <= 30; i++) move(75, 151, 75 + 59 * i / 30)
  assert.equal(boxes.length, 1)
  pointer('up', 142, 151, 2)
  pointer('up', 8, 151)
})

test('every floor is selectable in free exploration and the lobby resets to ground level', async () => {
  const map=await floor()
  const images=new Set()
  for (const n of [2,3,4,5,1]) {
    map.action('browse:'+n)
    const state=map.snapshot()
    assert.equal(state.level,n)
    assert.match(map.node('#nav').innerHTML, new RegExp('browse:'+n))
    const drawing=map.node('#plan').innerHTML
    assert.doesNotMatch(drawing,/NaN|undefined|Infinity/)
    images.add(drawing)
    assert.equal((await floor(state)).snapshot().level,n)
  }
  assert.equal(images.size,5)
  map.action('locate:1-534')
  map.command({type:'resetEntrance'})
  assert.equal(map.snapshot().level,1)
  assert.equal(map.snapshot().place,'none')
})

test('numbered rooms survive rotation, reopen in the correct wing and clear on back', async () => {
  for(const code of ['231','312','416Б','534']){
    const map=await floor({place:'1-'+code})
    const n=Number(code[0])
    assert.equal(map.snapshot().level,n)
    assert.ok(map.node('#marks').innerHTML.includes('1‑'+code))
    map.action('flat')
    map.resize(800,400)
    assert.equal(map.snapshot().place,'1-'+code)
    map.command({type:'back'})
    assert.equal(map.snapshot().place,'none')
    assert.equal(map.snapshot().level,n)
    map.command({type:'back'})
    assert.equal(map.snapshot().level,1)
  }
})

test('upper plans register the central landings and the door to 312 against the actual walls', () => {
  const {atlas,stairs}=runInNewContext([asset('upper.js'),asset('stairs.js'),
    'const atlas=new CampusAtlas(plans); ({atlas,stairs:campusStairs(atlas)})'].join('\n'),{plans})
  const central=stairs.find(stair=>stair.id==='central').levels
  const room=atlas.rooms.get('1-312')
  const [x,y]=atlas.floors[3].door
  assert.ok(x>room.x && x<room.x+room.w && Math.abs(y-(room.y+room.h))<1e-7)
  assert.ok(atlas.floors[3].horizontal.some(([dy,a,b,gaps])=>dy===y&&a<x&&x<b&&gaps.includes(x)))
  for(const [level,floor] of Object.entries(atlas.floors)){
    assert.ok(floor.stairs.includes(floor.central) && floor.stairs.length>=3)
    const [left,top,w,h]=floor.central
    const {down,up}=central[level]
    assert.deepEqual(down,central[level-1].up)
    for(const [u,v] of up?[down,up]:[down]){
      assert.ok(u>left && u<left+w && v>top && v<top+h)
    }
    assert.ok(floor.rooms.every(r=>r.w>0 && r.h>0))
    assert.equal(floor.contour.every(([x,y],i,a)=>x===a[(i+1)%a.length][0]||y===a[(i+1)%a.length][1]),true)
  }
})


test('indoor search keeps each number separate, handles the same aliases as the directory', async () => {
  const map=await floor()
  for(const [query,expected] of [['812','nope'],['1-281','nope'],['610','nope'],['416B','locate:1-416Б'],['медицинский пункт','spot:med'],['1-100А','spot:100']]){
    map.node('#query').value=query
    map.node('#query').input()
    assert.ok(map.node('#hits').innerHTML.includes(expected),query)
  }
})

test('dismissing the keyboard refits a selected room, landing mode is remembered', async () => {
  const map=await floor({place:'1-416Б'},390,390)
  map.resize(390,740)
  const fresh=await floor({place:'1-416Б'},390,740)
  for(const key of ['tx','ty','scale'])assert.equal(map.snapshot()[key],fresh.snapshot()[key])
  map.action('stairs')
  assert.ok(map.snapshot().atLanding)
  assert.equal(map.snapshot().place,'none')
  const restored=await floor(map.snapshot())
  assert.match(restored.node('#extent').innerHTML,/data-act="stairs" class="active"/)
  restored.command({type:'back'})
  assert.equal(restored.snapshot().atLanding,false)
  assert.equal(restored.snapshot().level,4)
  for(const level of [2,3,4,5]){
    const view=await floor({level})
    assert.ok(view.node('#nav').innerHTML.includes(`${level}-й этаж`))
    assert.doesNotMatch(view.node('#nav').innerHTML,/условн|[·—]/i)
    if(level<=3){
      const guide=await floor({level,route:true})
      assert.doesNotMatch(guide.node('#nav').innerHTML,/условн|[·—]/i)
    }
  }
})

test('a tap uses floor coordinates after zoom, rejects outside space and survives recreation', async () => {
  const map=await floor({route:true,targetId:'1-534'})
  map.action('origin')
  map.action('flat')
  map.action('plus')
  const tap=(x,y)=>{
    map.pointer('down',x,y)
    map.pointer('up',x,y)
  }
  tap(2,2)
  assert.equal(map.snapshot().picking,true)
  assert.match(map.node('#routeNotice').textContent,/прохода/)
  const {tx,ty,scale}=map.snapshot()
  // A portrait flat plan projects [x,y] to [y,-x].
  tap(tx+623*scale,ty-410*scale)
  const state=map.snapshot()
  assert.equal(state.picking,false)
  assert.equal(state.targetId,'1-534')
  assert.deepEqual({...state.origin},{id:'point',level:1,x:410,y:623})
  const restored=await floor(state)
  assert.deepEqual({...restored.snapshot().origin},{...state.origin})
  restored.action('origin')
  restored.action('entry')
  assert.equal(restored.snapshot().origin.id,'entry')
  assert.equal(restored.snapshot().targetId,'1-534')
})

test('search can start a descending, same-floor or local route, independent of the destination', async () => {
  const map=await floor()
  map.action('origin')
  map.action('search')
  map.node('#query').value='534'
  map.node('#query').input()
  assert.match(map.node('#hits').innerHTML,/locate:1-534/)
  map.action('locate:1-534')
  map.action('locate:1-217')
  map.action('plan')
  assert.equal(map.snapshot().level,5)
  assert.match(map.node('#nav').innerHTML,/Спуск на 4-й этаж/)
  map.action('up')
  map.action('start')
  assert.equal(map.snapshot().level,4)
  assert.match(map.node('#nav').innerHTML,/пролёту/)
  assert.doesNotMatch(map.node('#nav').innerHTML,/Выйдите/)
  map.action('next')
  assert.equal(map.snapshot().level,3)
  map.action('prev')
  assert.equal(map.snapshot().level,4)
  map.command({type:'back'})
  assert.equal(map.snapshot().step,-1)
  map.command({type:'back'})
  assert.equal(map.snapshot().targetId,undefined)
  assert.equal(map.snapshot().level,4)
  map.action('locate:1-534')
  map.action('plan')
  assert.equal(map.snapshot().targetId,undefined)
  assert.match(map.node('#routeNotice').textContent,/уже в этом месте/)
  map.action('locate:1-501')
  map.action('plan')
  assert.equal(map.snapshot().targetId,'1-501')
  assert.equal(map.node('#levels').innerHTML,'')
  map.command({type:'resetEntrance'})
  assert.equal(map.snapshot().level,1)
  assert.equal(map.snapshot().origin.id,'entry')
  map.action('spot:eat')
  map.command({type:'back'})
  assert.equal(map.snapshot().place,'none')
  assert.equal(map.messages.some(m=>m.type==='back'),false)
})

test('changing a linked route keeps the destination and reports arrival only at its final step', async () => {
  const map=await floor({route:true,targetId:'1-414'})
  map.action('origin')
  map.action('locate:1-534')
  map.action('start')
  for(let n=0;n<60 && !map.messages.some(m=>m.type==='arrived');n++) map.action('next')
  const arrival=map.messages.find(m=>m.type==='arrived')?.args
  assert.equal(arrival?.targetId,'1-414')
  assert.equal(arrival.level,4)
  assert.equal(arrival.origin.id,'1-534')
  assert.equal(arrival.step,arrival.lastStep)
  assert.ok(arrival.lastStep>=0)
})

test('cancel after stairs restores the prior view, including after backgrounding and rotation', async () => {
  for(const route of [false,true]){
    const map=await floor({route,targetId:route?'1-312':undefined})
    if(route)map.action('start')
    else {map.action('browse:4');map.action('stairs')}
    map.action('plus')
    const before=map.snapshot()
    map.action('origin')
    map.action('browse:5')
    map.action('stairs')
    const restored=await floor(map.snapshot())
    restored.resize(720,400)
    restored.resize(400,800)
    restored.command({type:'back'})
    const after=restored.snapshot()
    for(const key of ['level','atLanding','manual','whole','step','scale','tx','ty','picking']){
      assert.equal(after[key],before[key],key)
    }
    restored.command({type:'back'})
    if(route)assert.equal(restored.messages.at(-1).type,'back')
    else assert.equal(restored.snapshot().atLanding,false)
  }
})

test('a changed class interrupts start selection and hides outdated route controls', async () => {
  const map=await floor({route:true,targetId:'1-312'})
  map.action('origin')
  map.action('browse:5')
  for(const changed of ['1‑512','missing']){
    const restored=await floor({...map.snapshot(),changed})
    assert.equal(restored.snapshot().picking,false)
    assert.match(restored.node('#nav').innerHTML,/newPlace/)
    assert.doesNotMatch(restored.node('#nav').innerHTML,/data-act="origin"|О карте/)
  }
})

test('after a zoom the next step fits its own segment, including a long corridor',async()=>{
  const map=await floor({place:'eat'})
  map.action('start')
  map.action('plus')
  map.action('next')
  const current=map.snapshot()
  map.action('focus')
  assert.equal(current.scale,map.snapshot().scale)
  assert.equal(current.ty,map.snapshot().ty)
})


test('all lobby pins, including WC, are placed or explicitly hidden under zoom', async()=>{
  const map=await floor()
  for(const pin of map.pins)assert.ok(pin.style.visibility==='hidden'||pin.style.left)
  map.action('origin')
  assert.match(map.node('#marks').innerHTML,/data-act="entry"/)
  map.action('entry')
  assert.equal(map.snapshot().origin.id,'entry')
})

test('changing just the destination on one floor can select any of the four stairs',async()=>{
  const map=await floor()
  map.action('origin')
  map.action('locate:1-231')
  map.action('stairs')
  assert.equal(map.snapshot().landingId,'west')
  // With no destination the left flight is closest to 231. The shortest
  // complete trip may instead cross the building on the starting floor.
  for(const [to,id] of [[333,'west'],[312,'central'],[301,'east'],[308,'dining']]){
    map.action('search')
    map.action('locate:1-'+to)
    map.action('plan')
    const state=map.snapshot()
    assert.equal(state.origin.id,'1-231')
    assert.equal(state.level,2)
    assert.equal(state.targetId,'1-'+to)
    assert.equal(state.stairId,id)
    assert.equal(state.landingId,undefined)
    assert.equal(state.step,-1)
    map.action('up')
    assert.equal(map.snapshot().level,3)
    assert.equal(map.snapshot().stairId,id)
  }
})

test('both directions keep the shortest stair, labels and steps through restoration', async () => {
  for (const [from,to,id,name] of [
    [211,527,'east','Правая лестница'], [527,211,'east','Правая лестница'],
    [527,231,'west','Левая лестница'], [251,308,'dining','Лестница у столовой'],
    [251,312,'east','Правая лестница'], [251,414,'east','Правая лестница'],
    [412,527,'central','Центральная лестница'],
  ]) {
    const targetId='1-'+to
    const map=await floor({route:true,targetId})
    map.action('origin')
    map.action('locate:1-'+from)
    assert.equal(map.snapshot().stairId,id)
    assert.ok(map.node('#nav').innerHTML.includes(name))
    assert.ok(map.node('#marks').innerHTML.includes(name))
    map.action('start')
    const restored=await floor(map.snapshot())
    assert.equal(restored.snapshot().stairId,id)
    for(let i=0;i<80 && !restored.messages.some(m=>m.type==='arrived');i++) {
      const state=restored.snapshot()
      assert.equal(state.targetId,targetId)
      assert.equal(state.stairId,id)
      assert.doesNotMatch(restored.node('#marks').innerHTML,/NaN|undefined/)
      if(state.level!==Math.floor(to/100)){
        assert.ok(restored.node('#nav').innerHTML.includes(name))
        if(id!=='central')assert.doesNotMatch(restored.node('#nav').innerHTML,/центральн/i)
      }
      restored.action('next')
    }
    assert.equal(restored.messages.find(m=>m.type==='arrived')?.args.targetId,targetId)
  }
})

test('a schedule route recalculates the full walk after each change of origin', async()=>{
  const map=await floor({route:true,targetId:'1-312',origin:{id:'point',level:1,x:902,y:620}})
  assert.equal(map.snapshot().stairId,'east')
  map.action('up')
  map.action('start')
  map.action('origin')
  map.action('locate:1-237')
  assert.equal(map.snapshot().stairId,'west')
  assert.equal(map.snapshot().step,-1)
  map.action('origin')
  map.action('locate:1-251')
  assert.equal(map.snapshot().targetId,'1-312')
  assert.equal(map.snapshot().stairId,'east')
  assert.match(map.node('#nav').innerHTML,/Правая лестница/)
  assert.doesNotMatch(map.node('#nav').innerHTML,/Левая лестница|Лестница у столовой/)
  map.action('origin')
  map.action('locate:1-301')
  assert.equal(map.snapshot().stairId,undefined)
  assert.equal(map.node('#levels').innerHTML,'')
  map.action('origin')
  map.action('entry')
  assert.equal(map.snapshot().stairId,'central')
  assert.match(map.node('#nav').innerHTML,/От входа к лестнице/)
})

test('an old route saved with another stair refits the camera on the new landing',async()=>{
  // The previous nearest-start policy used the same west landing on level
  // four when descending from 527 to either 231 or 211.
  const map=await floor({route:true,targetId:'1-231',origin:{id:'1-527'}})
  map.action('up')
  map.action('plus')
  const old=map.snapshot()
  assert.equal(old.stairId,'west')
  assert.ok(old.manual)
  const unchanged=await floor(old)
  assert.equal(unchanged.snapshot().scale,old.scale)
  const restored=await floor({...old,place:'1-211',targetId:'1-211'})
  assert.equal(restored.snapshot().level,4)
  assert.equal(restored.snapshot().step,-1)
  assert.equal(restored.snapshot().stairId,'east')
  assert.match(restored.node('#marks').innerHTML,/Правая лестница/)

  map.action('down')
  map.action('start')
  map.action('next')
  map.action('plus')
  assert.equal(map.snapshot().step,1)
  for(const picking of [false,true]){
    if(picking)map.action('origin')
    const resumed=await floor({...map.snapshot(),place:'1-211',targetId:'1-211'})
    assert.equal(resumed.snapshot().picking,picking)
    if(picking)resumed.action('cancelPick')
    const state=resumed.snapshot()
    assert.equal(state.level,5)
    assert.equal(state.step,0)
    assert.equal(state.manual,false)
    assert.match(resumed.node('#nav').innerHTML,/Правая лестница/)
  }
})

test('saved central-only routes without a stair id refit only when the flight changes',async()=>{
  const original=await floor({route:true,targetId:'1-312',origin:{id:'1-512'}})
  // A pre-selection snapshot did not identify the central staircase.
  original.action('level:4')
  original.action('plus')
  const {stairId,...saved}=original.snapshot()
  assert.equal(stairId,'central')
  const same=await floor(saved)
  assert.equal(same.snapshot().manual,true)
  assert.equal(same.snapshot().scale,saved.scale)
  const changed=await floor({...saved,place:'1-211',targetId:'1-211'})
  assert.equal(changed.snapshot().level,4)
  assert.equal(changed.snapshot().stairId,'east')
  assert.equal(changed.snapshot().manual,false)
  assert.match(changed.node('#marks').innerHTML,/Правая лестница/)
})

test('old free previews restore the central landing associated with their camera',async()=>{
  const map=await floor({level:4,atLanding:true,origin:{id:'1-527'}})
  map.action('plus')
  const {landingId,...saved}=map.snapshot()
  assert.equal(landingId,'central')
  const restored=await floor(saved)
  assert.equal(restored.snapshot().landingId,'central')
  assert.equal(restored.snapshot().scale,saved.scale)
  restored.action('floor')
  restored.action('stairs')
  assert.equal(restored.snapshot().landingId,'west')
})

test('the free plan focuses the nearest flight and keeps the same landing on cancel', async()=>{
  const map=await floor({place:'1-231'})
  map.action('stairs')
  assert.equal(map.snapshot().landingId,'west')
  map.action('origin')
  map.action('browse:4')
  map.action('stairs')
  const restored=await floor(map.snapshot())
  restored.action('cancelPick')
  assert.equal(restored.snapshot().level,2)
  assert.equal(restored.snapshot().landingId,'west')
  restored.action('floor')
  assert.equal(restored.snapshot().landingId,undefined)
})


test('searching in another wing on the same floor clears the old landing and camera',async()=>{
  const map=await floor({place:'1-231'})
  map.action('stairs')
  assert.equal(map.snapshot().landingId,'west')
  map.action('plus')
  map.action('origin')
  map.action('search')
  map.action('locate:1-211')
  assert.equal(map.snapshot().atLanding,false)
  assert.equal(map.snapshot().manual,false)
  assert.equal(map.snapshot().origin.id,'1-211')
  const restored=await floor(map.snapshot())
  restored.action('stairs')
  assert.equal(restored.snapshot().landingId,'east')
})

test('a right-angle turn just after a short doorway remains a separate instruction',()=>{
  const Directions=runInNewContext(asset('itinerary.js')+'\nFloorDirections')
  const path=[[1003,587],[980,608],[980,624],[916,624],[916,600]]
  const {ranges,hints}=new Directions().steps(path,false,'1‑312',3,1,{approach:'к правой лестнице'})
  assert.deepEqual([...ranges[2]],[2,3])
  assert.match(hints[2],/Поверните направо/)
  assert.match(hints.at(-1),/к правой лестнице/)
})

test('labels leave the next landing, last turn and corridor visible', () => {
  const layout = runInNewContext(asset('guide-labels.js')+'\nguideLabelLayout')
  const view = {left:0,right:390,top:70,bottom:460}
  function label(kind,stem='0') {
    const classes = new Set([kind])
    return {
      style:{getPropertyValue:()=>stem,setProperty(){}},
      classList:{contains:c=>classes.has(c),add:c=>classes.add(c),toggle:(c,on)=>on?classes.add(c):classes.delete(c)},
      getBoundingClientRect:()=>({width:90,height:45}),
      remove(){this.removed=true}
    }
  }
  const from = label('fromHere'), stairs = label('stairsPin','85')
  const short = [[259,382],[259,419]]
  layout([from,stairs],[],[],view,short,short)
  assert.ok(!from.removed)
  const fromX=parseFloat(from.style.left)
  const fromY=parseFloat(from.style.top)+(from.classList.contains('above') ? -22.5 : 22.5)
  assert.ok(Math.abs(fromX-259)>=56 || fromY+22.5<=371 || fromY-22.5>=430)
  assert.equal(stairs.style.top,'319px')
  const back = label('fromHere'), next = label('stairsPin','115')
  const crossing = [[224,306],[192,321]]
  layout([back,next],[],[],view,crossing,crossing)
  assert.ok(!back.removed && !next.removed)
  const backY=parseFloat(back.style.top)+(back.classList.contains('above') ? -22.5 : 22.5)
  assert.ok(Math.abs(parseFloat(back.style.left)-192)>45 || backY-22.5>=313 || backY+22.5<=191)
  const arrival = label('arrPin'), number = label('roomTag')
  number.getBoundingClientRect = ()=>({top:304,bottom:327,left:202,right:236})
  const turn = [[182,270],[220,327],[253,386],[221,400],[193,366]]
  layout([label('fromHere'),arrival],[number],[],view,turn,turn)
  assert.ok(arrival.classList.contains('on-left'))
  assert.ok(number.removed)
  // In the narrow column between map controls neither side is free and
  // the last turns curl around the pin from above and below.
  const tight = label('arrPin')
  const corner = [[180,230],[180,270],[200,270],[200,250]]
  const controls = [{left:10,right:100,top:90,bottom:420},{left:300,right:380,top:90,bottom:420}]
  layout([tight],[],controls,view,corner,corner)
  assert.ok(tight.classList.contains('extended'))
  assert.ok(parseFloat(tight.style.top)<=219 || parseFloat(tight.style.top)>=281)
})
