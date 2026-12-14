(() => {
  if (window.__ytaStart) return
  window.__ytaStart = 1
  const AD_FIELDS = ['adPlacements', 'adSlots', 'playerAds', 'adBreakHeartbeatParams']
  const clean = o => {
    if (o && typeof o === 'object' && !Array.isArray(o) && AD_FIELDS.some(k => k in o)) {
      for (const k of AD_FIELDS) delete o[k]
    }
  }
  const strip = o => {
    if (Array.isArray(o)) o.forEach(i => i && clean(i.playerResponse))
    else if (o && typeof o === 'object') { clean(o); clean(o.playerResponse) }
    return o
  }
  const parse = JSON.parse
  JSON.parse = function () { return strip(parse.apply(this, arguments)) }
  const json = Response.prototype.json
  Response.prototype.json = function () { return json.apply(this, arguments).then(strip) }
  let initial
  Object.defineProperty(window, 'ytInitialPlayerResponse', {
    configurable: true, get: () => initial, set: v => { initial = strip(v) },
  })
})()
