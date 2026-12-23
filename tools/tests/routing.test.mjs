// Run with node --test tools/tests/routing.test.mjs
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import { runInNewContext } from 'node:vm'

const read = name => readFileSync(new URL('../../'+name, import.meta.url), 'utf8')
const asset = name => read('app/src/main/assets/campus/'+name)
const plans = Object.fromEntries([2,3,4,5].map(level =>
  [level, read(`data/src/main/assets/campus/level${level}.json`)]))
const spots = JSON.parse(asset('ground.json'))
const source = asset('floor.js')

// Exercise the actual drawing functions. Only painting and furniture are stubbed.
const {atlas, stairs, groundContour, getGroundWalls, coldGround, walls, rails, sideSteps, IndoorRouter} = runInNewContext(`
  ${asset('upper.js')}
  ${asset('stairs.js')}
  ${asset('routing.js')}
  ${source.slice(source.indexOf('const groundContour='), source.indexOf('function zone('))}
  ${source.slice(source.indexOf('function east()'), source.indexOf('function ground()'))}
  ${source.match(/function landing\(\)\{[^]*?\n\}/)[0]}
  ${source.match(/function getGroundWalls\(\)\{[^]*?\n\}/)[0]}
  let projection, groundWalls
  const noop = () => {}
  const zone = noop, table = noop, seats = noop, plant = noop, add = noop, block = noop
  const atlas = new CampusAtlas(plans)
  const rails = {1:[]}, sideSteps = {1:[]}
  const steps = (x,y,w,h) => {
    if (x < 456 || x > 518) sideSteps[1].push([x,y,w,h])
  }
  function recordBars(level) {
    return ([[x,y],[u,v]],color,width) => {
      if (color === '#936933') rails[level].push([
        Math.min(x,u)-width/2, Math.min(y,v)-width/2, Math.abs(u-x)+width, Math.abs(v-y)+width,
      ])
      return ''
    }
  }
  const stroke = recordBars(1)
  const coldGround = getGroundWalls()
  sideSteps[1] = []
  east()
  west()
  groundWalls = walls
  landing()
  const drawn = {1:walls}
  for (const [level,data] of Object.entries(atlas.floors)) {
    walls = []
    rails[level] = []
    sideSteps[level] = []
    const [left,,width] = data.central
    const recordSteps = (x,y,w,h,n,side) => {
      if (x < left || x > left+width) sideSteps[level].push([x,y,w,h,side])
    }
    drawUpperFloor(data, null, {zone, tiles:noop, hor, vert, wall, steps:recordSteps, plant, table,
      seats, add, block, stroke:recordBars(level), label:noop})
    drawn[level] = walls
  }
  ;({atlas, stairs:campusStairs(atlas), groundContour, getGroundWalls, coldGround, walls:drawn, rails, sideSteps, IndoorRouter})
`, {spots, plans})

const point = (level,[x,y]) => ({level,x,y})
const roomPoint = room => point(room.level,room.center)
const room = id => roomPoint(atlas.rooms.get('1-'+id))
const entry = point(1,[377,714])
const ground = spots.map(spot => point(1,spot.path.at(-1)))
const router = new IndoorRouter(atlas,groundContour,getGroundWalls)
const byId = Object.fromEntries(stairs.map(stair => [stair.id, stair.levels]))
const obstacles = {1:[...walls[1],...rails[1],...sideSteps[1]]}
for (let i = 0; i < groundContour.length; i++) {
  const [x,y] = groundContour[i], [u,v] = groundContour[(i+1)%groundContour.length]
  obstacles[1].push([Math.min(x,u),Math.min(y,v),Math.abs(u-x),Math.abs(v-y)])
}
for (const [level,data] of Object.entries(atlas.floors)) {
  obstacles[level] = [...walls[level], ...rails[level], ...sideSteps[level], ...data.voids, ...data.shafts,
    ...data.columns.map(([x,y]) => [x-2.5,y-2.5,5,5])]
}

// Independently clip each segment to the obstacle, including its boundaries.
function intersects(a, b, rect) {
  let enter = 0, exit = 1
  for (let axis = 0; axis < 2; axis++) {
    const delta = b[axis]-a[axis], min = rect[axis], max = min+rect[axis+2]
    if (!delta) {
      if (a[axis] < min || a[axis] > max) return false
    } else {
      const t0 = (min-a[axis])/delta, t1 = (max-a[axis])/delta
      enter = Math.max(enter,Math.min(t0,t1))
      exit = Math.min(exit,Math.max(t0,t1))
      if (enter > exit) return false
    }
  }
  return true
}

