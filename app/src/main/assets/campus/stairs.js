// Shared by the ground-floor renderer, obstacle mask and stair landings.
const eastFlights = [[897,564,11,31],[910,564,11,31]]
const diningFlight = [885,382,30,19]
const westFlights = [[-187,562,16,32],[-168,562,16,32]]

function campusStairs(atlas) {
  const centralPoint = lower => [lower % 2 ? 473 : 501, 588]
  const central = {1:{stair:[459,556,56,55], up:centralPoint(1)}}

  // Approach the side flights from the corridor. Where a shaft extends
  // beyond the last tread the crossing has to clear it as well.
  function approach([x,y,w,h], shaft) {
    const end = shaft ? Math.max(y+h, shaft[1]+shaft[3]) : y+h
    return [x+w/2, end+4]
  }
  function groundLanding([left,right], up) {
    const [x,y,,h] = left
    return {stair:[x,y,right[0]+right[2]-x,h], up:approach(up)}
  }
  const west = {1:groundLanding(westFlights, westFlights[0])}
  const east = {1:groundLanding(eastFlights, eastFlights[1])}
  // The dining stair runs sideways. On level 1 stop at the hall side of
  // the doorway, since the narrow opening cannot fit the routing clearance.
  const dining = {1:{stair:diningFlight, up:[936,396]}}

  for (let level = 2; level <= 5; level++) {
    const floor = atlas.floors[level]
    if (!floor) continue
    const index = upperStairIndices[level]
    central[level] = {stair:floor.central, down:centralPoint(level-1)}
    if (level < 5) central[level].up = centralPoint(level)

    function landing({stair,treads,shaft}, down) {
      const entry = {stair, down:approach(treads[down], shaft)}
      if (level < 5) entry.up = approach(treads[1-down], shaft)
      return entry
    }
    west[level] = landing(floor.flights[index.west], 1)
    east[level] = landing(floor.flights[index.east], 0)
    if (index.dining !== undefined) {
      const {stair,treads} = floor.flights[index.dining]
      const beside = ([x,y,w,h]) => [x+w+4,y+h/2]
      dining[level] = {stair, down:beside(treads[0])}
      if (level === 2) dining[level].up = beside(treads[1])
    }
  }
  return [
    {id:'central', name:'Центральная лестница', approach:'к центральной лестнице', levels:central},
    {id:'west', name:'Левая лестница', approach:'к левой лестнице', levels:west},
    {id:'east', name:'Правая лестница', approach:'к правой лестнице', levels:east},
    {id:'dining', name:'Лестница у столовой', approach:'к лестнице у столовой', levels:dining},
  ]
}
