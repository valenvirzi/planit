/**
 * Alta de plan del ABM admin: los tres pasos del alta de usuario (datos, paradas y privacidad y
 * permisos), sin Vue. El wizard solo muestra y oculta pasos y arma la lista de paradas con el
 * helper `el`; el horario lo calcula el servidor con el mismo camino que el alta de usuario
 * (PlanController.toPlan y PlanScheduler), asi que el form manda los campos tal cual.
 *
 * El picker de lugares (pages/plan-places-picker.js) habla con este wizard por dos eventos en
 * window: plan-places:add trae el lugar elegido y plan-places:changed devuelve los ids del draft.
 */
import { categoryLabel } from '../lib/category-labels.js';
import { el } from '../lib/dom.js';
import t from '../texts/plan-form.js';

const EVENT_ADD = 'plan-places:add';
const EVENT_CHANGED = 'plan-places:changed';
const STEP_NAMES = [t.stepDetails, t.stepPlaces, t.stepPrivacy];
const LAST_STEP = 3;
const INPUT_CLASS = 'field field--sm';
/* Iconos de la fila (Lucide, los mismos trazos que el edit) en vez de las flechas y la cruz
   Unicode, que cambian de dibujo segun la fuente. `el` solo crea HTML y un <svg> nace en su propio
   namespace, o el navegador no lo dibuja. */
const SVG_NS = 'http://www.w3.org/2000/svg';
const ICON_UP = ['m18 15-6-6-6 6'];
const ICON_DOWN = ['m6 9 6 6 6-6'];
const ICON_CLOSE = ['M18 6 6 18', 'm6 6 12 12'];

const svgNode = (tag, attributes, children = []) => {
  const node = document.createElementNS(SVG_NS, tag);
  Object.entries(attributes).forEach(([name, value]) => node.setAttribute(name, value));
  node.append(...children);
  return node;
};

const svgIcon = (paths) =>
  svgNode(
    'svg',
    {
      class: 'h-4 w-4',
      viewBox: '0 0 24 24',
      fill: 'none',
      stroke: 'currentColor',
      'stroke-width': '2',
      'stroke-linecap': 'round',
      'stroke-linejoin': 'round',
      'aria-hidden': 'true'
    },
    paths.map((d) => svgNode('path', { d }))
  );

const form = document.getElementById('plan-create-form');
if (form) {
  setupWizard(form);
}