function verifyLine(level, line) {
  assert.ok(line.length >= 2 && line.length <= 30)
  assert.ok(line.every(p => p.length === 2 && p.every(Number.isFinite)))
  for (let i = 1; i < line.length; i++) {
    const a = line[i-1], b = line[i]
    const hit = obstacles[level].find(box => intersects(a,b,box))
    assert.ok(!hit, `Level ${level}, segment [${a}]-[${b}] intersects [${hit}]`)
  }
}

function length(line) {
  let result = 0
  for (let i = 1; i < line.length; i++) {
    result += Math.hypot(line[i][0]-line[i-1][0], line[i][1]-line[i-1][1])
  }
  return result
}

// Each endpoint has only a few reachable stair ports. Measure those walks
// once with ordinary single-floor routes, independently of stair selection.
const walks = new WeakMap()
function walk(from, port) {
  const [x,y] = port
  if (from.x === x && from.y === y) return 0
  if (!walks.has(from)) walks.set(from,new Map())
  const distances = walks.get(from)
  if (distances.has(port)) return distances.get(port)
  const line = router.path(from, {level:from.level,x,y})?.[from.level]
  assert.ok(line, `Unreachable landing [${x},${y}] on level ${from.level}`)
  const distance = length(line)
  distances.set(port,distance)
  return distance
}

// Read the landing distances from the plan, without invoking continueVia
// or comparing coordinates on different floors. The central stair turns
// around a rail eight units from the top edge. Side landings are straight.
function distancesVia(from, to, {id,levels}) {
  const step = Math.sign(to.level-from.level)
  const first = walk(from,levels[from.level][step>0?'up':'down'])
  const last = walk(to,levels[to.level][step>0?'down':'up'])
  let transfer = 0
  for (let n=from.level+step; n!==to.level; n+=step) {
    const {up,down,stair} = levels[n]
    if (id === 'central') {
      const turn = stair[1]+8
      transfer += Math.abs(up[0]-down[0]) + (up[1]-turn) + (down[1]-turn)
    } else transfer += length([up,down])
  }
  return {id,first,last,transfer,total:first+transfer+last}
}

const epsilon = 1e-7
function shortest(from, to) {
  const choices = stairs
    .filter(({levels}) => levels[from.level] && levels[to.level])
    .map(stair => distancesVia(from,to,stair))
  const minimum = Math.min(...choices.map(c => c.total))
  const tied = choices.filter(c => c.total <= minimum+epsilon)
  const first = Math.min(...tied.map(c => c.first))
  return tied.find(c => c.first <= first+epsilon)
}

function verify(from, to, expected) {
  const journey = router.journey(from,to)
  const description = `${JSON.stringify(from)} to ${JSON.stringify(to)}`
  assert.ok(journey, `No route from ${description}`)
  const {path:route, stairs:chosen} = journey
  assert.equal(Object.keys(route).length, Math.abs(from.level-to.level)+1)
  assert.deepEqual([...route[from.level][0]], [from.x,from.y])
  assert.deepEqual([...route[to.level].at(-1)], [to.x,to.y])
  const step = Math.sign(to.level-from.level)
  if (!step) {
    assert.equal(chosen,null)
    verifyLine(from.level,route[from.level])
    return route
  }
  if (expected) assert.equal(chosen?.id,expected,description)
  const levels = byId[chosen?.id]
  assert.ok(levels, `No registered stair for ${description}`)
  const exit = step > 0 ? 'up' : 'down', arrival = step > 0 ? 'down' : 'up'
  const best = shortest(from,to)
  const actual = Object.values(route).reduce((sum,line) => sum+length(line),0)
  assert.equal(chosen.id,best.id,description)
  assert.ok(Math.abs(actual-best.total)<=epsilon,
    `${description} via ${chosen.id} measures ${actual}, expected ${best.total}`)
  for (let level = from.level; ; level += step) {
    const line = route[level]
    verifyLine(level,line)
    if (level !== from.level) assert.deepEqual(line[0],levels[level][arrival])
    if (level === to.level) break
    assert.deepEqual(line.at(-1),levels[level][exit])
    if (level !== from.level) {
      const [x,y,w,h] = levels[level].stair
      if (chosen.id === 'central') {
        assert.ok(line.every(([u,v]) => x < u && u < x+w && y < v && v < y+h))
        assert.ok(Math.abs(line[0][0]-line.at(-1)[0]) > w/3)
        assert.ok(line.some(([,v]) => v < y+11))
      } else {
        // Side landings sit just outside the treads and handrails.
        assert.ok(line.every(([u,v]) => x-8 < u && u < x+w+8 && y-8 < v && v < y+h+8))
      }
    }
  }
  return route
}

