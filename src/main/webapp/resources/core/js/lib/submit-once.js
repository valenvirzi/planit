/**
 * Un doble clic en un `<form data-submit-once>` manda el formulario una sola vez: la segunda
 * respuesta es la que se ve, y diría que la persona ya estaba cuando recién se suma.
 */
export function submitOnce() {
  document.querySelectorAll('form[data-submit-once]').forEach((form) => {
    const button = form.querySelector('[type="submit"]');
    form.addEventListener('submit', () => { button.disabled = true; });
    // Con el botón Atrás la página puede volver tal como quedó.
    window.addEventListener('pageshow', (event) => { if (event.persisted) button.disabled = false; });
  });
}
