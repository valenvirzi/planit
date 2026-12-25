/**
 * Touch on a map that sits in the middle of a page: one finger scrolls the page, as anywhere else,
 * and two fingers move and zoom the map (Leaflet's touchZoom follows the midpoint of the pinch).
 * The mouse keeps dragging it. A full-screen map has no page to scroll and does not need this.
 *
 * Decided per gesture, not per device: a laptop can have both. `pointerdown` arrives before the
 * `touchstart` or `mousedown` that Leaflet listens to. The `touch-action` is what lets the browser
 * scroll; Leaflet's stylesheet asks for `none` while the map can be dragged.
 */
export function letOneFingerScroll(map) {
  const container = map.getContainer();
  container.style.touchAction = 'pan-x pan-y';
  container.addEventListener(
    'pointerdown',
    (event) => {
      if (event.pointerType === 'mouse') map.dragging.enable();
      else map.dragging.disable();
    },
    true
  );
}
