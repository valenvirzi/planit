/**
 * Los textos que Leaflet pone por su cuenta, que vienen en ingles. Lo importan los dos modulos de
 * mapas (places-map.js y map-picker.js), asi que valen para todo mapa del sitio.
 */
L.Control.Zoom.mergeOptions({ zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' });

L.Control.Attribution.mergeOptions({
  prefix: L.Control.Attribution.prototype.options.prefix.replace(
    'A JavaScript library for interactive maps',
    'Una biblioteca de JavaScript para mapas interactivos'
  )
});

/* El pin comun de Leaflet, el que se arrastra en el ABM de lugares. Los otros los arma
   buildMarker() con su nombre. */
L.Marker.mergeOptions({ alt: 'Ubicación del lugar' });

/* La cruz del globo no tiene opcion para su nombre: se lo cambia al abrirlo. */
L.Map.addInitHook(function () {
  this.on('popupopen', ({ popup }) => {
    popup.getElement()
      .querySelector('.leaflet-popup-close-button')
      ?.setAttribute('aria-label', 'Cerrar el globo');
  });
});
