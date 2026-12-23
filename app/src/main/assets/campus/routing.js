function walkLength(line) {
  let length = 0
  for (let i = 1; i < line.length; i++) {
    length += Math.hypot(line[i][0]-line[i-1][0], line[i][1]-line[i-1][1])
  }
  return length
}

// Coordinates stay in plan units. Projection, camera and zoom never enter the search.
class IndoorRouter {
  constructor(atlas, groundContour, getGroundWalls) {
    this.atlas = atlas
    this.groundContour = groundContour
    this.getGroundWalls = getGroundWalls
    this.plans = new Map()
    this.stairs = campusStairs(atlas)
    this.central = this.stairs.find(stairs => stairs.id === 'central').levels
  }

  ground() {
    const rails = [460,486,513].map(x => [x-.85,566-.85,1.7,28+1.7])
    return new IndoorPlan(this.groundContour, [...this.getGroundWalls(), ...rails], this.central[1].up)
  }

  floor(level) {
    if (!Number.isInteger(level) || level < 1 || level > 5) return null
    if (!this.plans.has(level)) {
      const upper = this.atlas.floors[level]
      if (level > 1 && !upper?.central) return null
      this.plans.set(level, level === 1
        ? this.ground()
        : new IndoorPlan(upper.contour, upperObstacles(upper), this.central[level].down, 6.2))
    }
    return this.plans.get(level)
  }

  walkable(point) {
    return !!this.floor(point?.level)?.locate(point)
  }

  path(from, to) {
    return this.journey(from,to)?.path ?? null
  }

  journey(from, to) {
    const end = this.floor(to?.level)?.locate(to)
    if (!end) return null
    if (from?.level !== to.level) return this.viaStairs(from,to.level,end)
    if (from.x === to.x && from.y === to.y) return null
    const floor = this.floor(from.level)
    const line = floor.route(floor.locate(from),end)
    return line && {path:{[from.level]:line}, stairs:null}
  }

  nearest(from, level) {
    return this.viaStairs(from,level)?.stairs ?? null
  }

  viaStairs(from, level, end) {
    const origin = this.floor(from?.level)
    const start = origin?.locate(from)
    if (!start || !this.floor(level)) return null
    const step = Math.sign(level-from.level)
    const directions = step === 0 ? ['up','down'] : [step > 0 ? 'up' : 'down']
    const epsilon = 1e-7
    let best = null, shortest = Infinity, bestTie = Infinity
    for (const stairs of this.stairs) for (const direction of directions) {
      const exit = stairs.levels[from.level]?.[direction]
      if (!exit || !stairs.levels[level]) continue
      // Both straight-line bounds are local to their own floor plan.
      // A longer approach can still lead to a much shorter final walk.
      let finalBound = 0
      if (end) {
        const entry = stairs.levels[level][step > 0 ? 'down' : 'up']
        if (!entry) continue
        finalBound = Math.hypot(entry[0]-end.point[0],entry[1]-end.point[1])
      }
      if (Math.hypot(exit[0]-from.x,exit[1]-from.y)+finalBound > shortest+epsilon) continue
      const first = origin.route(start,origin.at(exit),true)
      if (!first) continue
      const approach = walkLength(first)
      if (approach+finalBound > shortest+epsilon) continue
      const path = step ? this.continueVia(stairs,from.level,level,step,end) : {}
      if (!path) continue
      // All alternatives climb the same number of floors. Include the
      // actual landing crossings, never distances between different plans.
      const total = Object.values(path).reduce((sum,line) => sum+walkLength(line),approach)
      // Free browsing has no destination and still focuses the nearest stair.
      const distance = end ? total : approach
      const tie = end ? approach : total
      if (distance < shortest-epsilon || (Math.abs(distance-shortest) <= epsilon && tie < bestTie-epsilon)) {
        path[from.level] = first
        best = {path,stairs}
        shortest = distance
        bestTie = tie
      }
    }
    return best
  }

  // Adjacent plans can place the same flight at different coordinates.
  // Stay on this stair's own landing throughout every intermediate floor.
  continueVia(stairs, from, to, step, end) {
    const path = {}
    for (let level = from+step; ; level += step) {
      const floor = this.floor(level)
      const ports = stairs.levels[level]
      const entry = step > 0 ? ports?.down : ports?.up
      const arrival = entry && floor?.at(entry)
      if (!arrival) return null
      if (level === to) {
        if (!end) return path
        const last = floor.route(end,arrival,true)
        if (!last) return null
        path[level] = last.reverse()
        return path
      }
      const exit = step > 0 ? ports.up : ports.down
      if (!exit || !floor.at(exit)) return null
      const {landing} = this.atlas.floors[level]
      const line = stairs.id === 'central'
        ? [entry, [entry[0],landing], [exit[0],landing], exit]
        : [entry,exit]
      if (line.some((p,i) => i && !floor.clear(line[i-1],p))) return null
      path[level] = line
    }
  }
}