test('all 22,772 directed inter-floor routes take the shortest complete walk', () => {
  assert.equal(atlas.orderedRooms.length,167)
  assert.equal(ground.length,6)
  const places = [entry,...ground,...atlas.orderedRooms.map(roomPoint)]
  let count = 0
  for (const from of places) {
    assert.ok(router.walkable(from),JSON.stringify(from))
    for (const to of places) {
      if (from.level === to.level) continue
      verify(from,to)
      count++
    }
  }
  assert.equal(count,22772)
})

test('routes between and within upper floors stay on the selected landing in transit', () => {
  for (const from of [211,304,406,527]) {
    for (const to of [251,338,430,501]) verify(room(from),room(to))
  }
})

test('every registered flight connects its two landings in both directions', () => {
  const tops = {central:5, west:5, east:5, dining:3}
  assert.deepEqual(Object.keys(byId).sort(),Object.keys(tops).sort())
  for (const {id,levels} of stairs) {
    assert.equal(Object.keys(levels).length,tops[id])
    for (let level = 1; level <= tops[id]; level++) {
      const {stair,up,down} = levels[level]
      if (level > 1) assert.ok(atlas.floors[level].stairs.includes(stair))
      assert.equal(!!down,level > 1)
      assert.equal(!!up,level < tops[id])
      if (!up) continue
      const lower = point(level,up), upper = point(level+1,levels[level+1].down)
      verify(lower,upper,id)
      verify(upper,lower,id)
      assert.equal(router.nearest(lower,level)?.id,id)
      assert.equal(router.nearest(upper,level+1)?.id,id)
    }
  }
})

test('one start can use all four stairs depending on the destination, in either direction', () => {
  const start = room(231)
  assert.equal(router.nearest(start,3)?.id,'west')
  for (const [number,id] of [[301,'east'],[305,'dining'],[312,'central'],[338,'west']]) {
    const target = room(number)
    assert.deepEqual(router.path(start,target),verify(start,target,id))
    verify(target,start,id)
  }
  assert.equal(router.nearest(start,3)?.id,'west')
  verify(point(1,[-176.3,621.2]),room(501),'west')
  verify(point(1,[978.8,622.7]),room(527),'east')
})

test('the walk across an intermediate landing can change the best staircase', () => {
  const from = room(201), to = room(405)
  const via = id => distancesVia(from,to,stairs.find(s => s.id === id))
  const central = via('central'), east = via('east')
  assert.ok(central.first + central.last < east.first + east.last)
  assert.ok(central.total > east.total)
  assert.equal(router.nearest(from,4)?.id,'central')
  verify(from,to,'east')
  verify(to,from,'east')
})

test('the free map still measures the approach through doors rather than in a straight line', () => {
  const start = room(412)
  const direct = ([x,y]) => Math.hypot(start.x-x,start.y-y)
  const east = byId.east[4].up, central = byId.central[4].up
  assert.ok(direct(east) < direct(central))
  assert.ok(walk(start,east) > walk(start,central))
  verify(start,room(527),'central')
  assert.equal(router.nearest(start,5)?.id,'central')
})

test('the shortest approach follows visible corners and can use a different doorway', () => {
  // Measured around the wall corners with a two-unit walking clearance.
  // Smoothing a four-neighbour grid route chose the central stair in both cases.
  for (const [origin,target,id,nearest,central] of [
    [323,527,'west',394.56,412.20],
    [218,301,'east',229.97,241.05],
  ]) {
    const from = room(origin), to = room(target)
    const line = verify(from,to,id)[from.level]
    assert.equal(router.nearest(from,to.level)?.id,id)
    assert.ok(Math.abs(length(line)-nearest) < .01)
    assert.ok(Math.abs(walk(from,byId.central[from.level].up)-central) < .01)
    for (let i = 1; i < line.length; i++) {
      for (const [x,y,w,h] of obstacles[from.level]) {
        assert.ok(!intersects(line[i-1],line[i],[x-2,y-2,w+4,h+4]))
      }
    }
  }
})

test('equal complete walks prefer the shorter approach, then the registered stair order', () => {
  // Find points in the actual corridors equidistant from two alternatives.
  const difference = p => {
    const direction = p.level===1 ? 'up' : 'down'
    return walk(p,byId.central[p.level][direction]) - walk(p,byId.east[p.level][direction])
  }
  function atDifference(level,desired) {
    let left=650, right=910
    for (let i=0; i<40; i++) {
      const x = (left+right)/2
      if (difference(point(level,[x,624])) < desired) left=x
      else right=x
    }
    const p = point(level,[left,624])
    assert.ok(Math.abs(difference(p)-desired)<1e-8)
    return p
  }
  const to = room(222), from = atDifference(1,-difference(to))
  verify(from,to,'east')
  verify(to,from,'central')
  verify(point(1,[from.x-.1,624]),to,'central')
  verify(point(1,[from.x+.1,624]),to,'east')
  verify(atDifference(1,0),atDifference(2,0),'central')
})

