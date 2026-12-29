/**
 * Los textos que Leaflet pone por su cuenta, en el idioma de la página. Lo importan los dos
 * modulos de mapas (places-map.js y map-picker.js), asi que valen para todo mapa del sitio.
 */
import t from '../texts/maps.js';

L.Control.Zoom.mergeOptions({ zoomInTitle: t.zoomIn, zoomOutTitle: t.zoomOut });

L.Control.Attribution.mergeOptions({
  prefix: L.Control.Attribution.prototype.options.prefix.replace(
    'A JavaScript library for interactive maps',
    t.leafletDescription
  )
});

/* El pin comun de Leaflet, el que se arrastra en el ABM de lugares. Los otros los arma
   buildMarker() con su nombre. */
L.Marker.mergeOptions({ alt: t.placePin });

/* La cruz del globo no tiene opcion para su nombre: se lo cambia al abrirlo. */
L.Map.addInitHook(function () {
  this.on('popupopen', ({ popup }) => {
    popup.getElement()
      .querySelector('.leaflet-popup-close-button')
      ?.setAttribute('aria-label', t.closePopup);
  });
});