// Match the square wall caps and 11-unit door openings in hor/vert.
function upperObstacles({horizontal, vertical, columns, shafts, voids, central, flights}) {
  const boxes = [...shafts, ...voids, ...columns.map(([x,y]) => [x-2.5,y-2.5,5,5])]
  for (const {stair,treads,rails} of flights) {
    // A side stair is reached at its landing. Never cut across its treads.
    if (stair !== central) boxes.push(...treads)
    for (const [x1,y1,x2,y2,width] of rails) {
      boxes.push([x1-width/2,y1-width/2,x2-x1+width,y2-y1+width])
    }
  }
  function runs(lines, upright) {
    for (const [axis, start, end, gaps] of lines) {
      let from = start
      function solid(to) {
        if (to <= from) return
        const box = [from-1.65, axis-1.65, to-from+3.3, 3.3]
        boxes.push(upright ? [box[1],box[0],box[3],box[2]] : box)
      }
      for (const door of gaps) {
        solid(door-5.5)
        from = door+5.5
      }
      solid(end)
    }
  }
  runs(horizontal, false)
  runs(vertical, true)
  return boxes
}

class IndoorPlan {
  constructor(contour, obstacles, stair, border = 0) {
    this.boxes = obstacles.map(([x,y,w,h]) => [x,y,x+w,y+h])
    // Close even the gaps in the exterior walls. No outdoor shortcuts.
    for (let i = 0; i < contour.length; i++) {
      const [x,y] = contour[i], [u,v] = contour[(i+1)%contour.length]
      this.boxes.push([Math.min(x,u)-border/2, Math.min(y,v)-border/2,
        Math.max(x,u)+border/2, Math.max(y,v)+border/2])
    }
    const xs = contour.map(p => p[0]), ys = contour.map(p => p[1])
    this.x0 = Math.floor(Math.min(...xs)/2)*2
    this.y0 = Math.floor(Math.min(...ys)/2)*2
    this.width = Math.ceil((Math.max(...xs)-this.x0)/2)+1
    this.height = Math.ceil((Math.max(...ys)-this.y0)/2)+1
    this.stair = this.cell(...stair)
  }

  // Keep a two-unit clearance on the two-unit grid. A four-neighbour
  // search cannot jump a thin wall or squeeze between touching corners.
  prepare() {
    const {x0,y0,width,height} = this
    const open = new Uint8Array(width*height).fill(1)
    for (const [l,t,r,b] of this.boxes) {
      const left = Math.max(0,Math.ceil((l-x0)/2)-1)
      const right = Math.min(width,Math.floor((r-x0)/2)+2)
      const bottom = Math.min(height-1,Math.floor((b-y0)/2)+1)
      for (let y = Math.max(0,Math.ceil((t-y0)/2)-1); y <= bottom; y++) {
        open.fill(0,y*width+left,y*width+right)
      }
    }
    // Retain only the component connected to the main stair. The grid
    // is used only for validating taps and finding a short snap near walls.
    this.reachable = new Uint8Array(open.length)
    if (!open[this.stair]) return
    const moves = [width,-width,1,-1]
    const queue = new Int32Array(open.length)
    queue[0] = this.stair
    this.reachable[this.stair] = 1
    let head = 0, tail = 1
    while (head < tail) {
      const i = queue[head++]
      for (let j = 0; j < 4; j++) {
        const next = i+moves[j]
        if (open[next] && !this.reachable[next]) {
          this.reachable[next] = 1
          queue[tail++] = next
        }
      }
    }
  }

  cell(x,y) {
    return Math.round((y-this.y0)/2)*this.width + Math.round((x-this.x0)/2)
  }

  point(i) {
    return [this.x0+2*(i%this.width), this.y0+2*Math.floor(i/this.width)]
  }

  // A segment and a rectangle are disjoint if separated on X, Y or the
  // segment normal. Used for both endpoint snaps and visibility edges.
  clear([x,y], [u,v], margin = 0) {
    const dx = u-x, dy = v-y
    const ax = dx < 0 ? -dx : dx, ay = dy < 0 ? -dy : dy
    const left = (x < u ? x : u)-margin, right = (x > u ? x : u)+margin
    const top = (y < v ? y : v)-margin, bottom = (y > v ? y : v)+margin
    const padding = 2*margin*(ax+ay)
    const boxes = this.boxes
    for (let i = 0; i < boxes.length; i++) {
      const box = boxes[i]
      if (box[0] > right || box[2] < left || box[1] > bottom || box[3] < top) continue
      const offset = (box[0]+box[2]-2*x)*dy - (box[1]+box[3]-2*y)*dx
      if ((offset < 0 ? -offset : offset) <= (box[2]-box[0])*ay + (box[3]-box[1])*ax + padding) return false
    }
    return true
  }

