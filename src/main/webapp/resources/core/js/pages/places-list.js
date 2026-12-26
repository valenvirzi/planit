/**
 * The Places view: map, filters and the plan panel, extracted from
 * WEB-INF/templates/pages/places/list.html (docs/guide-js.md R4).
 *
 * `Vue`, `L` and `lucide` are globals from the vendored classic scripts, which the browser
 * runs before this module: modules are deferred, so all three exist when this file runs.
 */
import { apiFetch } from '../lib/api.js';
import { categoryColor } from '../lib/category-colors.js';
import { categoryLabel } from '../lib/category-labels.js';
import { el } from '../lib/dom.js';
import { normalizeName } from '../lib/map-picker.js';
import { readableHours } from '../lib/opening-hours.js';
import { forgetPlanDraft, loadPlanDraft, newDraftId, savePlanDraft } from '../lib/plan-draft.js';
import {
  effectiveMinutes,
  formatClock,
  formatDuration,
  scheduleStops,
  TRANSPORT_LABELS,
  travelMinutes
} from '../lib/plan-schedule.js';
import {
  buildMarker,
  categoryIconHtml as categoryIcon,
  categoryIconNode,
  directionsLink,
  directionsUrl
} from '../lib/places-map.js';
import { ErrorText } from '../lib/save-failure.js';

const { createApp, ref, computed, onMounted, watch, nextTick } = Vue;

const PLACEHOLDER_IMAGE = '/images/place-placeholder.svg';

/** El mismo texto que el detalle y la vista pública para una parada sin horario. */
const NO_SCHEDULE = 'Horario por definir';

/** Dos toques seguidos sobre el mismo lugar son uno solo. */
const DOUBLE_TAP_MS = 700;

/** Lo que espera la respuesta de "Crear plan". Con el envío identificado, probar otra vez es seguro. */
const CREATE_TIMEOUT_MS = 30000;

/** Lo que puede quedar debajo del borde sin que valga la pena avisar. */
const MORE_BELOW_PX = 8;

/** Adonde se vuelve después de entrar de nuevo: el wizard, con el borrador guardado. */
const CREATE_PATH = '/explore?create';

/** Lo que el wizard usa de un lugar. Se guarda con el borrador: así se ve antes que el catálogo. */
const draftPlace = ({ id, name, category, latitude, longitude, defaultDurationMinutes }) =>
  ({ id, name, category, latitude, longitude, defaultDurationMinutes });

/** Entre md y xl el detalle de un lugar se abre encima del panel Planes (pages/places/list.html). */
const DETAIL_COVERS_PLANS = window.matchMedia('(min-width: 768px) and (max-width: 1279.98px)');

/** El trazo del borrador usa el azul de la marca, leido del token como los de categoria. */
const routeColor = () =>
  getComputedStyle(document.documentElement).getPropertyValue('--primary').trim();

