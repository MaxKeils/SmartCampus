// Run from the Android project with node --test tools/tests/city.test.mjs
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import { runInNewContext } from 'node:vm'

const source = readFileSync(new URL('../../app/src/main/assets/campus/city.js', import.meta.url), 'utf8')
const views = {0:[362,515,13,110,210,36], 7:[382,365,0,552,0,89.99], 8:[352,461,9,311,159,46]}

test('static and moving views keep full textures, scene MSAA, depth and shadows', () => {
  // ANGLE can lose a triangle when transferring GPU-backed canvas textures on Android.
  const town = readFileSync(new URL('../../app/src/main/assets/campus/three-town.min.js', import.meta.url), 'utf8')
  const textures = []
  const noop = () => {}
  const ctx = {
    beginPath: noop, moveTo: noop, lineTo: noop, stroke: noop, ellipse: noop, fill: noop,
    fillText: noop, fillRect: noop, putImageData: noop,
    createImageData: (w,h) => ({data: new Uint8ClampedArray(w*h*4)}),
    createRadialGradient: () => ({addColorStop: noop})
  }
  const document = {
    createElement(tag) {
      assert.equal(tag, 'canvas')
      return {
        getContext(type, options) {
          assert.equal(type, '2d')
          assert.equal(options?.willReadFrequently, true)
          textures.push([this.width, this.height])
          return ctx
        }
      }
    }
  }
  // Replace WebGLRenderer but run the actual scene factory, render targets and pass order.
  const window = {}, passes = []
  class TestRenderer {
    shadowMap = {}
    debug = {}
    extensions = {has: () => true}
    capabilities = {maxSamples: 8, maxTextureSize: 4096}
    constructor(options) {
      this.canvas = options.canvas
      assert.equal(options.antialias, false)
      assert.equal(options.depth, false)
      assert.equal(options.alpha, false)
      assert.equal(options.preserveDrawingBuffer, true)
    }
    setSize(width, height) { Object.assign(this.canvas, {width, height}) }
    setRenderTarget(target) { this.target = target }
    render(scene) {
      assert.equal(this.shadowMap.enabled, true)
      passes.push({target: this.target, scene, updateShadows: this.shadowMap.needsUpdate})
      this.shadowMap.needsUpdate = false
    }
  }
  const bundle = town.replace(/new \w+\(\{canvas:/, 'new TestRenderer({canvas:')
  runInNewContext(bundle, {window, document, AbortController, TestRenderer, innerWidth: 400, setTimeout: noop}, {timeout: 5000})
  const viewer = window.Vyat.init({})
  viewer.draw(views[8], 744, 1340)
  viewer.draw([352,461,9,311,175,46], 328, 590, true)
  viewer.draw(views[8], 744, 1340)
  assert.equal(passes.length, 6)
  assert.notEqual(passes[0].target, passes[2].target)
  assert.equal(passes[0].target, passes[4].target)
  assert.deepEqual(passes.map(p => p.updateShadows), [true,false,false,false,false,false])
  for (let i = 0; i < passes.length; i += 2) {
    const {target, scene} = passes[i]
    assert.equal(target.samples, 4)
    assert.equal(target.depthBuffer, true)
    assert.equal(target.depthTexture.isDepthTexture, true)
    assert.equal(scene.userData.sun.shadow.mapSize.x, 2048)
    const output = passes[i+1]
    assert.equal(output.target, null)
    const quad = output.scene.children[0]
    assert.equal(output.scene.children.length, 1)
    assert.equal(quad.geometry.parameters.width, 2)
    assert.equal(quad.geometry.parameters.height, 2)
    assert.equal(quad.material.depthTest, false)
    assert.equal(quad.material.depthWrite, false)
  }
  for (const size of [128,256,512]) {
    assert.ok(textures.some(([w,h]) => w === size && h === size), `Missing ${size}px texture`)
  }
  assert.ok(textures.some(([w,h]) => w > h && h === 128), 'Missing signs')
})

// Exercise the shipped bridge and frame scheduling, without an Android device or GPU.
function city(preset = 0, doorVisible = true) {
  const draws = [], messages = [], frames = new Set(), timers = new Set()
  const canvas = {clientWidth:400, clientHeight:720, setPointerCapture(){}, addEventListener(){}}
  const labels = {childElementCount:0, replaceChildren(){this.childElementCount=0}, append(){this.childElementCount++}}
  let resize, receive, visibility
  const document = {
    querySelector: query => query === 'canvas' ? canvas : labels,
    createElement: () => ({style:{}}),
    addEventListener: (_,fn) => { visibility=fn }
  }
  const viewer = {
    draw: (camera,w,h,quick) => draws.push({camera,w,h,quick}),
    project(x,z,y) {
      if (y === .1) return [50,50]
      assert.deepEqual([x,z,y],[362,513.2,2.5])
      const current = draws.at(-1).camera
      return [doorVisible ? current[4]/4 : -1, current[3]]
    }
  }
  runInNewContext(source, {
    window:{addEventListener(){}},
    document, Vyat:{views,init:()=>viewer},
    connect: start => start({preset,streets:true}, (type,value) => messages.push(structuredClone({type,value})), fn=>{receive=fn}),
    ResizeObserver: class { constructor(callback){resize=callback} observe(){} },
    requestAnimationFrame: f => { frames.add(f); return f },
    cancelAnimationFrame: f => frames.delete(f),
    setTimeout: f => { timers.add(f); return f },
    clearTimeout: f => timers.delete(f)
  })
  function tick(queue) {
    for (const f of [...queue]) { queue.delete(f); f() }
  }
  return {
    canvas, draws, messages, labels, resize,
    hide(){ document.hidden=true; visibility() },
    frame: () => tick(frames), idle: () => { tick(timers); tick(frames) },
    command: (type,value) => receive({type,value}),
    touch: (event,x,pointerId=1) => canvas['on'+event]({pointerId,x,y:0})
  }
}

test('initial resize, street toggles and reselecting a preset reuse the rendered scene', () => {
  const c = city(7)
  c.resize()
  c.frame()
  assert.equal(c.draws.length,1)
  assert.equal(c.draws[0].h,1340)
  assert.deepEqual(c.messages.map(m=>m.type),['camera','ready'])
  assert.equal(c.labels.childElementCount,5)
  c.command('street',false)
  assert.equal(c.labels.childElementCount,0)
  c.command('preset',7)
  c.command('street',true)
  c.frame()
  assert.equal(c.labels.childElementCount,5)
  assert.equal(c.draws.length,1)
  c.canvas.clientWidth=800
  c.resize()
  c.frame()
  assert.equal(c.draws.length,2)
  assert.equal(c.draws[1].w,1340)
  assert.equal(c.draws[1].camera[3],552*Math.max(1.18,800/720*1.19))
})

test('drag coalesces moves and release promotes the final pending frame', () => {
  const c = city()
  c.touch('pointerdown',0)
  for (let i=1;i<=20;i++) c.touch('pointermove',i)
  c.frame()
  assert.equal(c.draws.length,2)
  assert.equal(c.draws[1].h,590)
  c.touch('pointermove',40)
  c.touch('lostpointercapture',40)
  c.frame()
  c.idle()
  assert.equal(c.draws.length,3)
  assert.equal(c.draws[2].h,1340)
  assert.equal(c.messages.at(-1).value.a[4],196)
  assert.equal(c.messages.at(-1).value.x,.49)
})

test('holding a still finger restores detail without a second repaint on release', () => {
  const c = city()
  c.touch('pointerdown',0)
  c.touch('pointermove',50)
  c.frame()
  c.idle()
  assert.deepEqual(c.draws.map(d=>d.h),[1340,590,1340])
  assert.deepEqual(c.draws.map(d=>d.quick),[false,true,false])
  c.touch('lostpointercapture',50)
  c.idle()
  assert.equal(c.draws.length,3)
})

test('changing presets while turning or zooming restores the full frame and current street preference', () => {
  const c = city(7)
  c.command('street',false)
  c.command('turn',25)
  c.frame()
  c.command('preset',0)
  c.frame()
  c.command('zoom',1.28)
  c.frame()
  c.command('preset',7)
  c.frame()
  assert.deepEqual(c.draws.map(d=>d.quick),[false,true,false,true,false])
  assert.equal(c.labels.childElementCount,0)
  const last = c.messages.at(-1).value
  assert.equal(last.preset,7)
  assert.equal(last.moved,false)
  assert.deepEqual(last.a,views[7])
  c.command('street',true)
  c.idle()
  assert.equal(c.labels.childElementCount,5)
  assert.equal(c.draws.length,5)
})

test('a new drag after hiding the page cannot pinch with a stale pointer', () => {
  const c = city()
  c.touch('pointerdown',0)
  c.touch('pointermove',30)
  c.hide()
  c.touch('pointerdown',150,2)
  c.touch('pointermove',300,2)
  c.touch('lostpointercapture',300,2)
  c.frame()
  assert.equal(c.messages.at(-1).type,'camera')
  assert.equal(c.messages.at(-1).value.a[3],110)
})

test('enter commits the latest pinch and turn together, then ignores stale pointer releases', () => {
  const c = city()
  c.touch('pointerdown',0)
  c.touch('pointermove',20)
  c.touch('pointerdown',120,2)
  c.touch('pointermove',220,2)
  c.touch('lostpointercapture',220,2)
  c.touch('lostpointercapture',20)
  c.frame()
  c.idle()
  assert.equal(c.draws.length,2)
  assert.equal(c.draws.at(-1).h,1340)
  assert.deepEqual(c.messages.map(m=>m.type),['camera','ready','inside'])
  const door = c.messages.at(-1).value
  assert.deepEqual(door.a,[362,515,13,74,203,36])
  assert.equal(door.x,203/400)
  assert.equal(door.y,.74)
})

test('native zoom can enter using a settled frame without another draw', () => {
  const c = city()
  c.command('zoom',1.28)
  c.command('zoom',1.28)
  c.frame()
  c.idle()
  assert.equal(c.draws.at(-1).h,1340)
  const before = c.draws.length
  c.command('zoom',1.28)
  c.idle()
  assert.equal(c.messages.at(-1).type,'inside')
  assert.equal(c.draws.length,before)
})

test('off-screen entrance continues zooming, preset and backgrounding cancel pending work', () => {
  const c = city(8,false)
  c.command('zoom',6)
  c.frame()
  c.idle()
  assert.ok(!c.messages.some(m=>m.type==='inside'))
  assert.equal(c.messages.at(-1).value.a[3],311/6)
  c.command('turn',25)
  c.command('preset',7)
  c.hide()
  c.idle()
  assert.equal(c.draws.at(-1).h,1340)
  assert.equal(c.messages.at(-1).value.preset,7)
  assert.equal(c.labels.childElementCount,5)
})
