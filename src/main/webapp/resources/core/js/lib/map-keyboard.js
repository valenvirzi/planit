/**
 * El teclado en todo mapa del sitio. Lo importan los dos modulos de mapas, igual que map-labels.js.
 *
 * - Escape cierra el globo abierto y nada mas: el que cierra un dialogo o un panel es el siguiente.
 * - Un globo que se cierra con el foco adentro se lo devuelve a su pin, o al mapa si el pin no lo
 *   recibe. Sin esto el foco vuelve al principio de la pagina.
 * - Espacio hace lo mismo que Enter en lo que Leaflet anuncia como boton.
 */

/* Leaflet solo escucha Escape con el foco en el mapa mismo, y ahi se lo queda aunque el globo ya
   este cerrado. */
L.Popup.mergeOptions({ closeOnEscapeKey: false });

/* Los pines reciben la tecla y no un clic: despues de arrastrar el mapa, Leaflet descarta todo clic
   que no venga de apretar el mouse. */
const activate = (element) => {
  if (element.matches('.leaflet-marker-icon')) {
    element.dispatchEvent(new KeyboardEvent('keypress', { key: 'Enter', keyCode: 13, bubbles: true }));
  } else {
    element.click();
  }
};

const focusPinOf = (map, popup) => {
  const pin = popup._source;
  // Un pin que se redibujo ya no esta, y quien lo saco decide adonde va el foco.
  if (!pin || !map.hasLayer(pin)) return;
  const element = pin.getElement();
  (element.tabIndex >= 0 ? element : map.getContainer()).focus({ preventScroll: true });
};

L.Map.addInitHook(function () {
  let opened = null;
  this.on('popupopen', ({ popup }) => { opened = popup; });
  this.on('popupclose', ({ popup }) => {
    if (opened === popup) opened = null;
    if (popup.getElement().contains(document.activeElement)) focusPinOf(this, popup);
  });

  this.getContainer().addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && opened) {
      event.preventDefault();
      event.stopPropagation();
      const popup = opened;
      popup.close();
      focusPinOf(this, popup);
    }
    if (event.key === ' ' && event.target.matches('[role="button"]')) {
      event.preventDefault();
      if (!event.repeat) activate(event.target);
    }
  });
});