test('the dining staircase stops at level 3, including when starting inside the dining hall', () => {
  const hall = point(1,spots.find(spot => spot.id === 'eat').center)
  verify(hall,room(304),'dining')
  verify(hall,room(312),'east')
  verify(hall,room(527),'east')
  verify(room(304),entry,'east')
  verify(room(251),room(304),'dining')
  verify(room(251),room(312),'east')
  verify(room(251),room(414),'east')
  assert.equal(router.nearest(room(251),4)?.id,'east')
})

test('a blocked transfer is skipped in both directions and a missing floor breaks the route', () => {
  const {up,down} = byId.west[3]
  const column = [(up[0]+down[0])/2,(up[1]+down[1])/2]
  const floor = atlas.floors[3]
  const blocked = {...floor, columns:[...floor.columns,column]}
  const withThirdFloor = third => new IndoorRouter({floors:{...atlas.floors,3:third}},groundContour,getGroundWalls)
  const detour = withThirdFloor(blocked), missing = withThirdFloor(undefined)
  for (const [from,to] of [[room(231),room(527)],[room(527),room(231)]]) {
    verify(from,to,'west')
    assert.equal(detour.journey(from,to)?.stairs.id,'central')
    assert.equal(detour.nearest(from,to.level)?.id,'central')
    assert.equal(missing.journey(from,to),null)
    assert.equal(missing.nearest(from,to.level),null)
  }
})

test('a blocked landing rules out that stair even when the obstruction is at the destination', () => {
  const [x,y] = byId.east[1].up
  const closed = new IndoorRouter(atlas,groundContour,() => [...getGroundWalls(),[x-2,y-2,4,4]])
  const med = ground[spots.findIndex(spot => spot.id === 'med')]
  for (const [from,to] of [[med,room(406)],[room(406),med]]) {
    verify(from,to,'east')
    assert.equal(closed.journey(from,to)?.stairs.id,'central')
  }
})

test('fractional taps, a five-unit doorway and neighbouring points across a jamb', () => {
  verify(point(1,[-176.3,621.2]),point(1,[978.8,622.7]))
  verify(point(1,[377.3,713.7]),point(1,[377.4,713.8]))
  const narrow = verify(point(1,[510,598]),point(1,[529,598]))
  assert.equal(narrow[1].length,2)
  assert.ok(verify(point(1,[617,617]),point(1,[617,609]))[1].length > 2)
  const nearWall = verify(point(1,[870,611.25]),point(1,[857.88,609.4]))
  assert.ok(nearWall[1].every(([x]) => x >= 857.88 && x <= 870), 'no overshoot near a tap')
  for (let level = 2; level <= 5; level++) {
    const start = point(level,[490.3,624.8])
    verify(start,point(level,[487.8,625.2]))
    verify(start,entry)
  }
})

test('walls, columns, voids, shafts, sealed rooms, invalid and exterior points are rejected', () => {
  const invalid = [null, undefined, {}, point(0,[377,714]), point(6,[377,714]),
    point('1',[377,714]), point(1,[NaN,714]), point(1,[377,Infinity]), point(1,['377',714]),
    point(1,[405,500]), point(1,[337,680]), point(1,[535,575]), point(1,[449,710]),
    point(1,[449.01,710]), point(1,[0,300]), point(1,[-1000,0])]
  for (const [key,floor] of Object.entries(atlas.floors)) {
    for (const [x,y,w,h] of [...floor.voids,...floor.shafts]) invalid.push(point(+key,[x+w/2,y+h/2]))
    for (const column of floor.columns) invalid.push(point(+key,column))
  }
  for (const tap of invalid) {
    assert.equal(router.walkable(tap),false,JSON.stringify(tap))
    assert.equal(router.path(tap,entry),null)
    assert.equal(router.path(entry,tap),null)
    assert.equal(router.nearest(tap,2),null)
  }
  assert.equal(router.journey(entry,entry),null)
  assert.equal(router.nearest(entry,6),null)
  verify(point(1,[448.9,710]),entry)
})

test('switching flights on a single floor goes around the central rail', () => {
  for (let level = 1; level <= 5; level++) {
    const line = verify(point(level,[473,575]),point(level,[501,575]))[level]
    assert.ok(line.length > 2)
  }
})

