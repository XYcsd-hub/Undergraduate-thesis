export function markerContent(className, lines = [], documentRef = document) {
  const root = documentRef.createElement('div')
  root.className = className
  for (const line of lines) {
    const child = documentRef.createElement('div')
    child.className = line.className || ''
    child.textContent = String(line.text ?? '')
    root.appendChild(child)
  }
  return root
}

const markerListeners = new WeakMap()

export function createMarker(sdk, options, onClick) {
  const marker = new sdk.Marker(options)
  if (onClick) {
    marker.on('click', onClick)
    markerListeners.set(marker, onClick)
  }
  return marker
}

export function removeMarkers(markers) {
  for (const marker of markers) {
    const listener = markerListeners.get(marker)
    if (listener) marker.off('click', listener)
    markerListeners.delete(marker)
    marker.setMap(null)
  }
}