function setupWizard(root) {
  const steps = [...root.querySelectorAll('[data-step]')];
  // El progreso esta arriba del form, no adentro: buscado en root la barra nunca avanzaba.
  const bars = [...document.querySelectorAll('[data-progress]')];
  const label = document.getElementById('plan-step-label');
  const list = document.getElementById('plan-draft-list');
  const emptyHint = document.getElementById('plan-draft-empty');
  const countText = document.getElementById('plan-draft-count');
  const hint = document.getElementById('plan-draft-hint');
  const transportOptions = document.getElementById('plan-transport-options');
  const prev = document.getElementById('plan-prev');
  const next = document.getElementById('plan-next');
  const submit = document.getElementById('plan-submit');

  /* Cada item: el lugar del catalogo y los campos de la fila, con los names del backend. */
  let draft = [];
  let current = 1;

  const hasPlaces = () => draft.length > 0;

  const showHint = (message) => {
    hint.textContent = message;
    hint.hidden = false;
  };

  /* Al cambiar de paso el foco va a la linea que nombra el paso nuevo, visible arriba del wizard
     y corrida de la barra sticky por su scroll-mt-6. La primera pintura no mueve foco ni scroll. */
  const showStep = (number, moveFocus = true) => {
    current = number;
    steps.forEach((section) => {
      section.hidden = Number(section.dataset.step) !== number;
    });
    bars.forEach((bar) => {
      bar.toggleAttribute('data-filled', Number(bar.dataset.progress) <= number);
    });
    label.textContent = t.stepLabel(number, LAST_STEP, STEP_NAMES[number - 1]);
    prev.hidden = number === 1;
    next.hidden = number === LAST_STEP;
    submit.hidden = number !== LAST_STEP;
    hint.hidden = true;
    if (!moveFocus) return;
    label.focus({ preventScroll: true });
    label.scrollIntoView({ block: 'start' });
  };

  /* Lo que cambia la lista (alta, baja, orden) se dibuja de nuevo y se avisa al picker. */
  const sync = () => {
    renderDraft();
    window.dispatchEvent(
      new CustomEvent(EVENT_CHANGED, { detail: draft.map((item) => item.place.id) })
    );
  };

  const renderDraft = () => {
    list.replaceChildren(...draft.map((item, index) => stopNode(item, index)));
    emptyHint.hidden = hasPlaces();
    countText.hidden = !hasPlaces();
    countText.textContent = t.stopCount(draft.length);
    submit.disabled = !hasPlaces();
    // El aviso de "falta un lugar" deja de ser cierto con la primera parada.
    if (hasPlaces()) hint.hidden = true;
  };

  /* El nombre dice sobre qué parada actúa; el tooltip, solo la acción. */
  const iconButton = (action, ariaLabel, paths, disabled, onClick, variant = 'btn-app--neutral') => {
    const button = el(
      'button',
      {
        type: 'button',
        'aria-label': ariaLabel,
        title: action,
        class: 'btn-app btn-app--sm btn-app--icon ' + variant,
        disabled: disabled ? '' : null
      },
      [svgIcon(paths)]
    );
    button.addEventListener('click', onClick);
    return button;
  };

  const move = (index, offset) => {
    const target = index + offset;
    [draft[index], draft[target]] = [draft[target], draft[index]];
    sync();
  };

  const remove = (index) => {
    draft.splice(index, 1);
    sync();
  };

  /* Nota, traslado y minutos: cada input escribe en el item, no en el DOM, asi el re-render no
     pierde lo tipeado. Los rótulos coinciden con la página de edición del plan. */
  const stopNode = (item, index) => {
    const prefix = 'places[' + index + '].';
    const noteId = 'draft-note-' + index;
    const modeId = 'draft-mode-' + index;
    const travelId = 'draft-travel-' + index;
    const place = item.place;

    const description = el('input', {
      id: noteId,
      type: 'text',
      name: prefix + 'description',
      maxlength: '255',
      'aria-label': t.noteAria(place.name),
      class: INPUT_CLASS,
      value: item.description
    });
    description.addEventListener('input', () => {
      item.description = description.value;
    });

    const mode = el('select', {
      id: modeId,
      name: prefix + 'transportModeToNext',
      'aria-label': t.transportToNextAria(place.name),
      class: INPUT_CLASS
    });
    mode.append(transportOptions.content.cloneNode(true));
    mode.value = item.transportModeToNext;
    mode.addEventListener('change', () => {
      item.transportModeToNext = mode.value;
    });

    const travel = el('input', {
      id: travelId,
      type: 'number',
      min: '1',
      name: prefix + 'travelMinutesToNext',
      placeholder: t.travelMinutesPlaceholder,
      'aria-label': t.travelMinutesAria(place.name),
      class: INPUT_CLASS,
      value: item.travelMinutesToNext
    });
    travel.addEventListener('input', () => {
      item.travelMinutesToNext = travel.value;
    });

    const details = [categoryLabel(place.category), place.address].filter(Boolean).join(' · ');
    const isLast = index === draft.length - 1;
    return el('li', { class: 'py-4 first:pt-0' }, [
      el('input', { type: 'hidden', name: prefix + 'placeId', value: place.id }),
      el('div', { class: 'flex flex-wrap items-center gap-3' }, [
        el('span', { class: 'stop-number', text: String(index + 1) }),
        el('div', { class: 'min-w-0 flex-1 basis-40' }, [
          el('p', { class: 'break-words font-medium text-gray-900', text: place.name }),
          el('p', { class: 'break-words text-sm text-gray-600', text: details })
        ]),
        el('div', { class: 'ml-auto flex shrink-0 gap-2' }, [
          iconButton(t.moveUp, t.moveUpPlace(place.name), ICON_UP, index === 0, () =>
            move(index, -1)
          ),
          iconButton(t.moveDown, t.moveDownPlace(place.name), ICON_DOWN, isLast, () =>
            move(index, 1)
          ),
          iconButton(
            t.remove,
            t.removePlace(place.name),
            ICON_CLOSE,
            false,
            () => remove(index),
            'btn-app--danger'
          )
        ])
      ]),
      el('div', { class: 'mt-3' }, [
        el('label', { for: noteId, class: 'field-label', text: t.noteLabel }),
        description
      ]),
      el('div', { class: 'mt-3 grid gap-3 sm:grid-cols-2' }, [
        el('div', {}, [
          el('label', { for: modeId, class: 'field-label', text: t.transportToNextLabel }),
          mode
        ]),
        el('div', {}, [
          el('label', { for: travelId, class: 'field-label', text: t.travelMinutesLabel }),
          travel
        ])
      ])
    ]);
  };

  /* El picker manda el lugar elegido. Un lugar repetido no suma otra parada. */
  window.addEventListener(EVENT_ADD, (event) => {
    const place = event.detail;
    if (draft.some((item) => item.place.id === place.id)) return;
    draft.push({ place, description: '', transportModeToNext: '', travelMinutesToNext: '' });
    sync();
  });

  next.addEventListener('click', () => {
    if (current === 1) {
      // reportValidity muestra el primer campo invalido del paso y corta el avance.
      const valid = [...steps[0].querySelectorAll('input, select, textarea')].every((field) =>
        field.reportValidity()
      );
      if (!valid) return;
    }
    if (current === 2 && !hasPlaces()) {
      showHint(t.noPlaces);
      return;
    }
    showStep(current + 1);
  });

  prev.addEventListener('click', () => showStep(current - 1));

  // Solo el boton del paso 3 crea el plan: un Enter en otro paso (buscador, campos de parada) no sale.
  // Sin lugares no hay plan: el submit no sale aunque el boton quede habilitado por un bug.
  root.addEventListener('submit', (event) => {
    if (current === LAST_STEP && hasPlaces()) return;
    event.preventDefault();
    if (current !== LAST_STEP) return;
    showStep(2);
    showHint(MSG_NO_PLACES);
  });

  renderDraft();
  showStep(1, false);
}
