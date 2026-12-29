import t from '../texts/public-plan.js';

/**
 * "Ver más" para un texto que se corta a unas líneas: el botón aparece solo si el texto no entra.
 * El contenedor trae un `p` y un `button hidden` con aria-expanded; `collapsedClass` es la que corta.
 */
export function initReadMore(container, collapsedClass) {
    if (!container) return;
    const text = container.querySelector('p');
    const button = container.querySelector('button');
    let expanded = false;

    function show() {
        text.classList.toggle(collapsedClass, !expanded);
        button.setAttribute('aria-expanded', String(expanded));
        button.textContent = expanded ? t.showLess : t.showMore;
    }

    function measure() {
        // Al imprimir el tablero no se dibuja y no hay nada que medir.
        if (container.clientWidth === 0) return;
        text.classList.add(collapsedClass);
        const overflowing = text.scrollHeight > text.clientHeight + 1;
        button.hidden = !overflowing;
        if (!overflowing) expanded = false;
        show();
    }

    button.addEventListener('click', () => {
        expanded = !expanded;
        show();
        // Al cerrar un texto largo el botón sube con él: se queda a la vista, que tiene el foco.
        if (!expanded) button.scrollIntoView({ block: 'nearest' });
    });

    // Observe width only: expanding the text also changes the container's height.
    let width;
    new ResizeObserver(([entry]) => {
        if (entry.contentRect.width === width) return;
        width = entry.contentRect.width;
        measure();
    }).observe(container);
    // La tipografía llega después que la página, y con ella cambia dónde corta cada renglón.
    document.fonts.addEventListener('loadingdone', measure);
    measure();
}