  at([x,y]) {
    return this.locate({x,y})
  }

  locate({x,y}) {
    if (!Number.isFinite(x) || !Number.isFinite(y) ||
        x < this.x0 || x >= this.x0+2*this.width ||
        y < this.y0 || y >= this.y0+2*this.height) return null
    if (!this.reachable) this.prepare()
    const point = [x,y], nearest = this.cell(x,y)
    if (this.reachable[nearest]) return {point, cell:nearest}
    let best = null, limit = 25
    for (let row = -2; row <= 2; row++) for (let col = -2; col <= 2; col++) {
      const cell = nearest + row*this.width + col
      if (!this.reachable[cell]) continue
      const candidate = this.point(cell)
      const d = (candidate[0]-x)**2 + (candidate[1]-y)**2
      if (d < limit && this.clear(point,candidate)) {
        best = {point,cell}
        limit = d
      }
    }
    return best
  }

  // A shortest walk around rectangles bends only at exposed corners. Build
  // this graph lazily, only when a direct walk is obstructed. A tiny offset
  // keeps the segments outside the closed two-unit clearance boundary.
  buildGraph() {
    this.vertices = []
    this.stairPaths = new Map()
    const epsilon = 1e-5, margin = 2+epsilon
    for (const [l,t,r,b] of this.boxes) {
      for (const sx of [-1,1]) for (const sy of [-1,1]) {
        const x = (sx < 0 ? l : r)+sx*margin, y = (sy < 0 ? t : b)+sy*margin
        // Probe both faces to discard buried corners and flush wall joins.
        if (!this.clear([x-sx*epsilon,y],[x,y-sy*epsilon],2)) continue
        const point = [x,y]
        const slope = sx*sy
        const edges = this.visible(point,slope)
        const i = this.vertices.length
        for (const [j,length] of edges) this.vertices[j].edges.push([i,length])
        this.vertices.push({point,slope,edges})
      }
    }
  }

  visible(point, slope = 0) {
    const [x,y] = point
    const edges = []
    for (let i = 0; i < this.vertices.length; i++) {
      const vertex = this.vertices[i]
      const dx = vertex.point[0]-x, dy = vertex.point[1]-y
      // At a turning corner a shortest segment must be tangent to the
      // obstacle. Discard diagonals aimed into or away from its interior.
      const product = dx*dy
      if (product*slope > 1e-7 || product*vertex.slope > 1e-7) continue
      if (this.clear(point,vertex.point,2)) edges.push([i,Math.hypot(dx,dy)])
    }
    return edges
  }

  // Dijkstra from the destination to each corner. Only the small trees
  // rooted at stair landings are retained between requests.
  shortestPaths(destination) {
    const n = this.vertices.length
    const distance = new Float64Array(n).fill(Infinity)
    const next = new Int32Array(n).fill(-1)
    const visited = new Uint8Array(n)
    for (const [i,length] of this.visible(destination)) distance[i] = length
    for (;;) {
      let best = Infinity, current = -1
      for (let i = 0; i < n; i++) {
        if (!visited[i] && distance[i] < best) {
          best = distance[i]
          current = i
        }
      }
      if (current < 0) break
      visited[current] = 1
      for (const [i,length] of this.vertices[current].edges) {
        if (best+length < distance[i]) {
          distance[i] = best+length
          next[i] = current
        }
      }
    }
    return {distance,next}
  }

  route(start, end, toStair = false) {
    if (!start || !end) return null
    if (start.cell === end.cell && this.clear(start.point,end.point)) return [start.point,end.point]
    // An exact tap may be closer to a jamb than the normal walking margin.
    // In that case keep the short, obstacle-checked link to its grid cell.
    const anchor = p => this.clear(p.point,p.point,2) ? p.point : this.point(p.cell)
    const a = anchor(start), b = anchor(end)
    const line = [start.point]
    if (a !== start.point) line.push(a)
    if (!this.clear(a,b,2)) {
      if (!this.vertices) this.buildGraph()
      const key = b.join(',')
      let tree = this.stairPaths.get(key)
      if (!tree) {
        tree = this.shortestPaths(b)
        if (toStair) this.stairPaths.set(key,tree)
      }
      if (!start.edges) start.edges = this.visible(a)
      let best = Infinity, current = -1
      for (const [i,length] of start.edges) {
        const cost = length+tree.distance[i]
        if (cost < best) {
          best = cost
          current = i
        }
      }
      if (current < 0) return null
      while (current >= 0) {
        line.push(this.vertices[current].point)
        current = tree.next[current]
      }
    }
    if (b !== end.point) line.push(b)
    line.push(end.point)
    return line
  }
}