test('only the dining flights run along X with a landing at the right end of the rails', () => {
  for (let level = 2; level <= 5; level++) {
    const flights = sideSteps[level].filter(([, , , ,side]) => side)
    const bars = rails[level].filter(([, ,w,h]) => w > h)
    assert.equal(flights.length,level <= 3 ? 2 : 0)
    assert.equal(bars.length,flights.length*2)
    if (!flights.length) continue
    const {up,down,stair} = byId.dining[level]
    const [left,top,width,height] = stair
    for (const [x,y,w,h] of flights) {
      assert.ok(w > h && x >= left && x+w <= left+width && y >= top && y+h <= top+height)
    }
    for (const [x,y,w,h] of bars) {
      assert.ok(x >= left && x+w <= left+width && y >= top && y+h <= top+height)
      assert.ok(router.floor(level).boxes.some(([l,t,r,b]) => l === x && t === y && r === x+w && b === y+h))
    }
    for (const [u,v] of [up,down].filter(Boolean)) {
      assert.ok(flights.some(([x,y,w,h]) => u > x+w && v > y && v < y+h))
      assert.ok(router.floor(level).clear([u,v],[u,v],2))
    }
  }
})

test('routes to 406А, 251 and the third-floor wing clear every rendered side flight and rail', () => {
  assert.equal(rails[1].length,3)
  assert.equal(sideSteps[1].length,5)
  for (const [x,y,w,h] of sideSteps[1]) {
    assert.equal(router.walkable(point(1,[x+w/2,y+h/2])),false)
  }
  verify(point(1,[-202,579]),point(1,[-144,590]))
  for (const [level,floor] of Object.entries(atlas.floors)) {
    const paired = floor.stairs.filter(([, ,w]) => w <= 75).length
    assert.equal(rails[level].length,paired*4)
    assert.equal(sideSteps[level].length,floor.stairs.length+paired-2)
    for (const [x,y,w,h] of [...sideSteps[level],...rails[level]]) {
      assert.ok(w > 0 && h > 0)
      assert.equal(router.walkable(point(+level,[x+w/2,y+h/2])),false)
    }
  }
  verify(room('406А'),room(251))
  verify(room(251),room(304))
  verify(room(304),room('406А'))
})

test('landmarks to 312 annotate the measured walk through the real door and all landings', () => {
  const FloorDirections = runInNewContext(asset('itinerary.js')+'\nFloorDirections')
  const directions = new FloorDirections(atlas,spots,JSON.parse(asset('route.json')),router)
  const trip = directions.build(directions.resolve('entry'),directions.resolve('1-312'))
  const calculated = verify(entry,room(312),'central')
  assert.equal(trip.stairs.id,'central')
  assert.deepEqual([...trip.levels],[1,2,3])
  for (const level of trip.levels) {
    const {path,ranges,hints} = trip.legs[level]
    assert.deepEqual(path,calculated[level])
    assert.equal(hints.length,3)
    assert.equal(ranges.length,hints.length)
    let index = 0
    for (const [start,end] of ranges) {
      assert.equal(start,index)
      assert.ok(Number.isInteger(end) && end>start)
      index = end
    }
    assert.equal(index,path.length-1)
    if (level<3) assert.deepEqual(path.at(-1),trip.legs[level+1].path[0])
  }
  const {x,y,w,h} = atlas.rooms.get('1-312')
  const [wall,,,gaps] = atlas.floors[3].horizontal.find(([v,l,r]) =>
    Math.abs(v-y-h)<epsilon && l<=x && r>=x+w)
  const door = gaps.find(u => u>x && u<x+w)
  const last = trip.legs[3].path
  assert.ok(last.some(([u,v],i) => i>0 && v<wall && last[i-1][1]>=wall &&
    intersects(last[i-1],[u,v],[door-5.5,wall,11,0])))
})

test('ground geometry is lazy and reused after a route change', () => {
  assert.deepEqual(coldGround,getGroundWalls(), 'same obstacles when restoring a journey upstairs')
  let calls = 0
  const lazy = new IndoorRouter(atlas,groundContour,() => { calls++; return getGroundWalls() })
  assert.ok(lazy.path(room(527),room(304)))
  assert.equal(calls,0)
  assert.ok(lazy.walkable(entry))
  assert.ok(lazy.path(entry,room(251)))
  assert.equal(calls,1)
})

test('each authored route from the entrance also clears the ground-floor obstacles', () => {
  for(const spot of spots) {
    verifyLine(1,spot.path)
    assert.equal(spot.hints.length,spot.path.length-1)
  }
})

