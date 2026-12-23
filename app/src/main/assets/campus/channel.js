// Android transfers the private port to this top-level, asset-only page.
function connect(start) {
  window.addEventListener('message', event => {
    const port = event.ports[0]
    if (!port) return
    const send = (type, value) => port.postMessage(JSON.stringify({type, value}))
    function resize(viewport) {
      if (viewport?.width > 0 && viewport.height > 0) {
        root.style.setProperty('--map-width', viewport.width+'px')
        root.style.setProperty('--map-height', viewport.height+'px')
      }
    }
    const receive = callback => {
      port.onmessage = message => {
        const cmd = JSON.parse(message.data)
        if (cmd.type !== 'viewport') return callback(cmd)
        resize(cmd.value)
        window.dispatchEvent(new Event('resize'))
      }
    }
    const fail = () => send('error')
    window.addEventListener('error', fail, {once:true})
    window.addEventListener('unhandledrejection', fail, {once:true})
    const options = JSON.parse(event.data)
    const root = document.documentElement
    root.dataset.mode = options.dark ? 'night' : 'light'
    root.dataset.paint = 'pine'
    root.style.setProperty('--fontRate', options.scale)
    resize(options.viewport)
    start(options, send, receive)
  }, {once:true})
}
