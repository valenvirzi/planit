/**
 * [USEARCH] Buscador de personas del navbar.
 *
 * El input de escritorio y el del menú mobile comparten `[data-user-search]`. Buscar es enviar el
 * form GET con Enter; en /users los dos inputs muestran la consulta para que el navbar no parezca
 * vacío mientras se ven los resultados.
 */
(function () {
  if (window.location.pathname !== '/users') return;
  const current = new URLSearchParams(window.location.search).get('q');
  if (!current) return;

  for (const input of document.querySelectorAll('[data-user-search]')) {
    if (!input.value) input.value = current;
  }
})();