createApp({
  components: { ErrorText },
  setup() {
    // [APL] Sesión server-side vía data-* (guide-js R3): /api/plans devuelve [] igual para
    // anónimo y para un usuario sin planes, así que el gate del picker no puede salir del
    // fetch. Sin el atributo (render fuera del controller) se asume anónimo.
    const { isLogged: loggedFlag, accountId = '', today = '' } =
      document.getElementById('explore-app')?.dataset ?? {};
    const isLogged = loggedFlag === 'true';
    const places = ref([]);
    const selectedPlace = ref(null);
    const detailTitle = ref(null);
    let detailTrigger = null;
    const selectedCategory = ref('');
    const searchQuery = ref('');
    const searchInput = ref(null);
    const categories = ref([]);
    const plansQuery = ref('');
    const showCreatePlan = ref(false);
    const planNameInput = ref(null);
    const planPanel = ref(null);
    const placesTitle = ref(null);
    const planForm = ref(null);
    const planSteps = ref(null);
    const createPlanButton = ref(null);
    const createFromDetailButton = ref(null);
    const discardDialog = ref(null);
    const discardSummary = ref('');
    let openedFromDetail = false;
    let initialPlanData = '';
    /* El alta ya salió: hasta saber cómo terminó no se manda otra ni se toca lo cargado. */
    const creatingPlan = ref(false);
    const createFailure = ref(null);
    /* El primer envío que pudo haber llegado: `{ id, sent }`. Los que siguen repiten su id, y si el
       plan ya se había creado el servidor devuelve ese en vez de hacer otro igual. */
    let attempt = null;
    let planCreated = false;
    /* Lo cargado está guardado en la pestaña: irse no lo pierde. */
    let draftKept = true;
    /* Lo que hay para contar de un borrador recuperado. */
    const draftNotes = ref([]);
    // El alta que rechazó el servidor: qué se mandó y qué hay que corregir.
    const rejectedDraft = window.PLAN_DRAFT_SEED;
    const draftError = ref('');
    const planStep = ref(1);
    const draftPlaces = ref([]);
    const draftStatus = ref('');
    const repeatDialog = ref(null);
    const repeatPlace = ref(null);
    let lastTap = null;
    /* Los tres datos de los que sale el horario. La fecha vive en el input nativo, así que su
       ref es solo el espejo que necesita el preview. El fin del día no se expone: el preview (y
       el servidor) cierran siempre a las 23:00. */
    const planDate = ref('');
    const planStartTime = ref('10:00');
    const planTransportMode = ref('WALK');
    const publicPlans = ref([]);
    /* loading | ready | failed: una lista vacía sola no distingue "todavía no llegó" de "no
       hay" ni de "falló", y cada caso le dice otra cosa a quien mira el panel. */
    const placesStatus = ref('loading');
    const plansStatus = ref('loading');
    const error = ref('');
    const setError = (message) => {
      error.value = message;
    };
    /* A session expiry keeps the helper's sentence -- "log in again" is the only
       useful thing to say -- while every other failure keeps this page's copy. */
    const failure = (cause, fallback) => {
      console.error(cause);
      return cause.status === 401 ? cause.message : fallback;
    };
    let nextDraftKey = 0;
    let map = null;
    let mapResizeObserver = null;
    let markers = [];
    const markersByPlaceId = new Map();
    // [ITI] Capas del borrador sobre el mapa: handles propias, nunca las de los lugares.
    let draftMarkers = [];
    let draftRouteLine = null;

    const hasActiveFilters = computed(() =>
      Boolean(selectedCategory.value || searchQuery.value.trim())
    );

    const filteredPlaces = computed(() => {
      const words = normalizeName(searchQuery.value.trim()).split(/\s+/).filter(Boolean);
      return places.value.filter(place => {
        const matchCategory = !selectedCategory.value || place.category === selectedCategory.value;
        if (!matchCategory) return false;
        if (!words.length) return true;
        const haystack = normalizeName(
          [place.name, place.address, categoryLabel(place.category)].filter(Boolean).join(' ')
        );
        return words.every(word => haystack.includes(word));
      });
    });

    /* Lo que el mapa no puede mostrar solo. En celular es lo único a la vista: la lista, que dice lo
       mismo, está en su pestaña. */
    const mapNotice = computed(() => {
      if (placesStatus.value === 'loading') return 'Cargando lugares…';
      if (placesStatus.value === 'failed') return 'No se pudieron cargar los lugares. Recargá la página.';
      if (!places.value.length) return 'Todavía no hay lugares en el catálogo.';
      return filteredPlaces.value.length ? '' : 'Ningún lugar coincide con los filtros.';
    });

    /* Un icono de Lucide listo para v-html. La librería dibuja con stroke="currentColor", así
       que el color lo pone el contenedor. */
    const lucideIcon = (name, size = 16) =>
      lucide.createElement(lucide.icons[name], {
        width: size,
        height: size,
        'aria-hidden': 'true'
      }).outerHTML;

    /* OSM suele traer la web sin esquema ("parrilla.example.com"). Se asume https y nunca se
       navega a otro esquema: si el dato dice "javascript:...", el resultado es una URL HTTPS
       inválida en vez de código. Una web vacía devuelve '' y la fila no se muestra. */
    const websiteHref = (website) => {
      const raw = (website || '').trim();
      if (!raw) return '';
      return /^https?:\/\//i.test(raw) ? raw : 'https://' + raw;
    };

    const websiteLabel = (website) =>
      websiteHref(website).replace(/^https?:\/\//i, '').replace(/\/$/, '');

    /* tel: no lleva espacios ni guiones; el número que se muestra sí los conserva. */
    const telHref = (phone) => 'tel:' + (phone || '').replace(/[^\d+]/g, '');

    const clearFilters = () => {
      selectedCategory.value = '';
      searchQuery.value = '';
      // El botón se va con los filtros: sin esto el foco se perdía.
      searchInput.value.focus();
    };

    /* [DIS] La foto puede venir de un sitio ajeno que no responde: en vez del icono roto se
       muestra la misma ilustracion que un lugar sin foto. La guarda evita el bucle si tambien
       fallara el respaldo. */
    const onImageError = ({ target }) => {
      if (!target.src.endsWith(PLACEHOLDER_IMAGE)) target.src = PLACEHOLDER_IMAGE;
    };

    const applyFilters = () => {
      updateMarkers();
    };

    const overlayWidth = (id) => {
      const el = document.getElementById(id);
      return el ? el.offsetWidth : 0;
    };

    const focusPlace = async (place) => {
      if (!map || !place.latitude || !place.longitude) return;

      // The details aside is rendered after the reactive update.
      await nextTick();
      map.stop();
      // Instant: a second animated setView issued mid-zoom-animation is superseded by
      // the first one's target, so rapid card clicks would land on the wrong marker.
      map.setView([place.latitude, place.longitude], Math.max(map.getZoom(), 16), { animate: false });
      // Entre md y xl el detalle reemplaza a Planes sobre la izquierda; desde xl conviven.
      let offsetX = 0;
      if (window.innerWidth >= 1280) {
        offsetX = (overlayWidth('plans-aside') - overlayWidth('place-details-aside')) / 2;
      } else if (window.innerWidth >= 768) {
        offsetX = overlayWidth('place-details-aside') / 2;
      }
      if (offsetX) map.panBy([-offsetX, 0], { animate: false });
      // Un lugar que los filtros dejan afuera no tiene pin.
      markersByPlaceId.get(place.id)?.openPopup();
    };

    const detailCoversPlans = ref(DETAIL_COVERS_PLANS.matches);
    DETAIL_COVERS_PLANS.addEventListener('change', ({ matches }) => {
      detailCoversPlans.value = matches;
    });

    /* Tapado, el panel Planes sale del orden de tabulación. */
    const plansCovered = computed(() => detailCoversPlans.value && selectedPlace.value !== null);

    // Al achicar la ventana el foco puede quedar en el panel que se tapa: pasa a lo que se ve.
    watch(plansCovered, (covered) => {
      if (covered && document.activeElement?.closest('#plans-aside')) {
        detailTitle.value?.focus({ preventScroll: true });
      }
    });

    const openDetails = async (place, trigger) => {
      detailTrigger = trigger || document.activeElement;
      selectedPlace.value = place;
      await nextTick();
      detailTitle.value?.focus({ preventScroll: true });
    };

    const selectPlace = (place, event) => {
      openDetails(place, event?.currentTarget);
      focusPlace(place);
    };

    /* La URL puede traer un lugar (?place=, lo arma su ficha): se abre como si se lo hubiera
       elegido acá. Al cerrarlo el foco va a su pin, que está a la vista en todos los anchos. */
    const linkedPlaceId = () => new URLSearchParams(window.location.search).get('place');

    const removeFromUrl = (name) => {
      const url = new URL(window.location.href);
      url.searchParams.delete(name);
      window.history.replaceState(window.history.state, '', url);
    };

    const openLinkedPlace = () => {
      const id = linkedPlaceId();
      if (!id || rejectedDraft || placesStatus.value !== 'ready') return;
      const place = places.value.find(candidate => candidate.id === id);
      // Con la creación abierta manda el formulario: el lugar se muestra solo si entra al lado, y
      // sin quitarle el foco a quien ya está escribiendo.
      if (showCreatePlan.value && !coveredByLinkedPlace()) {
        if (place && window.innerWidth >= 1280) {
          detailTrigger = markersByPlaceId.get(place.id)?.getElement();
          selectedPlace.value = place;
          focusPlace(place);
        } else {
          removeFromUrl('place');
        }
        return;
      }
      if (!place) {
        setError('No encontramos ese lugar. Puede que ya no esté en PlanIt.');
        return;
      }
      openDetails(place, markersByPlaceId.get(place.id)?.getElement());
      focusPlace(place);
    };

    // Con otro lugar a la vista, o ninguno, la URL deja de nombrarlo: recargar muestra lo mismo.
    watch(selectedPlace, (place) => {
      if (linkedPlaceId() && place?.id !== linkedPlaceId()) removeFromUrl('place');
    });

    const filteredPlans = computed(() => {
      // La misma regla que la búsqueda del feed: sin acentos, mayúsculas ni espacios repetidos.
      const fold = (text) => normalizeName(text).trim().replace(/\s+/g, ' ');
      const query = fold(plansQuery.value);
      return publicPlans.value.filter(plan => fold(plan.name).includes(query));
    });

    /* Los campos del formulario, sin el token (es de la sesión) ni las paradas (van aparte). */
    const planEntries = () =>
      [...new FormData(planForm.value)]
        .filter(([name]) => name !== '_csrf' && !name.startsWith('places['));

    const planData = () => JSON.stringify(planEntries());

    const showWizard = async () => {
      showCreatePlan.value = true;
      await nextTick();
      initialPlanData = planData();
      new ResizeObserver(checkMoreBelow).observe(planSteps.value);
    };

    /* Si al paso a la vista le queda algo debajo del borde. */
    const moreBelow = ref(false);
    const checkMoreBelow = () => {
      const step = planSteps.value?.children[planStep.value - 1];
      moreBelow.value = Boolean(step) &&
        step.scrollHeight - step.clientHeight - step.scrollTop > MORE_BELOW_PX;
    };

    const showTab = (id) => { document.getElementById(id).checked = true; };

    const openCreatePlan = async (event) => {
      openedFromDetail = event.currentTarget === createFromDetailButton.value;
      if (openedFromDetail) {
        // En celular el formulario vive en la pestaña Planes.
        showTab('tab-plans');
        // El detalle y el formulario recién entran juntos desde xl: antes, uno tapa al otro.
        if (window.innerWidth < 1280) await closeDetails();
      }
      await showWizard();
      if (planNameInput.value) planNameInput.value.focus();
    };

    /* La URL puede pedir la creación (?create, la arman los "Crear plan" de las otras páginas).
       Mientras esté abierta la URL la sigue nombrando, así recargar vuelve al formulario. */
    const createRequested = () => new URLSearchParams(window.location.search).has('create');

    /* Lo que no se ve no toma el foco ni se anuncia: espera a que el layout base muestre la página. */
    const pageShown = async () => {
      while (document.documentElement.classList.contains('awaiting-styles')) {
        await new Promise((resolve) => requestAnimationFrame(resolve));
      }
    };

    /* Al cargar, el foco va al wizard sin sacárselo a quien ya está usando la página. */
    const focusWizardOnLoad = async () => {
      await pageShown();
      if (document.activeElement !== document.body) return;
      // Como en el resto de las páginas, al cargar no se abre el teclado de una pantalla táctil.
      if (planStep.value > 1 || window.matchMedia('(pointer: coarse)').matches) focusPlanStep();
      else planNameInput.value?.focus({ preventScroll: true });
    };

    const openRequestedCreatePlan = async () => {
      showTab('tab-plans');
      await showWizard();
      focusWizardOnLoad();
    };

    watch(showCreatePlan, (open) => {
      if (!open && createRequested()) removeFromUrl('create');
    });

    /* Abre el wizard con lo que ya se había cargado. Las paradas traen su lugar, así que no esperan
       al catálogo: cuando llega, refreshDraftStops las pone al día. */
    const openDraft = async ({ fields, stops, step }) => {
      showTab('tab-plans');
      await showWizard();
      const { eventDate, eventTime, transportMode, ...others } = fields;
      planDate.value = eventDate || '';
      planStartTime.value = eventTime || '';
      planTransportMode.value = transportMode || 'WALK';
      Object.entries(others).forEach(([name, value]) => {
        const field = planForm.value.elements[name];
        if (!field) return;
        if (field.type === 'checkbox') field.checked = true;
        else field.value = value;
      });
      draftPlaces.value = stops.map(stop => ({ key: nextDraftKey++, ...stop }));
      planStep.value = step;
      await nextTick();
    };

    /* Lleva al campo que rechazó el servidor, en el paso donde esté. */
    const showInvalidField = async (name) => {
      const input = planForm.value.elements[name];
      const step = [...planSteps.value.children].findIndex(group => group.contains(input));
      planStep.value = Math.max(step, 0) + 1;
      // Un campo rechazado dentro de "Permisos avanzados" no puede quedar escondido.
      const collapsed = input?.closest('details');
      if (collapsed) collapsed.open = true;
      await nextTick();
      if (input) input.focus({ preventScroll: true });
      else focusPlanStep();
    };

    /* El alta que se mandó como formulario y volvió rechazada (PlanController.rejectedDraft). */
    const reopenRejectedDraft = async () => {
      const { fields, field, message } = rejectedDraft;
      const stops = [];
      for (let index = 0; fields['places[' + index + '].placeId']; index++) {
        const sent = (name) => fields['places[' + index + '].' + name] || '';
        stops.push({
          place: { id: sent('placeId'), name: 'Lugar' },
          description: sent('description'),
          transportModeToNext: sent('transportModeToNext'),
          travelMinutesToNext: sent('travelMinutesToNext')
        });
      }
      await openDraft({ fields, stops, step: 1 });
      draftError.value = message;
      await showInvalidField(field);
    };

    const announceNotes = () => { draftStatus.value = draftNotes.value.join(' '); };

    /* Quien abrió el link de un lugar vino a verlo: con un borrador recuperado, la ficha va encima. */
    const coveredByLinkedPlace = () =>
      draftNotes.value.length > 0 && !createRequested() && linkedPlaceId() !== null;

    /* El borrador que quedó en la pestaña: se abre donde estaba, salvo que haya algo que corregir. */
    const recoverDraft = async (kept) => {
      const past = kept.fields.eventDate && kept.fields.eventDate < today;
      attempt = kept.attempt;
      await openDraft({ ...kept, step: past ? 1 : kept.step });
      draftNotes.value = ['Recuperamos el plan que estabas armando.'];
      if (past) draftNotes.value.push('La fecha que habías elegido ya pasó: elegí otra.');
      pageShown().then(announceNotes);
      if (coveredByLinkedPlace()) return;
      if (past) pageShown().then(() => planForm.value?.elements.eventDate.focus({ preventScroll: true }));
      else focusWizardOnLoad();
    };

    /* Los lugares del borrador, al día con el catálogo. El que ya no está se saca, y se dice. */
    const refreshDraftStops = () => {
      if (placesStatus.value !== 'ready' || !draftPlaces.value.length) return;
      const catalog = new Map(places.value.map(place => [place.id, place]));
      const gone = draftPlaces.value.filter(({ place }) => !catalog.has(place.id));
      draftPlaces.value = draftPlaces.value
        .filter(item => !gone.includes(item))
        .map(item => ({ ...item, place: catalog.get(item.place.id) }));
      if (!gone.length) return;
      const names = [...new Set(gone.map(({ place }) => place.name))];
      const note = 'Sacamos ' + new Intl.ListFormat('es').format(names) +
        (names.length === 1 ? ': ya no está disponible.' : ': ya no están disponibles.');
      if (planStep.value === 3 && !draftPlaces.value.length) planStep.value = 2;
      draftNotes.value.push(note);
      announceNotes();
    };

    /* Guarda lo cargado con cada cambio; sin nada cargado no queda nada para recuperar. */
    const keepDraft = () => {
      if (!planForm.value || planCreated) return;
      if (!draftSummary()) {
        forgetPlanDraft();
        return;
      }
      draftKept = savePlanDraft(accountId, {
        fields: Object.fromEntries(planEntries()),
        stops: draftPlaces.value.map(({ key, place, ...stop }) => ({ ...stop, place: draftPlace(place) })),
        step: planStep.value,
        attempt
      });
    };

    /* Lo que se pierde al cerrar, dicho en palabras; vacío si el borrador está como se abrió. */
    const draftSummary = () => {
      const count = draftPlaces.value.length;
      const losses = [];
      if (planData() !== initialPlanData) losses.push('los datos que cargaste');
      if (count) losses.push(stopsTotal.value);
      if (draftPlaces.value.some(item => item.description.trim())) {
        losses.push(count === 1 ? 'su nota' : 'sus notas');
      }
      return losses.length
        ? 'Vas a perder ' + new Intl.ListFormat('es').format(losses) + '.'
        : '';
    };

    /* La X, Cancelar y Escape pasan por acá. El <dialog> devuelve solo el foco adonde estaba
       cuando se elige seguir. */
    const requestCloseCreatePlan = async () => {
      if (creatingPlan.value) return;
      discardSummary.value = draftSummary();
      if (!discardSummary.value) {
        closeCreatePlan();
        return;
      }
      await nextTick();
      discardDialog.value.showModal();
    };

    const discardDraft = () => {
      discardDialog.value.close();
      closeCreatePlan();
    };

    const closeCreatePlan = async () => {
      showCreatePlan.value = false;
      forgetPlanDraft();
      attempt = null;
      createFailure.value = null;
      draftNotes.value = [];
      planStep.value = 1;
      draftPlaces.value = [];
      draftStatus.value = '';
      planDate.value = '';
      planStartTime.value = '10:00';
      planTransportMode.value = 'WALK';
      draftError.value = '';
      // El wizard se desmonta con el foco adentro: vuelve al boton que lo abrio.
      await nextTick();
      const opener = openedFromDetail && createFromDetailButton.value;
      (opener || createPlanButton.value)?.focus();
    };

    /* Al cambiar de paso el boton apretado se desmonta: el foco pasa al paso nuevo. Va con
       preventScroll porque los tres pasos estan en fila dentro de un overflow hidden, y el
       scroll automatico hasta uno que todavia se esta deslizando descuadra la fila. */
    const focusPlanStep = async () => {
      await nextTick();
      planSteps.value?.children[planStep.value - 1]?.focus({ preventScroll: true });
    };

    /* En celular los lugares están en la otra pestaña: se va a elegir varios seguidos y se vuelve
       cuando la persona quiere, al paso donde estaba. */
    const goToPlaces = async () => {
      showTab('tab-places');
      await nextTick();
      placesTitle.value.focus({ preventScroll: true });
    };

    const backToPlan = () => {
      showTab('tab-plans');
      focusPlanStep();
    };

    /* [APL] Panel de detalle: agregar a plan inline, sin modal (AC-03). Los planes propios se
       piden una sola vez al montar. Se listan TODOS, aunque el plan ya contenga el lugar (T7):
       filtrarlo afuera escondia el picker entero para ese lugar, y tras un alta tambien se
       desmontaba el mensaje de exito. El plan contenedor queda deshabilitado y marcado; el
       backend no rechaza duplicados (no hay 409), asi que la UI es la unica guarda. */
    const planOptions = ref([]);
    const planPickId = ref('');
    const planBusy = ref(false);
    const planMessage = ref('');
    const planError = ref(false);

    const loadPlanOptions = async () => {
      const response = await apiFetch('/api/plans');
      const plans = await response.json();
      // Un payload no-array no debe romper el picker: se trata como "sin planes".
      planOptions.value = Array.isArray(plans) ? plans : [];
    };

    const availablePlans = computed(() => planOptions.value);

    const planContainsPlace = (plan) => {
      const place = selectedPlace.value;
      return (
        !!place &&
        (plan.planPlaces || []).some(entry => String(entry.placeId) === String(place.id))
      );
    };

    const firstAddablePlan = (plans) =>
      plans.find(plan => !planContainsPlace(plan))?.id || '';

    watch(selectedPlace, () => {
      planPickId.value = firstAddablePlan(availablePlans.value);
      planMessage.value = '';
      planError.value = false;
    });

    // Tras una alta el plan sigue listado pero ya contiene el lugar: si el select quedó
    // apuntando a él, vuelve al primero todavía agregable.
    watch(availablePlans, (plans) => {
      const current = plans.find(plan => plan.id === planPickId.value);
      if (!current || planContainsPlace(current)) {
        planPickId.value = firstAddablePlan(plans);
      }
    });

    const addSelectedToPlan = async () => {
      const plan = availablePlans.value.find(candidate => candidate.id === planPickId.value);
      if (planBusy.value || !plan || planContainsPlace(plan)) return;
      planBusy.value = true;
      planMessage.value = '';
      planError.value = false;
      try {
        await apiFetch('/api/plans/' + plan.id + '/places?placeId=' + selectedPlace.value.id,
          { method: 'POST' });
        await loadPlanOptions();
        planMessage.value = 'Agregado a ' + plan.name + '.';
      } catch (error) {
        planError.value = true;
        planMessage.value = error.status === 409
          ? 'El lugar ya está en el plan.'
          : failure(error, 'No se pudo agregar el lugar al plan. Intentá de nuevo.');
      } finally {
        planBusy.value = false;
      }
    };

    /* [MARK] Guardar/quitar desde el sidebar. Igual que el toggle server-rendered: el estado se
       pinta antes de la respuesta, el boton queda bloqueado mientras vuela y un fallo lo revierte
       y muestra el aviso de la vista. Quitar no pregunta: el aviso ofrece "Deshacer". */
    const toggleBookmark = async (plan) => {
      if (plan.bookmarking) return;

      const removing = plan.bookmarked === true;
      const trigger = document.activeElement;
      const previous = removing;
      plan.bookmarked = !removing;
      plan.bookmarking = true;
      setError('');

      try {
        const response = await apiFetch('/api/plans/' + plan.id + '/bookmarks', {
          method: removing ? 'DELETE' : 'POST'
        });
        if (response.status !== 204) throw new Error('Unexpected status ' + response.status);
        if (removing) {
          window.planitToast('Plan quitado de Guardados.', {
            label: 'Deshacer',
            run: () => { if (!plan.bookmarked) toggleBookmark(plan); },
            onClose: () => trigger?.focus?.()
          });
        }
      } catch (error) {
        plan.bookmarked = previous;
        setError(error.status === 404
          ? 'No se pudo guardar: el plan ya no está disponible.'
          : failure(error, 'No se pudo actualizar Guardados. Intentá de nuevo.'));
        if (error.status === 401) {
          window.setTimeout(() => window.location.assign('/auth/login'), 1200);
        }
      } finally {
        plan.bookmarking = false;
      }
    };

    /* Escape cierra la capa de arriba: diálogos, wizard o detalle de lugar. El menú de navegación
       se cierra solo y corta el evento. */
    document.addEventListener('keydown', (event) => {
      if (event.key !== 'Escape' || event.repeat || event.defaultPrevented) return;
      if (discardDialog.value?.open || document.querySelector('dialog[open]')) return;
      const { target } = event;
      if (showCreatePlan.value && !plansCovered.value && (target === document.body || planPanel.value?.contains(target))) {
        if (target.matches('input, select, textarea')) return;
        // Sin esto, el mismo Escape que abre el diálogo también lo cierra.
        event.preventDefault();
        requestCloseCreatePlan();
        return;
      }
      if (selectedPlace.value) {
        if (target.matches('input, select, textarea')) return;
        event.preventDefault();
        closeDetails();
      }
    });

    // Irse no pierde el borrador, que espera en la pestaña: el navegador pregunta solo si no se pudo guardar.
    window.addEventListener('beforeunload', (event) => {
      if (showCreatePlan.value && !planCreated && !draftKept && draftSummary()) event.preventDefault();
    });

    // El navegador puede devolver esta página tal como quedó, con un plan que ya se creó o se descartó.
    window.addEventListener('pageshow', ({ persisted }) => {
      if (persisted && showCreatePlan.value && (planCreated || draftKept)) window.location.reload();
    });

    const stopsTotal = computed(() =>
      draftPlaces.value.length + (draftPlaces.value.length === 1 ? ' parada' : ' paradas'));

    /* En qué paradas del borrador está cada lugar: puede ser más de una. */
    const stopNumbers = computed(() => {
      const numbers = new Map();
      draftPlaces.value.forEach(({ place }, index) => {
        numbers.set(place.id, [...(numbers.get(place.id) || []), index + 1]);
      });
      return numbers;
    });

    const stopsOf = (place) => stopNumbers.value.get(place.id) || [];

    /** "la parada 2" o "las paradas 2 y 5". */
    const stopsLabel = (place) => {
      const stops = stopsOf(place);
      return (stops.length === 1 ? 'la parada ' : 'las paradas ') +
        new Intl.ListFormat('es').format(stops.map(String));
    };

    // The same place may be added repeatedly, so rows are keyed by their own counter.
    const pushStop = (place) => {
      draftPlaces.value.push({
        key: nextDraftKey++,
        place,
        description: '',
        transportModeToNext: '',
        travelMinutesToNext: ''
      });
      draftStatus.value = place.name + ' se agregó al plan: es la parada ' + draftPlaces.value.length + '.';
    };

    /* [T10] El "+" de las tarjetas (listener add-to-plan) y el detalle con el wizard abierto agregan
       al plan EN PROCESO. Un lugar que ya está se pregunta; el segundo toque de un doble toque no
       cuenta, ni como parada ni como pregunta. */
    const addToDraft = async (place) => {
      if (creatingPlan.value) return;
      const at = performance.now();
      const doubled = lastTap?.id === place.id && at - lastTap.at < DOUBLE_TAP_MS;
      lastTap = { id: place.id, at };
      if (doubled) return;
      if (!stopsOf(place).length) {
        pushStop(place);
        return;
      }
      repeatPlace.value = place;
      await nextTick();
      repeatDialog.value.showModal();
    };

    const repeatStop = () => {
      // El segundo toque puede caer justo sobre este botón, que recién aparece.
      if (performance.now() - lastTap.at < DOUBLE_TAP_MS) return;
      const place = repeatPlace.value;
      repeatPlace.value = null;
      repeatDialog.value.close();
      if (place) pushStop(place);
    };

    const removeDraft = (index) => {
      draftPlaces.value.splice(index, 1);
      // Vacío: si el mismo lugar vuelve a la misma parada, el aviso cambia y se anuncia.
      draftStatus.value = '';
      lastTap = null;
      focusPlanStep();
    };

    /* Mover la fila en el DOM le saca el foco al boton: se lo devuelve para poder apretar
       "arriba" varias veces seguidas. En la punta ese boton queda deshabilitado y el foco pasa
       a la flecha contraria. */
    const moveDraft = async (index, offset, event) => {
      const target = index + offset;
      if (target < 0 || target >= draftPlaces.value.length) return;
      const [item] = draftPlaces.value.splice(index, 1);
      draftPlaces.value.splice(target, 0, item);
      const button = event?.currentTarget;
      await nextTick();
      if (!button?.isConnected) return;
      const next = button.disabled ? button.parentElement.querySelector('button:enabled') : button;
      next?.focus();
    };

    /* Preview del horario: lo calcula lib/plan-schedule.js, que espeja la calculadora del
       servidor. El horario que se guarda lo deriva el servidor igual, con estos mismos datos.
       Sin hora de inicio (es opcional) no hay horario, y viene vacío. */
    const schedule = computed(() => scheduleStops({
      planDate: planDate.value,
      startTime: planStartTime.value,
      mode: planTransportMode.value,
      stops: draftPlaces.value
    }));

    /* Las paradas del borrador con su tramo del horario, o `slot: null` si no hay horario: la
       lista, lo que se envía y el mapa salen de acá, así ninguna parada depende de la hora. */
    const draftStops = computed(() => draftPlaces.value.map((item, index, items) => {
      const next = items[index + 1];
      const mode = item.transportModeToNext || planTransportMode.value;
      return {
        item,
        slot: schedule.value[index] ?? null,
        minutes: effectiveMinutes(item),
        legMinutes: next ? travelMinutes(item, next, mode) : null
      };
    }));

    const shortDate = (isoDate) => isoDate.slice(8, 10) + '/' + isoDate.slice(5, 7);

    /* Las paradas agrupadas por la jornada que les tocó; sin horario van todas juntas. El último
       tramo de cada día se omite: cruza a la jornada siguiente, no es un traslado del
       itinerario. */
    const dayGroups = computed(() => {
      const groups = [];
      const dayOf = (stop) => stop?.slot?.dayIndex ?? 0;
      draftStops.value.forEach((stop, index) => {
        const { item, slot, minutes, legMinutes } = stop;
        const dayIndex = dayOf(stop);
        const next = draftStops.value[index + 1];
        let group = groups[groups.length - 1];
        if (!group || group.dayIndex !== dayIndex) {
          group = {
            dayIndex,
            label: slot ? 'Día ' + (dayIndex + 1) + ' · ' + shortDate(slot.date) : '',
            stops: []
          };
          groups.push(group);
        }
        group.stops.push({
          key: item.key,
          index,
          item,
          order: index + 1,
          timeRange: slot
            ? formatClock(slot.startMinutes) + ' – ' + formatClock(slot.endMinutes)
            : NO_SCHEDULE,
          duration: formatDuration(minutes),
          leg: next && dayOf(next) === dayIndex ? { minutes: legMinutes } : null
        });
      });
      return groups;
    });

    // Sin horario no se sabe cuántos días lleva: queda en 0 y el resumen no los nombra.
    const dayCount = computed(() => (schedule.value.length ? dayGroups.value.length : 0));

    const totalDuration = computed(() =>
      formatDuration(draftPlaces.value.reduce((total, item) => total + effectiveMinutes(item), 0)));

    /* En una pantalla baja lo que se abre queda debajo del borde: el paso se corre hasta ahí, o
       hasta el campo a corregir. Sin scrollIntoView, que también descuadra la fila de pasos. */
    const onAdvancedToggle = ({ target }) => {
      checkMoreBelow();
      if (!target.open) return;
      const step = target.parentElement;
      const goal = target.querySelector('div:has(> select:focus)') || target;
      step.scrollTop += goal.getBoundingClientRect().top - step.getBoundingClientRect().top;
    };

    const nextPlanStep = () => {
      // Un campo inválido se marca en su paso: desde el último, el navegador corta el envío sin
      // poder mostrar cuál es.
      const fields = planSteps.value.children[planStep.value - 1]
        .querySelectorAll('input, select, textarea');
      if (![...fields].every(field => field.reportValidity())) return;
      if (planStep.value === 2 && draftPlaces.value.length === 0) return;
      planStep.value = Math.min(3, planStep.value + 1);
      draftNotes.value = [];
      focusPlanStep();
    };

    const previousPlanStep = () => {
      planStep.value = Math.max(1, planStep.value - 1);
      createFailure.value = null;
      draftNotes.value = [];
      focusPlanStep();
    };

    const openCreatedPlan = (url) => {
      planCreated = true;
      forgetPlanDraft();
      // "Atrás" desde el plan vuelve a Explorar, no a un formulario vacío.
      removeFromUrl('create');
      window.location.assign(url);
    };

    /* Dice por qué no se creó, al lado del botón. Lo cargado sigue en el wizard. */
    const explainFailure = (cause) => {
      console.error(cause);
      if (cause.status === 401) {
        createFailure.value = {
          text: 'No se creó el plan: tu sesión venció. Iniciá sesión de nuevo' +
            (draftKept ? ' y seguí: lo que cargaste te espera.' : '.')
        };
        return;
      }
      const why = cause.status === 0
        ? ': no hay conexión'
        : cause.name === 'TimeoutError' ? ': la respuesta no llega' : '';
      createFailure.value = {
        text: 'No pudimos crear el plan' + why + '. Lo que cargaste sigue acá.',
        retry: true
      };
    };

    /* El servidor contestó que hay algo para corregir: no se creó nada. */
    const showRejection = async ({ field, message }) => {
      draftError.value = message;
      if (field === 'places') {
        await loadPlaces();
        refreshDraftStops();
        planStep.value = 2;
        focusPlanStep();
        return;
      }
      await showInvalidField(field);
    };

    const createPlan = async () => {
      const body = new URLSearchParams(new FormData(planForm.value));
      body.delete('_csrf');
      const sent = body.toString();
      const firstTry = attempt === null;
      attempt ??= { id: newDraftId(), sent };
      body.set('draftId', attempt.id);
      creatingPlan.value = true;
      createFailure.value = null;
      draftError.value = '';
      draftNotes.value = [];
      keepDraft();
      const button = document.activeElement;
      let answer = null;
      try {
        const signal = AbortSignal.timeout?.(CREATE_TIMEOUT_MS);
        const response = await apiFetch('/api/plans', { method: 'POST', body, signal });
        answer = await response.json();
      } catch (cause) {
        // Con la sesión vencida no llegó a crearse nada; sin respuesta, no se sabe.
        if (firstTry && cause.status === 401) attempt = null;
        explainFailure(cause);
      }
      if (answer?.url && (!answer.repeated || attempt.sent === sent)) {
        openCreatedPlan(answer.url);
        return;
      }
      creatingPlan.value = false;
      if (answer?.url) {
        createFailure.value = {
          text: 'El plan ya se había creado en el intento anterior, sin lo que cambiaste después.',
          url: answer.url
        };
      } else if (answer) {
        if (firstTry) attempt = null;
        await showRejection(answer);
      }
      keepDraft();
      await nextTick();
      // Mientras estuvo deshabilitado, el botón perdió el foco.
      if (document.activeElement === document.body) button?.focus({ preventScroll: true });
    };

    const onPlanSubmit = () => {
      if (planStep.value < 3) nextPlanStep();
      else if (draftPlaces.value.length && !creatingPlan.value) createPlan();
    };

    const closeDetails = async () => {
      const place = selectedPlace.value;
      selectedPlace.value = null;
      if (map) map.closePopup();
      const trigger = detailTrigger;
      detailTrigger = null;
      await nextTick();
      // Los pines se redibujan con cada filtro: si el que abrió el panel ya no está, vale el nuevo.
      const target = trigger?.isConnected ? trigger : markersByPlaceId.get(place?.id)?.getElement();
      target?.focus({ preventScroll: true });
    };

    /* Leaflet parses a String popup as HTML, and the place name comes from the admin ABM
       and the OSM importer, neither of which sanitizes it: build the nodes instead. */
    const popupContent = (place) => el('div', {}, [
      el('strong', { text: place.name }),
      el('br'),
      categoryLabel(place.category),
      // [MAPS] Como llegar desde el popup del marcador, como en explore: usa la
      // direccion de texto (no la coordenada) para no mandar a otra calle, con el
      // nombre delante para desambiguar.
      el('br'),
      directionsLink(place, { class: 'link link--alone mt-1 inline-block py-1 font-medium' }),
      // [PSHARE-004] Ver ficha: desde el popup del mapa se llega a la pagina compartible
      // /places/{id} del lugar, sin salir del listado (el href es relativo a la raiz).
      el('br'),
      el('a', {
        href: '/places/' + place.id,
        text: 'Ver ficha',
        class: 'link link--alone inline-block py-1 font-medium'
      })
    ]);

    const updateMarkers = () => {
      if (!map) return;
      markers.forEach(m => map.removeLayer(m));
      markers = [];
      markersByPlaceId.clear();

      filteredPlaces.value.forEach(place => {
        if (place.latitude && place.longitude) {
          const color = categoryColor(place.category);

          // El icono usa stroke="currentColor", así que este color:white es lo que
          // lo pinta de blanco sobre el fondo de categoría. Antes venía hardcodeado
          // dentro de cada SVG.
          // data-category es el hook estable del E2E (AC-09): el color sigue pintando
          // el pin, pero el test no se ata a su hex.
          const badge = el('div', {
            dataset: { category: place.category },
            style: 'background-color:' + color + '; color:#fff; width:32px; height:32px; border-radius:50%; border:3px solid #fff; box-shadow:0 2px 6px rgba(0,0,0,0.3); display:flex; align-items:center; justify-content:center;'
          }, [categoryIconNode(place.category, 16)]);

          const marker = buildMarker(place, { badge, className: 'custom-marker', size: 32, popupAnchor: [0, -16] }).addTo(map);

          // Leaflet le da foco de teclado y role="button", pero un divIcon no trae nombre.
          marker.getElement()?.setAttribute('aria-label', place.name + ', ' + categoryLabel(place.category));
          marker.bindPopup(popupContent(place), { autoPan: false });
          marker.on('click', () => {
            openDetails(place, marker.getElement());
          });
          // Leaflet abre el popup con Enter pero no lo cuenta como un clic.
          marker.on('keypress', ({ originalEvent }) => {
            if (originalEvent.key === 'Enter') openDetails(place, marker.getElement());
          });
          markers.push(marker);
          markersByPlaceId.set(place.id, marker);
        }
      });
    };

    /* [ITI] Borrador sobre el mapa (AC-13): al agregar lugares al wizard se dibujan
       marcadores numerados y una polyline punteada en el orden del itinerario, sin
       fitBounds (la vista la elige quien mira el mapa). Los popups se construyen con
       nodos: el nombre viene del ABM/importador, sin sanitizar (guide-js R7). El badge
       NO lleva data-category: el conteo E2E de lugares sigue atado solo a los pines. */
    const draftPopupContent = ({ item, slot, minutes, legMinutes }, index) => el('div', {}, [
      el('strong', { text: (index + 1) + '. ' + item.place.name }),
      el('br'),
      slot ? 'Llegada ' + formatClock(slot.startMinutes) : NO_SCHEDULE,
      el('br'),
      'Permanencia ' + formatDuration(minutes),
      legMinutes === null ? null : el('br'),
      legMinutes === null ? null : 'Traslado ' + legMinutes + ' min'
    ]);

    const drawDraftOverlay = () => {
      if (!map) return;
      draftMarkers.forEach(m => map.removeLayer(m));
      draftMarkers = [];
      if (draftRouteLine) {
        map.removeLayer(draftRouteLine);
        draftRouteLine = null;
      }

      const coordinates = [];
      draftStops.value.forEach((stop, index) => {
        const { place } = stop.item;
        if (!place.latitude || !place.longitude) return;
        coordinates.push([place.latitude, place.longitude]);

        const badge = el('div', {
          class: 'draft-step',
          dataset: { draftStep: String(index + 1) },
          'aria-hidden': 'true'
        }, [String(index + 1)]);
        const marker = buildMarker(place, {
          badge,
          className: 'draft-marker',
          size: 32,
          popupAnchor: [0, -16]
        }).addTo(map);
        // Los pines de categoria se redibujan con cada filtro y quedaban encima del numero.
        marker.setZIndexOffset(1000);
        marker.getElement()?.setAttribute('aria-label', 'Parada ' + (index + 1) + ': ' + place.name);
        marker.bindPopup(draftPopupContent(stop, index), { autoPan: false });
        draftMarkers.push(marker);
      });

      if (coordinates.length > 1) {
        // Misma polyline punteada que la vista publica del plan (plans-public.js).
        draftRouteLine = L.polyline(coordinates, {
          color: routeColor(),
          weight: 3,
          opacity: 0.8,
          dashArray: '6, 6'
        }).addTo(map);
      }
    };

    // Listen for add-to-plan events from the external JavaScript module
    document.addEventListener('add-to-plan', (event) => {
      const place = event.detail;

      if (showCreatePlan.value) {
        addToDraft(place);
      }
    });

    // The add-to-plan module has no error surface of its own: it reports here.
    document.addEventListener('plan-error', (event) => {
      setError(event.detail.message);
    });

    const loadPlaces = async () => {
      try {
        const response = await apiFetch('/api/places');
        places.value = await response.json();
        placesStatus.value = 'ready';
      } catch (error) {
        placesStatus.value = 'failed';
        setError(failure(error, 'No se pudieron cargar los lugares. Recargá la página.'));
      }
      const cats = new Set(places.value.map(p => p.category));
      categories.value = Array.from(cats).sort((a, b) =>
        categoryLabel(a).localeCompare(categoryLabel(b), 'es'));
    };

    // [PPV] Feed real de /explore: planes públicos próximos desde la API. Un fallo deja la
    // lista vacía con su aviso en el panel, nunca rompe el mapa.
    const loadPublicPlans = async () => {
      try {
        const publicResponse = await apiFetch('/api/plans/public');
        publicPlans.value = await publicResponse.json();
        plansStatus.value = 'ready';
      } catch (error) {
        plansStatus.value = 'failed';
        console.error('Error fetching public plans:', error);
      }
    };

    const initMap = async () => {
      // The vendored Tailwind compiler runs deferred, so this can execute before any
      // stylesheet exists: L.map() inside that 1280x0 box bakes an offset center which
      // invalidateSize({ pan: false }) then preserves, leaving the opening view shifted
      // and the markers outside the window. Wait for the layout to settle first.
      const mapContainer = document.getElementById('map');
      const layoutDeadline = performance.now() + 2000;
      while (!mapContainer.clientHeight && performance.now() < layoutDeadline) {
        await new Promise((resolve) => requestAnimationFrame(resolve));
      }

      // Initialize map centered on Buenos Aires
      map = L.map('map', {
        center: [-34.6037, -58.3816],
        zoom: 13,
        zoomControl: false
      });
      L.control.zoom({ position: 'bottomright' }).addTo(map);
      // Plans aside overlays the left edge: center on the uncovered area. En mobile es un
      // bottom-sheet a todo el ancho (no tapa un costado), asi que no hay costado que
      // centrar: solo corre el mapa en escritorio. [MOBILE]
      if (window.innerWidth >= 768) {
          map.panBy([-overlayWidth('plans-aside') / 2, 0], { animate: false });
      }

      mapResizeObserver = new ResizeObserver(() => {
        map.invalidateSize({ pan: false });
      });
      mapResizeObserver.observe(map.getContainer());
      requestAnimationFrame(() => map.invalidateSize({ pan: false }));

      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
      }).addTo(map);

      // Los lugares pueden haber llegado antes que el mapa.
      updateMarkers();
      drawDraftOverlay();
    };

    onMounted(async () => {
      // Los tres pedidos salen juntos: ninguno necesita la respuesta de otro.
      const placesLoaded = loadPlaces();
      loadPublicPlans();
      // [APL] Planes propios para el picker del panel de detalle. El gate de visibilidad
      // es isLogged (server-side), no este fetch: sin sesión o sin planes la lista queda
      // vacía y el panel ofrece crear el primer plan; un fallo la deja igual.
      loadPlanOptions().catch(error => console.error('Error fetching plan options:', error));

      await nextTick();
      const kept = isLogged && !rejectedDraft ? loadPlanDraft(accountId) : null;
      if (rejectedDraft) await reopenRejectedDraft();
      else if (kept) await recoverDraft(kept);
      else if (isLogged && createRequested()) openRequestedCreatePlan();

      await Promise.all([placesLoaded, initMap()]);
      refreshDraftStops();
      openLinkedPlace();
    });

    watch([draftPlaces, planStep, planDate, planStartTime, planTransportMode], keepDraft,
      { deep: true, flush: 'post' });
    watch([draftPlaces, planStep], checkMoreBelow, { deep: true, flush: 'post' });

    watch(filteredPlaces, () => {
      updateMarkers();
    });

    // [ITI] El overlay sigue al borrador: draftStops se recalcula con cada cambio de
    // paradas, fecha, hora de inicio, modo o minutos fijos, así que un solo watch
    // cubre los cinco (y repinta los horarios de los popups al arrancar el día más tarde).
    watch(draftStops, () => {
      drawDraftOverlay();
    });

    return {
      isLogged,
      places,
      placesStatus,
      publicPlans,
      plansStatus,
      error,
      selectedPlace,
      detailTitle,
      selectedCategory,
      searchQuery,
      searchInput,
      hasActiveFilters,
      categories,
      filteredPlaces,
      categoryLabel,
      categoryColor,
      categoryIcon,
      lucideIcon,
      websiteHref,
      websiteLabel,
      telHref,
      directionsUrl,
      readableHours,
      clearFilters,
      applyFilters,
      focusPlace,
      selectPlace,
      closeDetails,
      plansQuery,
      filteredPlans,
      toggleBookmark,
      showCreatePlan,
      planNameInput,
      planPanel,
      placesTitle,
      draftError,
      draftNotes,
      createFailure,
      CREATE_PATH,
      keepDraft,
      moreBelow,
      checkMoreBelow,
      mapNotice,
      goToPlaces,
      backToPlan,
      planForm,
      creatingPlan,
      planSteps,
      createPlanButton,
      createFromDetailButton,
      discardDialog,
      discardSummary,
      onImageError,
      openCreatePlan,
      requestCloseCreatePlan,
      discardDraft,
      planStep,
      draftPlaces,
      planDate,
      planStartTime,
      planTransportMode,
      transportLabels: TRANSPORT_LABELS,
      dayGroups,
      dayCount,
      totalDuration,
      stopsTotal,
      stopsOf,
      stopsLabel,
      draftStatus,
      plansCovered,
      repeatDialog,
      repeatPlace,
      repeatStop,
      addToDraft,
      removeDraft,
      moveDraft,
      onAdvancedToggle,
      nextPlanStep,
      previousPlanStep,
      onPlanSubmit,
      availablePlans,
      planContainsPlace,
      planPickId,
      planBusy,
      planMessage,
      planError,
      addSelectedToPlan
    };
  }
}).mount('#explore-app');
