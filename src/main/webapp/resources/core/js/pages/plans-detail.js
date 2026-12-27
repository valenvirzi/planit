/**
 * The plan detail view: map, itinerary and catalogue, extracted from
 * WEB-INF/templates/pages/plans/detail.html (docs/guide-js.md R4).
 *
 * The page hands this module four values through `window.PLAN_DETAIL_SEED` (see the
 * bootstrap script in the template): a module cannot read Thymeleaf, and the two lists are
 * object graphs that a data-* attribute cannot carry without a serializer.
 */
import { ApiError, apiFetch, signInUrl } from '../lib/api.js';
import { categoryColor } from '../lib/category-colors.js';
import { categoryLabel } from '../lib/category-labels.js';
import { initBudgetDescription } from '../lib/plan-budget.js';
import { el } from '../lib/dom.js';
import { keepDrafts, takeDrafts } from '../lib/kept-drafts.js';
import { keepForm } from '../lib/kept-form.js';
import { letOneFingerScroll } from '../lib/map-gestures.js';
import { normalizeName } from '../lib/map-picker.js';
import {
    LEG_MODE_LABELS,
    MAX_VISIT_MINUTES,
    MIN_VISIT_MINUTES,
    effectiveMinutes,
    formatClock,
    formatDate,
    formatDuration,
    formatKm,
    itineraryHeadline as headlineOf,
    legBetween,
    roadDistanceKm,
    scheduleConflicts,
    scheduleStops
} from '../lib/plan-schedule.js';
import {
    MAP_FRAME,
    MAP_POPUP,
    buildMarker,
    categoryIconHtml,
    categoryIconNode,
    directionsLink,
    directionsUrl,
    stopName
} from '../lib/places-map.js';
import { markPrintOverlaps, renderPrintSheet } from '../lib/print-sheet.js';
import { usePrivateShare } from '../lib/private-share.js';
import { initReadMore } from '../lib/read-more.js';
import { ErrorText, SaveFailure } from '../lib/save-failure.js';

const { createApp, ref, computed, onMounted, nextTick, watch } = Vue;
const seed = window.PLAN_DETAIL_SEED || {};
// Esta página: después de un formulario rechazado la barra del navegador dice otra URL.
const planUrl = seed.planUrl || window.location.pathname;
const nameUrl = seed.nameUrl || '';
// La cuenta que tiene la página abierta: lo que se recupera es solo de ella.
const viewerId = seed.viewerId || '';
const itineraryUrl = seed.itineraryUrl || '';
const catalogUrl = seed.catalogUrl || '';
// [REO] Los cuatro valores del planificador (29-REO D-3): el preview del horario durante el
// drag los usa en el espejo `scheduleStops`. Sin hora de inicio no hay cadena que derivar,
// y `autoSchedule` apagado manda el mismo mensaje que en el servidor: no se recalcula nada.
const eventTime = seed.eventTime || '';
const dayEndTime = seed.dayEndTime || '';
const transportMode = seed.transportMode || '';
const autoScheduleOn = seed.autoSchedule !== false;
const estimatedPrices = seed.estimatedPrices || {};
const budgetEstimated = seed.budgetEstimated === true;
const budgetMaximum = seed.budgetMaximum == null ? null : Number(seed.budgetMaximum);
// [SURPRISE] Cuantas personas se estimaron: los precios son por persona y la vista los
// multiplica por este valor (null = no se indico, se muestra el precio por persona solo).
const budgetPeople = Number(seed.budgetPeople) || null;
const canReorderStops = seed.editable === true;

// [SURPRISE] Costo por persona de cada tramo de traslado, el espejo de PlaceCostEstimator:
// a pie y en bici no se gasta; colectivo y auto, si. El modo viaja como string en el seed y
// en las entradas de la API.
const TRAVEL_COSTS = { WALK: 0, BIKE: 0, BUS: 750, CAR: 2000 };
const travelCostOf = (mode) => TRAVEL_COSTS[mode] || 0;

// El ícono de cada modo en el tramo entre dos paradas.
const LEG_ICONS = { WALK: 'footprints', BIKE: 'bike', BUS: 'bus', CAR: 'car' };

/** An itinerary entry and a catalogue place arrive in different shapes; both end here. */
const parsePlace = (p) => {
    if (!p) return null;
    const target = p.place ? p.place : p;
    const category = target.category || 'DEFAULT';
    const estimatedCost = Number(
        p.estimatedCost ?? target.estimatedCost ?? estimatedPrices[category] ?? estimatedPrices.DEFAULT ?? 2500
    );
    return {
        entryId: p.entryId || null,
        // De qué parada es lo escrito: no cambia aunque quitarla y deshacerlo le dé otro entryId.
        stopKey: p.entryId || null,
        description: p.description,
        visitDate: p.visitDate,
        visitTime: p.visitTime,
        // [SCH] El detalle dibuja el rango con la duración y marca con el pin lo que el usuario
        // fijó a mano. El catálogo (/api/places) manda un Place y no trae ninguno de los tres:
        // quedan neutros para que una parada del catálogo no herede un horario que no tiene.
        durationMinutes: p.durationMinutes ?? null,
        transportModeToNext: p.transportModeToNext || '',
        travelMinutesToNext: p.travelMinutesToNext ?? null,
        timePinned: p.timePinned === true,
        estimatedCost,
        placeDescription: p.placeDescription ?? target.description,
        id: target.id || p.placeId,
        name: target.name || 'Sin nombre',
        category,
        // [MAPS] La direccion viaja en el modelo para armar el "Como llegar" de la ficha,
        // el popup y la lista del itinerario (el link usa el texto, para
        // que Google Maps abra la ficha del lugar).
        address: target.address,
        imageUrl: target.imageUrl || '',
        // Sin fecha el plan no guarda la duración de cada parada: vale la típica del lugar.
        defaultDurationMinutes: target.defaultDurationMinutes ?? null,
        latitude: target.latitude ?? target.lat,
        longitude: target.longitude ?? target.lng
    };
};

/** Los importes van sin centavos: son una estimación. */
const money = (value) => Number(value || 0).toLocaleString('es-AR', { maximumFractionDigits: 0 });

/* Precio visible al usuario: los lugares gratuitos dicen "Gratis" y el resto viaja con el
   simbolo. Cuando se indico gente, multiplica: "$12.000 × 2"; lo gratis, no. El buscador de
   lugares y las paradas del itinerario usan la misma etiqueta. */
const costLabel = (value) => {
    const cost = Number(value) || 0;
    if (cost === 0) return 'Gratis';
    return '$' + money(cost) + (budgetPeople > 1 ? ' × ' + budgetPeople : '');
};

const hasCoordinates = (place) => place.latitude != null && place.longitude != null;

/* Sin paradas se ve la ciudad, no el catálogo: un lugar cargado lejos no tiene que alejar el mapa de
   nadie. */
const CITY_CENTER = [-34.59, -58.40];
const CITY_ZOOM = 12;

/* Dos paradas a menos de media cuadra quedan una arriba de la otra por más que se acerque el
   mapa: se dibujan lado a lado, de oeste a este, separadas por el ancho de un pin. */
const SAME_SPOT_METERS = 40;
const PIN_STEP = 34;

/** Cuántos píxeles se corre cada pin para que dos paradas en el mismo punto se vean las dos. */
const pinShifts = (places) => {
    const spots = [];
    places.forEach((place, index) => {
        const point = L.latLng(place.latitude, place.longitude);
        const stop = { index, point };
        const spot = spots.find(([first]) => first.point.distanceTo(point) < SAME_SPOT_METERS);
        if (spot) spot.push(stop); else spots.push([stop]);
    });
    const shifts = [];
    spots.forEach((spot) => {
        spot.sort((a, b) => a.point.lng - b.point.lng)
            .forEach(({ index }, slot) => { shifts[index] = (slot - (spot.length - 1) / 2) * PIN_STEP; });
    });
    return shifts;
};

/** El trazo del recorrido usa el azul de la marca, leido del token como los de categoria. */
const routeColor = () =>
    getComputedStyle(document.documentElement).getPropertyValue('--primary').trim();

createApp({
    setup() {
        const allPlaces = ref((seed.allPlaces || []).map(parsePlace).filter(p => p && p.id));
        const planPlaces = ref((seed.itineraryPlaces || [])
            .map((entry, index) => parsePlace({
                ...entry,
                travelMinutesToNext: seed.travelMinutes?.[index],
                placeDescription: seed.placeDescriptions?.[index]
            }))
            .filter(p => p && p.id));
        // [SCH] Fecha de la jornada inicial: una parada que cae en ella no repite la fecha en la
        // lista, y las que se corren a otro día sí la muestran.
        const planDate = ref(seed.planDate || '');

        // La parada abierta en la ficha. Se lee de la lista, así las dos muestran siempre lo mismo.
        const selectedId = ref(null);
        const selectedStop = computed(() =>
            displayStops.value.find((stop) => stop.item.entryId === selectedId.value) || null);
        const requestError = ref('');
        const requestNotice = ref('');
        const itineraryNotice = ref('');
        // Cuántos cambios faltan guardar, contando el que está viajando; ver save().
        const pendingSaves = ref(0);
        const saving = computed(() => pendingSaves.value > 0);
        const placeDialog = ref(null);
        // [STD] La configuración del plan y los miembros baneados son cards centradas: se abren
        // desde la cabecera y desde Participantes, sin navegar ni sumar scroll a la página.
        const configDialog = ref(null);
        /* Una pestaña por formulario. Con cambios sin guardar, pasar a otra o cerrar pregunta antes:
           cada Guardar manda solo lo suyo y recarga la página. `pendingConfig` es la pestaña a la
           que se quiere ir, o CLOSE_CONFIG. */
        const CONFIG_TABS = ['datos', 'presupuesto', 'roles'];
        const CLOSE_CONFIG = 'cerrar';
        const activeConfigTab = ref('datos');
        const pendingConfig = ref(null);
        const keepConfigButton = ref(null);
        // El formulario que el servidor rechazó llega con lo que se escribió como valor original.
        let configRejected = false;
        let configSent = false;
        let lastConfigField = null;
        const openConfig = () => configDialog.value.showModal();
        const configForm = () => document.querySelector('#config-' + activeConfigTab.value + ' form');
        /** Compara con lo que trajo la página: algo escrito y deshecho no es un cambio. */
        const configChanged = () => configForm() !== null && (configRejected
            || [...configForm().elements].some((field) => {
                if (field.type === 'checkbox') return field.checked !== field.defaultChecked;
                if (field.options) return !field.options[field.selectedIndex].defaultSelected;
                return field.validity.badInput || (field.name && field.value !== field.defaultValue);
            }));
        const onConfigFocus = ({ target }) => { if (target.form) lastConfigField = target; };
        const onConfigInput = () => { pendingConfig.value = null; };
        const onConfigSubmit = () => { configSent = true; };
        const focusConfigTab = async () => {
            await nextTick();
            document.getElementById('tab-config-' + activeConfigTab.value).focus();
        };
        const selectConfigTab = (tab) => {
            const leaving = tab !== activeConfigTab.value;
            pendingConfig.value = leaving && configChanged() ? tab : null;
            if (!pendingConfig.value) activeConfigTab.value = tab;
            focusConfigTab();
        };
        /* La X y Escape. preventDefault frena a los dos que cerrarían igual: el navegador y el
           listener de data-close-dialog de la plantilla. */
        const closeConfig = async (event) => {
            if (!configChanged()) {
                configDialog.value.close();
                return;
            }
            event.preventDefault();
            pendingConfig.value = CLOSE_CONFIG;
            await nextTick();
            keepConfigButton.value.focus({ preventScroll: true });
            keepConfigButton.value.scrollIntoView({ block: 'center' });
        };
        // Al segundo Escape seguido, o al volver atrás en Android, el navegador cierra sin preguntar.
        const onConfigClosed = (event) => {
            if (!configChanged()) {
                configRecovered.value = false;
                return;
            }
            openConfig();
            closeConfig(event);
        };
        const discardConfigChanges = () => {
            const next = pendingConfig.value;
            if (next === CLOSE_CONFIG && configRejected) {
                // Lo guardado no está en esta página: se pide de nuevo.
                configSent = true;
                window.location.assign(planUrl);
                return;
            }
            configForm().reset();
            configRejected = false;
            configRecovered.value = false;
            pendingConfig.value = null;
            if (next === CLOSE_CONFIG) configDialog.value.close();
            else selectConfigTab(next);
        };
        const keepConfigChanges = () => {
            const wasClosing = pendingConfig.value === CLOSE_CONFIG;
            pendingConfig.value = null;
            if (wasClosing && lastConfigField?.form === configForm()) lastConfigField.focus();
            else focusConfigTab();
        };
        /* Lo que se mandó a guardar con la sesión vencida vuelve a su pestaña, con la card abierta. El
           aviso flotante queda detrás del diálogo: por eso también se dice adentro. */
        const configRecovered = ref(false);
        const recoverConfig = () => CONFIG_TABS.forEach((tab) => {
            const form = document.querySelector('#config-' + tab + ' form');
            if (!form) return;
            form.dataset.keepOwner = viewerId;
            keepForm(form, {
                save: () => tab,
                restore: () => {
                    activeConfigTab.value = tab;
                    configRecovered.value = true;
                    openConfig();
                    focusConfigTab();
                }
            });
        });
        const onConfigTabKeydown = (event) => {
            const index = CONFIG_TABS.indexOf(activeConfigTab.value);
            const last = CONFIG_TABS.length - 1;
            const next = {
                ArrowRight: index === last ? 0 : index + 1,
                ArrowLeft: index === 0 ? last : index - 1,
                Home: 0,
                End: last
            }[event.key];
            if (next === undefined) return;
            event.preventDefault();
            selectConfigTab(CONFIG_TABS[next]);
        };
        /* Al hacer público el plan desde "Compartir" la página no se recarga: el chip de la ficha, el
           interruptor de la configuración (con defaultChecked, para que descartar cambios no lo
           deshaga) y lo que se pregunta al salir dicen lo nuevo. */
        const privateShare = usePrivateShare({
            startsPublic: seed.isPublic === true,
            publishUrl: seed.publishUrl || '',
            onPublished: () => {
                // La ficha y la hoja impresa.
                document.querySelectorAll('[data-plan-visibility]').forEach((label) => { label.textContent = 'Público'; });
                const visibility = configDialog.value.querySelector('[name="isPublic"]');
                visibility.defaultChecked = true;
                visibility.checked = true;
                const leaving = document.querySelector('[data-leave-public]');
                if (leaving) leaving.dataset.confirmMessage = leaving.dataset.leavePublic;
            }
        });
        const bannedDialog = ref(null);
        // [STD-009] bannedTrigger devuelve el foco al botón de Participantes al cerrar el diálogo.
        const bannedTrigger = ref(null);
        const openBanned = () => bannedDialog.value.showModal();
        // [STD] Participantes es una card resumen y Solicitudes, un botón de la cabecera: el contenido
        // completo se abre en una card centrada (la notificación de solicitudes abre la misma).
        const participantsDialog = ref(null);
        const openParticipants = () => participantsDialog.value.showModal();
        const requestsDialog = ref(null);
        const openRequests = () => requestsDialog.value.showModal();
        // [STD] 25-STD: los dos paneles plegables (invitar, agregar lugar) arrancan cerrados
        // para que la vista base no pinte formularios ni consuma scroll.
        const inviteOpen = ref(false);
        const addPlaceOpen = ref(false);
        const addPlaceToggle = ref(null);

        /* [SORPRENDME] Editar el título del plan sorpresa en el lugar. El h1 lo pinta el servidor:
           al guardar se actualiza ese mismo nodo, y un rechazo se avisa y deja el campo abierto
           para reintentar. */
        const planHeading = ref(null);
        const nameInput = ref(null);
        const renaming = ref(false);
        const nameDraft = ref('');
        const startRename = async () => {
            nameDraft.value = planHeading.value.textContent;
            renaming.value = true;
            await nextTick();
            nameInput.value.focus();
            nameInput.value.select();
        };
        const renameButton = ref(null);
        // El campo desaparece al cerrar: sin devolver el foco al lápiz, el teclado queda en el body.
        const cancelRename = async () => {
            renaming.value = false;
            await nextTick();
            renameButton.value.focus();
        };
        const saveName = () => {
            const name = nameDraft.value.trim();
            if (!name) return;
            save(async () => {
                if (name !== planHeading.value.textContent) {
                    await apiFetch(nameUrl + '?name=' + encodeURIComponent(name), { method: 'PUT' });
                    planHeading.value.textContent = name;
                    document.title = name;
                    // La configuración manda el nombre entero: con el viejo adentro, guardarla
                    // deshacía el cambio. La hoja impresa también lo repite.
                    // defaultValue: descartar los cambios vuelve al nombre recién guardado.
                    const nameField = configDialog.value.querySelector('[name="name"]');
                    nameField.defaultValue = name;
                    nameField.value = name;
                    const printTitle = document.querySelector('.print-sheet-title');
                    if (printTitle) printTitle.textContent = name;
                }
                // Si mientras tanto se escribió otro nombre, el campo sigue abierto con ese.
                if (renaming.value && nameDraft.value.trim() === name) await cancelRename();
            }, 'No se pudo cambiar el nombre.');
        };

        /* En celular la ficha queda varias pantallas arriba del recorrido, que es donde se hace
           la accion: sin esto un cambio rechazado no mostraba nada. En desktop ya esta a la vista
           y 'nearest' no mueve la pagina. Con un dialogo abierto el aviso se repite adentro. */
        const noticeBox = ref(null);
        const errorBox = ref(null);
        watch([requestError, requestNotice], async () => {
            await nextTick();
            const box = errorBox.value || noticeBox.value;
            if (box && !document.querySelector('dialog[open]')) box.scrollIntoView({ block: 'nearest' });
        });

        // Leaflet owns these three and the template never reads them, so they are not refs.
        let map = null;
        let stopsLayer = null;
        let catalogLayer = null;
        // El mapa sigue al recorrido hasta que alguien lo mueve; un cambio en las paradas lo retoma.
        let movedByHand = false;
        let framing = false;

        // [REO] Estado del reorden por manija (29-REO D-1): refs porque la plantilla marca la
        // fila levantada y la ranura de destino mientras el drag vive. Los dos índices son
        // planos (posiciones de planPlaces); los grupos de día son presentación.
        const draggingIndex = ref(null);
        const hoverSlot = ref(null);
        const itineraryList = ref(null);
        // [REO] D-12: el texto que la plantilla lee en el aria-live off-screen; vacío no anuncia.
        const dragAnnouncement = ref('');
        // [REO] D-7: un drag por teclado necesita devolver el foco a la manija al soltar, porque
        // Vue pudo remontar la fila si cambió de grupo de día (D-11).
        let keyboardDrag = false;

        const availablePlaces = computed(() => {
            const addedIds = planPlaces.value.map(p => p.id);
            return allPlaces.value.filter(p => !addedIds.includes(p.id));
        });

        /* El buscador de lugares para agregar. Cada palabra tiene que estar en el nombre, el tipo o
           la dirección, sin importar acentos ni mayúsculas. Van primero los que coinciden por
           nombre y, entre ellos, los más cercanos a la última parada, que es desde donde se sigue. */
        const SHOWN_PLACES = 5;
        const placeQuery = ref('');
        const placeResults = ref(null);
        const matchingPlaces = computed(() => {
            const words = normalizeName(placeQuery.value).split(/\s+/).filter(Boolean);
            const lastStop = planPlaces.value.at(-1);
            return availablePlaces.value
                .map((place) => {
                    const name = normalizeName(place.name);
                    const text = [name, normalizeName(getCategoryLabel(place.category)), normalizeName(place.address)].join(' ');
                    return {
                        place,
                        byName: words.every((word) => name.includes(word)),
                        matches: words.every((word) => text.includes(word)),
                        km: lastStop ? roadDistanceKm(scheduleStopOf(lastStop), scheduleStopOf(place)) : null
                    };
                })
                .filter(({ matches }) => matches)
                .sort((a, b) => b.byName - a.byName
                    || (a.km ?? Infinity) - (b.km ?? Infinity)
                    || a.place.name.localeCompare(b.place.name, 'es'));
        });
        const shownPlaces = computed(() => matchingPlaces.value.slice(0, SHOWN_PLACES)
            .map(({ place, km }) => ({
                place,
                distance: km === null ? '' : km < 0.1 ? 'menos de 0,1 km' : formatKm(km)
            })));

        const catalogLoading = ref(true);
        const catalogError = ref('');
        /** Lo que dice el buscador de su lista: por qué está vacía o cuántos hay y en qué orden. */
        const pickerStatus = computed(() => {
            if (catalogLoading.value) return 'Cargando lugares…';
            if (catalogError.value) return catalogError.value;
            if (availablePlaces.value.length === 0) return 'No queda ningún lugar para agregar: ya están todos en el plan.';
            const total = matchingPlaces.value.length;
            const query = placeQuery.value.trim();
            if (total === 0) return 'Ningún lugar coincide con «' + query + '».';
            const measured = shownPlaces.value.some(({ distance }) => distance);
            return total + (total === 1 ? ' lugar' : ' lugares')
                + (measured && total > 1 ? ', con la distancia desde la última parada' : '') + '.';
        });

        /* Lo que pasó al agregar se dice donde se agregó: `entryId` en null lo muestra el buscador
           y, si se agregó desde un pin, la parada nueva. Una región viva lo lee en voz alta. */
        const addNotice = ref(null);

        const itineraryRequest = async (path = '', options = {}) => {
            const response = await apiFetch(itineraryUrl + path, options);
            const text = await response.text();
            return text ? JSON.parse(text) : null;
        };

        const clearNotices = () => {
            // Con algo todavía en viaje el aviso puede ser de un cambio que recién falló.
            if (saving.value) return;
            requestError.value = '';
            requestNotice.value = '';
            itineraryNotice.value = '';
            addNotice.value = null;
        };

        /* Todo lo que escribe pasa por acá, y los cambios viajan de a uno y en el orden en que se
           hicieron: el siguiente sale cuando el anterior terminó, también si falló, y así ninguno
           se arma con datos viejos ni pisa a otro. Mientras tanto la lista queda bloqueada a la
           vista (saving); lo que se escribe en la ficha o en el nombre espera su turno. Un rechazo
           del servidor o la falta de conexión se explican solos; `failure` es para lo demás. Un 409
           es que otra persona agregó o quitó paradas: se carga el recorrido nuevo y se dice. */
        let lastSave = Promise.resolve();
        // Cambia con cada guardado y con cada consulta: lo pedido antes ya no es lo último.
        let revision = 0;
        const showError = (message) => { requestError.value = message; };
        const save = (change, failure, report = showError) => {
            clearNotices();
            if (!saving.value) dropOldFailures();
            revision++;
            // Una parada levantada sin soltar todavía no es un cambio, y no convive con otro.
            if (draggingIndex.value !== null) cancelDrag();
            pendingSaves.value++;
            lastSave = lastSave
                .then(change)
                .catch((error) => {
                    if (error.status === 409) return reloadItinerary();
                    report(error instanceof ApiError ? error.message : failure, error);
                })
                .finally(() => { pendingSaves.value--; });
            return lastSave;
        };
        let signingIn = false;
        // Salir con algo sin guardar lo perdería: el navegador pregunta antes.
        window.addEventListener('beforeunload', (event) => {
            const configLost = !configSent && configChanged();
            const draftsKept = signingIn;
            configSent = false;
            signingIn = false;
            if (draftsKept) return;
            if (saving.value || configLost || planPlaces.value.some((stop) => unsavedFields(stop).length > 0)) {
                event.preventDefault();
            }
        });

        /* Con la sesión vencida, entrar de nuevo es salir de la página y volver: lo escrito en las
           paradas espera en la pestaña, así que irse por ese link no pregunta nada. */
        const keepForSignIn = () => {
            signingIn = true;
            const unsaved = planPlaces.value.flatMap((stop) => unsavedFields(stop).map((field) => ({
                entryId: stop.entryId, name: stop.name, field, value: drafts.value[draftKey(stop, field)]
            })));
            if (unsaved.length > 0) {
                keepDrafts(planUrl, viewerId, {
                    unsaved, openId: placeDialog.value.open ? selectedStop.value?.item.entryId : null
                });
            }
        };
        document.addEventListener('click', (event) => {
            const sameTab = !(event.ctrlKey || event.metaKey || event.shiftKey || event.altKey);
            const link = event.target.closest('a');
            if (sameTab && link?.getAttribute('href') === signInUrl(planUrl)) keepForSignIn();
        });
        /** Lo que esperaba vuelve a su parada, sin guardar y con el botón para guardarlo. */
        const recoverDrafts = async () => {
            const kept = takeDrafts(planUrl, viewerId);
            if (!kept) return;
            const lostNotes = kept.unsaved.map(({ entryId, name, field, value }) => {
                const stop = canReorderStops ? planPlaces.value.find((item) => item.entryId === entryId) : null;
                if (!stop) {
                    if (field !== 'description') return '';
                    return lostNote(canReorderStops ? name + ' ya no está' : 'Ya no podés editar este plan', value);
                }
                drafts.value[draftKey(stop, field)] = value;
                if (unsavedFields(stop).includes(field)) {
                    failures.value[draftKey(stop, field)] = {
                        stopKey: stop.stopKey,
                        what: field,
                        text: NOT_SAVED[field] + ' Recuperamos lo que habías escrito.',
                        retry: () => updateEntry(field, value, stop),
                        retrying: false
                    };
                }
                return '';
            }).join('');
            planPlaces.value.forEach(dropUnchanged);
            const waiting = Object.values(failures.value);
            const failure = waiting.find(({ stopKey }) => findStop(stopKey).entryId === kept.openId) || waiting[0];
            if (failure) {
                const stop = findStop(failure.stopKey);
                if (stop.entryId === kept.openId) showPlace(stop, failure.what);
                else focusStop(stop.entryId);
            }
            if (!lostNotes) return;
            itineraryNotice.value = lostNotes.trim();
            await nextTick();
            if (!failure) itineraryNoticeBox.value.scrollIntoView({ block: 'center' });
        };

        /** Lo que una respuesta del servidor dice de una parada, copiado sobre la que ya está. */
        const applyEntry = (item, entry) => {
            item.visitDate = entry.visitDate;
            item.visitTime = entry.visitTime;
            item.durationMinutes = entry.durationMinutes;
            item.timePinned = entry.timePinned === true;
            item.travelMinutesToNext = entry.travelMinutesToNext ?? null;
            item.transportModeToNext = entry.transportModeToNext || '';
            item.description = entry.description;
            item.placeDescription = entry.placeDescription;
            if (entry.estimatedCost != null) item.estimatedCost = Number(entry.estimatedCost);
        };

        /* El servidor recalcula el plan entero después de cada cambio de horario, de un reorden o
           de una baja. Va siempre después de un cambio que ya guardó: si falla, no lo deshace ni lo
           da por perdido. */
        const refreshSchedule = async () => {
            let entries;
            try { entries = await itineraryRequest(); } catch (error) {
                requestError.value = error.status === 401
                    ? error.message
                    : 'El cambio se guardó, pero no se pudo actualizar el horario. Recargá la página.';
                return;
            }
            if (Array.isArray(entries)) await applyItinerary(entries);
        };

        /** Lo mismo cuando el cambio se rechazó porque el recorrido ya era otro. */
        const reloadItinerary = async () => {
            let entries;
            try { entries = await itineraryRequest(); } catch (error) {
                requestError.value = error.status === 401
                    ? error.message
                    : 'El recorrido cambió mientras tanto y no pudimos cargar la versión nueva. Recargá la página.';
                return;
            }
            await applyItinerary(entries, true);
        };

        /* El recorrido tal como está en el servidor. Las paradas que ya estaban siguen siendo las
           mismas, con los datos nuevos encima. Si alguien agregó o quitó alguna, se dice. */
        const applyItinerary = async (entries, rejected = false) => {
            const known = new Map(planPlaces.value.map((stop) => [stop.entryId, stop]));
            const current = new Set(entries.map((entry) => entry.id));
            const gone = planPlaces.value.filter((stop) => !current.has(stop.entryId));
            const changed = rejected || gone.length > 0 || entries.length !== known.size;
            const lostNotes = gone
                .filter((stop) => unsavedFields(stop).includes('description'))
                .map((stop) => lostNote(stop.name + ' ya no está', drafts.value[draftKey(stop, 'description')]))
                .join('');
            gone.forEach((stop) => {
                dropDrafts(stop);
                forgetPlace(planPlaces.value.indexOf(stop));
            });
            planPlaces.value = entries.map((entry) => {
                const item = known.get(entry.id)
                    || parsePlace({ ...entry, id: entry.placeId, entryId: entry.id });
                applyEntry(item, entry);
                return item;
            });
            if (changed) await tellItineraryChanged(rejected, lostNotes);
        };

        /* El aviso va arriba de la lista nueva. La ficha de una parada quitada se cierra; la de otra
           lo dice adentro. Si el foco se fue con lo que ya no está, queda en el título del recorrido;
           un cambio que sí se guardó ya sabe a dónde devolverlo. */
        const itineraryNoticeBox = ref(null);
        const tellItineraryChanged = async (rejected, lostNotes) => {
            itineraryNotice.value = 'El recorrido cambió mientras tanto. Ya cargamos la versión nueva.' + lostNotes;
            await nextTick();
            if (placeDialog.value.open) {
                if (selectedStop.value) return;
                placeDialog.value.close();
            } else if (!rejected) return;
            if (document.activeElement === document.body) {
                document.getElementById('itinerary-heading').focus({ preventScroll: true });
            }
            itineraryNoticeBox.value.scrollIntoView({ block: 'nearest' });
        };

        /** `dd/mm` para el encabezado del día, igual que el creador. */
        const shortDate = (isoDate) => isoDate.slice(8, 10) + '/' + isoDate.slice(5, 7);

        /** Minutos del día de un `HH:mm`; `null` cuando el valor no es una hora. */
        const clockMinutes = (value) => {
            if (!value) return null;
            const [hours, minutes] = value.split(':').map(Number);
            return hours * 60 + minutes;
        };

        /** Minutos del día en que termina la visita; `null` sin hora o sin duración. */
        const endMinutes = (entry) => {
            const start = clockMinutes(entry.visitTime);
            if (start === null || !entry.durationMinutes) return null;
            return start + entry.durationMinutes;
        };

        /* Lo que la parada muestra de horario: rango, duración y fecha, ya formateados. La ficha
           del lugar y la lista usan la misma cuenta, así que la comparten. */
        const describeStop = (item) => {
            const start = clockMinutes(item.visitTime);
            const end = endMinutes(item);
            return {
                timeRange: start === null
                    ? ''
                    : end !== null
                        ? formatClock(start) + ' – ' + formatClock(end)
                        : formatClock(start),
                durationLabel: item.durationMinutes ? formatDuration(item.durationMinutes) : '',
                dateLabel: item.visitDate && item.visitDate !== planDate.value
                    ? formatDate(item.visitDate)
                    : ''
            };
        };

        /* [REO] La parada con la forma que el espejo del planificador espera (29-REO D-3): las
           coordenadas y la categoría anidadas en `place`, la duración y el traslado propio
           arriba y el pin del horario tal como viaja en el seed. */
        const scheduleStopOf = (item) => ({
            place: {
                latitude: item.latitude,
                longitude: item.longitude,
                category: item.category,
                defaultDurationMinutes: item.defaultDurationMinutes
            },
            durationMinutes: item.durationMinutes,
            transportModeToNext: item.transportModeToNext,
            travelMinutesToNext: item.travelMinutesToNext,
            timePinned: item.timePinned,
            visitTime: item.visitTime,
            visitDate: item.visitDate
        });

        /* [REO] D-2: el orden visible es el de planPlaces con la parada levantada ya insertada
           en la ranura bajo el puntero. Devuelve pares (item, índice plano) porque la
           numeración visible es la posición del reacomodo, mientras que eliminar sigue
           necesitando el índice del array. */
        const displayPlaces = computed(() => {
            const pairs = planPlaces.value.map((item, index) => ({ item, index }));
            if (draggingIndex.value === null || hoverSlot.value === null) return pairs;
            const next = pairs.slice();
            const [moved] = next.splice(draggingIndex.value, 1);
            next.splice(hoverSlot.value, 0, moved);
            return next;
        });

        /* Resumen del recorrido en vivo (paradas · minutos · km), el mismo que leía el chip del
           servidor: se recalcula al agregar, sacar o reordenar paradas, y el drag lo muestra como
           preview mientras arrastra. */
        const itineraryHeadline = computed(() =>
            headlineOf(displayPlaces.value.map((pair) => scheduleStopOf(pair.item)), transportMode));

        const dragSummary = computed(() =>
            draggingIndex.value === null || hoverSlot.value === null ? '' : itineraryHeadline.value);

        /* [REO] D-3/D-5: el preview del horario vive solo durante el arrastre y solo cuando
           autoSchedule está activo (con él apagado el servidor tampoco recalcula: las filas se
           reacomodan y las horas quedan como están). Es computed sobre displayPlaces y nunca
           muta planPlaces; con el espejo divergente gana el servidor al refrescar (D-4). */
        const previewSchedule = computed(() => {
            const previewing = draggingIndex.value !== null && hoverSlot.value !== null;
            if (!previewing || !autoScheduleOn || !eventTime || !planDate.value) return null;
            return scheduleStops({
                planDate: planDate.value,
                startTime: eventTime,
                dayEnd: dayEndTime,
                mode: transportMode,
                stops: displayPlaces.value.map((pair) => scheduleStopOf(pair.item))
            });
        });

        /** Lo que se lee cuando el horario de una parada no se puede cumplir; vacío si está bien. */
        const conflictText = (conflict, items) => {
            if (!conflict) return '';
            return conflict.after === null
                ? 'Cae antes de la fecha del plan, el ' + formatDate(planDate.value) + '.'
                : 'Empieza antes de que termine la parada ' + (conflict.after + 1)
                    + ', ' + items[conflict.after].name + '.';
        };

        /* [REO] Las paradas del reacomodo: el item del preview cuando lo hay (horas derivadas
           del espejo), si no el item real del servidor. Cada una lleva su índice plano (para
           eliminar), su posición visible (numeración) y las marcas del drag. */
        const displayStops = computed(() => {
            const schedule = previewSchedule.value;
            const items = displayPlaces.value.map((pair, position) => {
                const slot = schedule ? schedule[position] : null;
                return slot
                    ? { ...pair.item, visitDate: slot.date, visitTime: formatClock(slot.startMinutes) }
                    : pair.item;
            });
            const stops = items.map(scheduleStopOf);
            const conflicts = scheduleConflicts(stops, planDate.value);
            return displayPlaces.value.map((pair, position) => {
                const item = items[position];
                const isDragged = draggingIndex.value !== null && pair.index === draggingIndex.value;
                return {
                    item,
                    planIndex: pair.index,
                    position,
                    isDragged,
                    dimmed: draggingIndex.value !== null && !isDragged,
                    isLast: position === items.length - 1,
                    leg: legBetween(stops[position], stops[position + 1], transportMode),
                    conflict: conflictText(conflicts[position], items),
                    collidesWith: conflicts[position]?.after ?? null,
                    ...describeStop(item)
                };
            });
        });

        /* Las paradas agrupadas por la fecha que les tocó, en el orden del itinerario. [REO]
           Deriva del reacomodo: durante el drag el agrupado por día sale del preview (D-11 y
           AC-12), así que mover una parada a otra jornada la re-agrupa en vivo. La numeración
           es global (la misma que los marcadores del mapa) y viaja como posición visible. */
        const dayGroups = computed(() => {
            const groups = [];
            displayStops.value.forEach((stop) => {
                const date = stop.item.visitDate || null;
                let group = groups[groups.length - 1];
                if (!group || group.date !== date) {
                    group = {
                        // [DIS] La clave es solo el orden del día. Con la fecha adentro, el
                        // preview (que le pone fecha a un plan que no la tenía) remontaba el
                        // grupo al levantar una parada: se perdían el foco y el puntero, y el
                        // arrastre quedaba trabado a mitad de camino.
                        key: 'day-' + groups.length,
                        date,
                        label: 'Día ' + (groups.length + 1) + (date ? ' · ' + shortDate(date) : ''),
                        stops: []
                    };
                    groups.push(group);
                }
                group.stops.push(stop);
            });
            return groups;
        });

        /* Un aviso de horario se oye también cuando aparece lejos de donde está el foco: al reordenar,
           quitar o deshacer. Con la ficha abierta lo dice ella, y mientras se arrastra, nadie. */
        const conflictAnnouncement = ref('');
        const conflictSummary = computed(() => displayStops.value
            .filter((stop) => stop.conflict)
            .map((stop) => 'Parada ' + (stop.position + 1) + ', ' + stop.item.name + ': ' + stop.conflict)
            .join(' '));
        watch(() => (draggingIndex.value === null ? conflictSummary.value : null), (summary) => {
            if (summary !== null) conflictAnnouncement.value = placeDialog.value?.open ? '' : summary;
        });

        /** Los avisos de la parada abierta: el propio y los de las que no la dejan terminar. */
        const selectedConflicts = computed(() => (selectedStop.value ? [
            selectedStop.value.conflict,
            ...displayStops.value
                .filter((stop) => stop.collidesWith === selectedStop.value.position)
                .map((stop) => 'La parada ' + (stop.position + 1) + ', ' + stop.item.name
                    + ', empieza antes de que termine esta.')
        ].filter(Boolean) : []));

        const dayCount = computed(() => dayGroups.value.length);

        /* [SURPRISE] Costo por persona de todo el recorrido en vivo: el precio de cada lugar
           mas el traslado de cada tramo hacia la parada siguiente (el ultimo no tiene destino,
           asi que no suma). El presupuesto es una guia y no un tope: el servidor acepta el alta
           igual, y acá se avisa cuando el recorrido queda por encima. */
        const estimatedTotal = computed(() => {
            const stops = planPlaces.value;
            let total = 0;
            for (let i = 0; i < stops.length; i++) {
                total += Number(stops[i].estimatedCost) || 0;
                if (i + 1 < stops.length) {
                    total += travelCostOf(stops[i].transportModeToNext || transportMode);
                }
            }
            return total;
        });

        const overBudgetAmount = computed(() => {
            if (!budgetEstimated || budgetMaximum == null) return 0;
            return Math.max(0, estimatedTotal.value - budgetMaximum);
        });

        /* El chip ITINERARIO arranca server-rendered y Vue lo refresca escribiendo el texto
           sobre el mismo nodo (no v-text: el th:text deja hijos y el template no compila). */
        const syncItineraryHeadline = () => {
            const chip = document.querySelector('.plan-chip--wide .plan-chip__value');
            if (chip) chip.textContent = itineraryHeadline.value;
        };

        const syncEstimatedCost = () => {
            const line = document.getElementById('itinerary-estimate');
            const cost = document.getElementById('itinerary-estimated-cost');
            const over = document.getElementById('itinerary-over-budget');
            const overAmount = document.getElementById('itinerary-over-amount');
            if (!line || !cost) return;
            if (planPlaces.value.length === 0) {
                line.hidden = true;
                return;
            }
            line.hidden = false;
            // Con todo gratis, "$0 por persona · total $0" es decir tres veces lo mismo.
            const free = estimatedTotal.value === 0;
            document.getElementById('itinerary-estimate-free').hidden = !free;
            document.getElementById('itinerary-estimate-amount').hidden = free;
            cost.textContent = money(estimatedTotal.value);
            // El multiplicador de personas solo viaja si el server lo renderizo (gente > 1).
            const peopleTotal = document.getElementById('itinerary-estimated-total');
            if (peopleTotal) peopleTotal.textContent = money(estimatedTotal.value * (budgetPeople || 1));
            const amount = overBudgetAmount.value;
            if (over) over.hidden = !(amount > 0);
            if (overAmount) overAmount.textContent = money(amount);
        };

        // Lo que vale en un tramo sin modo propio, dicho en la opción que lo deja así.
        const defaultModeLabel = LEG_MODE_LABELS[transportMode] || LEG_MODE_LABELS.WALK;

        const getCategoryLabel = (category) => category ? categoryLabel(category) : 'Lugar';

        /** El token de la categoría como variable CSS, para el ícono de los chips. */
        const categoryStyle = (category) => ({ '--category-color': categoryColor(category) });

        /* A Lucide icon as markup for the template's v-html slots. Trusted: our own SVG.
           The template names icons the way HTML does ("map-pinned", "trash-2"), while
           `lucide.icons` keys are PascalCase: normalise before the lookup, or Lucide builds
           an empty <svg> and the icon is silently blank. */
        const iconHtml = (name, size = 16) => {
            const key = name.replace(/(?:^|-)([a-z0-9])/g, (_, letter) => letter.toUpperCase());
            return lucide.createElement(lucide.icons[key] || lucide.icons.MapPin, {
                width: size,
                height: size,
                'aria-hidden': 'true'
            }).outerHTML;
        };

        /* Leaflet parses a String popup as HTML, and both the name and the category come from the
           catalogue: the popup is a node, never markup. R7, and the reason lib/dom.js exists. */
        const drawPin = (layer, place, { stopNumber = null, shift = 0, action = null } = {}) => {
            /* Mismo pin que la vista pública (.custom-map-icon en brand.css): el color de la
               categoría entra por --category-color y la parada lleva su número. */
            const badge = el(
                'div',
                {
                    class: 'custom-map-icon' + (stopNumber ? ' in-itinerary' : ''),
                    style: '--category-color: ' + categoryColor(place.category)
                },
                [stopNumber ? el('span', { text: String(stopNumber) }) : categoryIconNode(place.category, 15)]
            );
            const popup = el('div', {}, [
                el('strong', { text: place.name }),
                el('br'),
                el('small', {
                    text: (stopNumber ? 'Parada ' + stopNumber + ' · ' : '') + getCategoryLabel(place.category)
                }),
                // [MAPS] Como llegar desde el propio popup del mapa: usa la direccion de texto (no
                // la coordenada, que abriria un punto suelto), con el nombre delante para
                // desambiguar; mismo criterio que el resto.
                el('br'),
                directionsLink(place, { class: 'link link--alone mt-1 inline-block py-1 font-medium' }),
                action
            ]);
            /* Los pines que no son del plan quedan fuera del recorrido del teclado: hay uno por cada
               lugar del catálogo, y para agregarlos con teclado está el buscador. */
            const marker = buildMarker(place, {
                name: stopNumber ? stopName(stopNumber, place) : place.name,
                badge,
                shift,
                popupAnchor: [shift, 0],
                focusable: stopNumber !== null
            }).addTo(layer).bindPopup(popup, MAP_POPUP);
            if (stopNumber) marker.setZIndexOffset(500 + stopNumber);
        };

        /** Las paradas en el orden que se ve (el del drag, si hay uno) y la línea que las une. */
        const renderStops = () => {
            stopsLayer.clearLayers();
            const located = displayPlaces.value
                .map(({ item }, position) => ({ item, stopNumber: position + 1 }))
                .filter(({ item }) => hasCoordinates(item));
            const shifts = pinShifts(located.map(({ item }) => item));
            located.forEach(({ item, stopNumber }, index) =>
                drawPin(stopsLayer, item, { stopNumber, shift: shifts[index] }));
            if (located.length > 1) {
                L.polyline(located.map(({ item }) => [item.latitude, item.longitude]), {
                    color: routeColor(),
                    weight: 3,
                    opacity: 0.8,
                    dashArray: '6, 6'
                }).addTo(stopsLayer);
            }
        };

        /* Los lugares que no están en el plan se dibujan mientras se elige uno para agregar: el
           resto del tiempo el mapa es del recorrido. Nunca cambian el encuadre. */
        let pinButtons = [];
        const renderCatalog = () => {
            catalogLayer.clearLayers();
            pinButtons = [];
            if (!addPlaceOpen.value) return;
            availablePlaces.value.filter(hasCoordinates).forEach((place) => {
                const button = el('button', {
                    type: 'button', class: 'pin-add btn-app btn-app--sm mt-2 w-full', text: 'Agregar al plan'
                });
                button.disabled = saving.value;
                button.addEventListener('click', () => addPlace(place, { fromMap: true }));
                pinButtons.push(button);
                drawPin(catalogLayer, place, { action: button });
            });
        };

        /** Encuadra las paradas del plan, y nada más que ellas. */
        const frameStops = () => {
            const points = planPlaces.value.filter(hasCoordinates).map(p => [p.latitude, p.longitude]);
            // Al imprimir el tablero no se dibuja y el mapa mide 0: no hay donde ajustar nada.
            const fits = points.length > 0 && map.getSize().x > 0;
            framing = true;
            if (fits) map.fitBounds(points, MAP_FRAME);
            else map.setView(points[0] || CITY_CENTER, CITY_ZOOM, { animate: false });
            framing = false;
            movedByHand = false;
        };

        const initMap = () => {
            map = L.map('map');
            letOneFingerScroll(map);
            stopsLayer = L.layerGroup().addTo(map);
            catalogLayer = L.layerGroup().addTo(map);
            // El encuadre va sin animación, así que sus eventos salen adentro de frameStops: todo
            // otro movimiento es de quien mira el mapa.
            map.on('movestart', () => { if (!framing) movedByHand = true; });
            frameStops();

            L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
                attribution: '&copy; OpenStreetMap'
            }).addTo(map);

            // [STD-VB] El mapa ya no mide 480 px fijos: llena el stage, cuya altura cambia con
            // el viewport. Sin invalidateSize Leaflet conserva el tamaño viejo y las tiles
            // quedan corridas (mismo patrón que places-list.js). Con otro tamaño también cambia
            // el encuadre, salvo que alguien ya haya movido el mapa.
            new ResizeObserver(() => {
                map.invalidateSize({ pan: false });
                if (!movedByHand) frameStops();
            }).observe(map.getContainer());

            renderStops();
            renderCatalog();
        };

        /* La ficha se abre en el acto con lo que ya está en la página, que incluye los cambios en
           viaje, y recién después pregunta si alguien más cambió algo. `field` es el campo que se
           viene a editar. */
        const showPlace = async ({ entryId }, field = null) => {
            clearNotices();
            justSaved.value = null;
            released.value = null;
            selectedId.value = entryId;
            await nextTick();
            if (!placeDialog.value.open) placeDialog.value.showModal();
            if (field) {
                focusField(field);
                // Con el campo al medio se ve también su aviso, que va abajo.
                document.activeElement.scrollIntoView({ block: 'center' });
            }
            if (!saving.value) await checkForChanges(entryId);
        };

        const checkForChanges = async (entryId) => {
            const asked = ++revision;
            // Una respuesta que llega tarde, con algo guardado o levantado en el medio, ya es vieja.
            const stale = () => asked !== revision || draggingIndex.value !== null;
            let entries;
            try { entries = await itineraryRequest(); } catch (error) {
                if (stale() || !placeDialog.value.open) return;
                requestError.value = error.status === 401
                    ? error.message
                    : 'No se pudo consultar si hubo cambios: ves lo último que cargó la página.';
                return;
            }
            if (!stale()) await applyItinerary(entries);
        };

        /* Cerrar no pierde nada: lo escrito que ningún navegador avisó como cambio se guarda ahora, y
           lo que falló sigue escrito y con su aviso en la fila. El foco vuelve solo al botón que
           abrió la ficha, salvo que la parada haya cambiado de día: su fila es otra y hay que
           buscarla. */
        const onPlaceClosed = () => {
            const item = selectedStop.value?.item;
            if (item) {
                dropUnchanged(item);
                unsavedFields(item).forEach((field) => {
                    const key = draftKey(item, field);
                    const value = drafts.value[key];
                    if (confirmed[key] !== value && !failures.value[key]) updateEntry(field, value);
                });
            }
            const { activeElement } = document;
            if (activeElement === document.body || placeDialog.value.contains(activeElement)) {
                focusStop(selectedId.value);
            }
        };

        /* Lo escrito en la ficha y todavía sin guardar, por parada y campo: ni una respuesta del
           servidor ni cerrar la ficha lo pisan. Va por parada y no por lugar, que se puede repetir. */
        const FIELDS = [
            'visitDate', 'visitTime', 'durationMinutes', 'transportModeToNext',
            'travelMinutesToNext', 'description'
        ];
        const drafts = ref({});
        const draftKey = (item, field) => item.stopKey + ' ' + field;
        const fieldValue = (field) => {
            const { item } = selectedStop.value;
            return drafts.value[draftKey(item, field)] ?? item[field] ?? '';
        };
        const setDraft = (field, value) => { drafts.value[draftKey(selectedStop.value.item, field)] = value; };
        /* El día o la hora que se vaciaron mientras el otro dato sigue fijando la parada. El campo
           pasa a mostrar lo que calculó el servidor, igual que la fila, y esto recuerda que no lo
           eligió nadie: así vaciar los dos, de a uno y en cualquier orden, suelta la parada. */
        const emptied = new Set();
        /** Los campos con algo escrito que el servidor no tiene. */
        const unsavedFields = (item) => FIELDS.filter((field) => {
            const key = draftKey(item, field);
            const draft = drafts.value[key];
            return draft !== undefined && String(draft) !== String(item[field] ?? '')
                && !(draft === '' && emptied.has(key));
        });
        const dropUnchanged = (item) => {
            const unsaved = unsavedFields(item);
            FIELDS.filter((field) => !unsaved.includes(field))
                .forEach((field) => { delete drafts.value[draftKey(item, field)]; });
        };
        const dropDrafts = (item) => {
            [...FIELDS, 'schedule', 'remove', 'order'].forEach((what) => {
                delete drafts.value[draftKey(item, what)];
                delete failures.value[draftKey(item, what)];
            });
        };
        /** Una nota que ya no tiene dónde guardarse, para que se pueda copiar. */
        const lostNote = (reason, note) => ' ' + reason + ' y la nota que escribiste no se guardó: «' + note + '».';
        // El último valor confirmado de cada campo: los intermedios que no llegaron a salir (al
        // teclear una hora hay uno por dígito) no viajan.
        const confirmed = {};

        /* Lo que no se pudo guardar, por parada y qué se quiso cambiar: un campo de la ficha,
           'schedule', 'order' o 'remove'. Se lee en la parada y, si es un campo, también al lado de
           él. `retry` falta cuando repetir lo mismo daría el mismo rechazo. */
        const failures = ref({});
        const NOT_SAVED = {
            visitDate: 'No se guardó el día.',
            visitTime: 'No se guardó la hora.',
            durationMinutes: 'No se guardó la duración.',
            transportModeToNext: 'No se guardó cómo van a la siguiente.',
            travelMinutesToNext: 'No se guardó el traslado.',
            description: 'No se guardó la nota.',
            schedule: 'No se quitó el horario fijo.',
            order: 'No se guardó el nuevo orden.',
            remove: 'No se quitó la parada.'
        };
        /* Un orden o una baja que no salió dejó todo como estaba: su aviso dura hasta el próximo
           cambio. El de un campo sigue mientras haya algo escrito sin guardar. */
        const dropOldFailures = () => Object.entries(failures.value).forEach(([key, { what, retrying }]) => {
            if (['order', 'remove'].includes(what) && !retrying) delete failures.value[key];
        });
        const failureOf = (what) => failures.value[draftKey(selectedStop.value.item, what)];
        const failuresOf = (item) => Object.values(failures.value).filter(({ stopKey }) => stopKey === item.stopKey);
        const isRefusal = ({ status }) => status >= 400 && status < 500;
        const setFailure = async (item, what, error, retry) => {
            const key = draftKey(item, what);
            const text = NOT_SAVED[what] + ' ' + (error instanceof ApiError ? error.message : 'Probá de nuevo.');
            failures.value[key] = {
                stopKey: item.stopKey,
                what,
                text,
                invalid: isRefusal(error) && error.status !== 401 && FIELDS.includes(what),
                retry: isRefusal(error) ? null : retry,
                retrying: false
            };
            await nextTick();
            if (document.querySelector('dialog[open]') || isInView(rowOf(item))) return;
            window.planitToast(text, toastAction(error, isRefusal(error) ? null : {
                label: 'Reintentar',
                run: () => { if (failures.value[key]) retryFailure(failures.value[key]); }
            }));
        };
        const rowOf = (item) => itineraryList.value.querySelector('[data-stop-row="' + item.entryId + '"]');
        /** Si se ve el principio de una fila, contando el scroll propio de la columna. */
        const isInView = (row) => {
            if (!row) return false;
            const { top } = row.getBoundingClientRect();
            const panel = itineraryList.value.getBoundingClientRect();
            return top >= Math.max(0, panel.top) && top < Math.min(window.innerHeight, panel.bottom) - 40;
        };
        /** Lo que ofrece un aviso flotante: con la sesión vencida, entrar; si no, `action`. */
        const toastAction = (error, action = null) => (error.status === 401
            ? { label: 'Iniciar sesión', run: () => { keepForSignIn(); window.location.assign(signInUrl(planUrl)); } }
            : action);
        /** Si se fue lo que tenía el foco. */
        const focusWasLost = () => [document.body, placeDialog.value].includes(document.activeElement);
        const focusField = (field) => placeDialog.value.querySelector('[data-field="' + field + '"]')?.focus();
        /* El botón se va cuando el reintento sale bien: el foco sigue en lo mismo que se quiso
           cambiar. */
        const retryFailure = async (failure) => {
            if (saving.value) return;
            const { stopKey, what } = failure;
            const key = stopKey + ' ' + what;
            failure.retrying = true;
            await failure.retry();
            if (failures.value[key]) failures.value[key].retrying = false;
            await nextTick();
            const stop = findStop(stopKey);
            if (!stop || !focusWasLost()) return;
            if (placeDialog.value.open) focusField(what === 'schedule' ? 'visitDate' : what);
            else if (what === 'order') refocusHandle(stop.entryId);
            else focusStop(stop.entryId);
        };

        /* La ficha se guarda sola y dice cómo va. El lector lo oye cuando se asienta: una hora se
           guarda en cada dígito, y no tiene que repetirlo con cada tecla. */
        const justSaved = ref(null);
        const saveStatus = computed(() => {
            if (saving.value) return 'Guardando…';
            const item = selectedStop.value?.item;
            if (!item) return '';
            if (failuresOf(item).length > 0) return 'Falta guardar un cambio';
            return justSaved.value === item.stopKey && unsavedFields(item).length === 0 ? 'Guardado' : '';
        });
        const saveAnnouncement = ref('');
        let announcing = 0;
        watch(saveStatus, (status) => {
            window.clearTimeout(announcing);
            saveAnnouncement.value = '';
            // Un cambio que falló ya lo dice su aviso.
            if (saving.value || status === 'Guardado') {
                announcing = window.setTimeout(() => { saveAnnouncement.value = status; }, 1000);
            }
        });

        const isSchedule = (field) => field === 'visitDate' || field === 'visitTime';

        /* El PUT reemplaza los campos del horario, así que viaja completo: lo que cambia y lo demás
           tal como está. El día y la hora solo se repiten si la parada está fijada a mano o si se
           está eligiendo uno de los dos; si no van en null, para que cambiar otra cosa no fije una
           parada calculada. La nota es la excepción: sin cambiarla no viaja y queda la que está. Se
           arma recién al salir, con lo que dejó el cambio anterior. */
        const visitPayload = (item, changes = {}) => {
            const next = { ...item, ...changes };
            const pinned = item.timePinned || Object.keys(changes).some((field) => isSchedule(field) && changes[field]);
            const number = (value) => (value === '' || value == null ? null : Number(value));
            const scheduled = (field) => {
                const calculated = !(field in changes) && emptied.has(draftKey(item, field));
                return pinned && !calculated ? (next[field] || null) : null;
            };
            return {
                durationMinutes: number(next.durationMinutes),
                transportModeToNext: next.transportModeToNext || null,
                travelMinutesToNext: number(next.travelMinutesToNext),
                visitDate: scheduled('visitDate'),
                visitTime: scheduled('visitTime'),
                description: changes.description ?? null
            };
        };
        /** Manda un cambio de una parada y copia encima lo que quedó guardado. */
        const putVisit = async (item, changes) => {
            applyEntry(item, await itineraryRequest('/' + item.entryId, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(visitPayload(item, changes))
            }));
            ['visitDate', 'visitTime'].forEach((field) => {
                if (changes[field] || !item.timePinned) emptied.delete(draftKey(item, field));
                else if (field in changes) emptied.add(draftKey(item, field));
            });
        };
        const findStop = (key) => planPlaces.value.find((stop) => stop.stopKey === key);

        const updateEntry = (field, value, { stopKey } = selectedStop.value.item) => {
            const key = stopKey + ' ' + field;
            const stop = findStop(stopKey);
            confirmed[key] = value;
            // Volver a lo guardado no es un cambio. En el horario sí: fija lo que estaba calculado.
            if (!saving.value && !isSchedule(field) && !unsavedFields(stop).includes(field)) {
                delete drafts.value[key];
                delete failures.value[key];
                return;
            }
            return save(async () => {
                const item = findStop(stopKey);
                if (!item || confirmed[key] !== value) return;
                await putVisit(item, { [field]: value });
                if (drafts.value[key] === value) {
                    delete failures.value[key];
                    if (!isBeingCleared(field, value)) delete drafts.value[key];
                }
                justSaved.value = stopKey;
                // Fijar una parada corre las siguientes: sin este refresco la lista muestra las
                // horas viejas hasta recargar la página.
                await refreshSchedule();
                syncEstimatedCost();
            }, '', (_, error) => {
                // Si ya se confirmó otro valor, ese dirá cómo le fue.
                if (confirmed[key] === value) setFailure(stop, field, error, () => updateEntry(field, value, stop));
            });
        };

        /* Un día o una hora vacíos se completan con lo calculado, salvo que se esté tecleando otro: la
           respuesta borraba los dígitos a medio escribir. En ese caso espera a que se deje el campo. */
        const isBeingCleared = (field, value) => isSchedule(field) && value === ''
            && document.activeElement.dataset.field === field && document.activeElement.validity.badInput;
        const onFieldLeft = () => { if (selectedStop.value) dropUnchanged(selectedStop.value.item); };

        /* Suelta el día y la hora de una vez y dice cómo quedó. El botón se va con el horario fijo: el
           foco pasa al día. */
        const released = ref(null);
        const releaseSchedule = async ({ stopKey }) => {
            const stop = findStop(stopKey);
            released.value = null;
            await save(async () => {
                const item = findStop(stopKey);
                if (!item?.timePinned) return;
                await putVisit(item, { visitDate: null, visitTime: null });
                ['visitDate', 'visitTime', 'schedule'].forEach((what) => {
                    delete drafts.value[draftKey(item, what)];
                    delete failures.value[draftKey(item, what)];
                });
                justSaved.value = stopKey;
                await refreshSchedule();
                const { timeRange } = describeStop(item);
                released.value = {
                    stopKey,
                    text: 'Quitaste el horario fijo.' + (timeRange
                        ? ' Ahora va el ' + formatDate(item.visitDate) + ', ' + timeRange + '.'
                        : '')
                };
            }, '', (_, error) => setFailure(stop, 'schedule', error, () => releaseSchedule(stop)));
            await nextTick();
            if (placeDialog.value.open && focusWasLost()) focusField('visitDate');
        };

        /* La duración que no se puede guardar queda escrita en el campo, con el aviso al lado, y no
           llega al servidor. Vaciar el campo es válido y vuelve a la duración del lugar. */
        const updateDuration = (event) => {
            const { value, validity } = event.target;
            const minutes = Number(value);
            const valid = !validity.badInput && (value === '' || (
                Number.isInteger(minutes) && minutes >= MIN_VISIT_MINUTES && minutes <= MAX_VISIT_MINUTES
            ));
            if (valid) {
                updateEntry('durationMinutes', value);
                return;
            }
            const { item } = selectedStop.value;
            failures.value[draftKey(item, 'durationMinutes')] = {
                stopKey: item.stopKey,
                what: 'durationMinutes',
                text: 'No se guardó la duración: cargá minutos enteros, de 5 a 1440 (24 horas).',
                invalid: true
            };
        };

        /* Un solo camino para el buscador y para los pines del mapa. Al terminar, el foco sigue donde
           se estaba agregando: en la lista, el próximo lugar; desde un pin, que ya no está, la
           parada nueva. */
        const addPlace = async (place, { fromMap = false } = {}) => {
            if (saving.value) return;
            const query = placeQuery.value;
            let added = null;
            await save(async () => {
                const entry = await itineraryRequest('?placeId=' + place.id, { method: 'POST' });
                const item = { ...place, entryId: entry.id, stopKey: entry.id };
                applyEntry(item, entry);
                planPlaces.value.push(item);
                added = entry.id;
                // Mientras se agregaba este, ya se pudo haber buscado el siguiente.
                if (placeQuery.value === query) placeQuery.value = '';
                await refreshSchedule();
                syncEstimatedCost();
                const over = overBudgetAmount.value;
                addNotice.value = {
                    text: 'Se agregó «' + place.name + '».' + (over > 0
                        ? ' El itinerario queda $' + money(over) + ' sobre tu presupuesto de $' + money(budgetMaximum) + '.'
                        : ''),
                    kind: over > 0 ? 'notice--warn' : '',
                    entryId: fromMap ? entry.id : null
                };
            }, 'No se pudo agregar el lugar.', (message, error) => {
                // El aviso flotante se ve sin salir del mapa, y el globo del pin sigue abierto.
                if (fromMap) window.planitToast(message, toastAction(error));
                else addNotice.value = { text: message, kind: 'notice--danger', entryId: null };
            });
            await nextTick();
            const { activeElement } = document;
            if (fromMap && added) {
                if (activeElement === document.body || activeElement.closest('.leaflet-popup')) await focusStop(added);
                return;
            }
            if (fromMap || activeElement !== document.body) return;
            const next = placeResults.value.querySelector('button') || addPlaceToggle.value;
            next.focus({ preventScroll: true });
        };

        /** Lleva el foco a una parada del recorrido; sin ella, a lo primero que se puede hacer. */
        const focusStop = async (entryId) => {
            await nextTick();
            const target = itineraryList.value.querySelector('[data-stop-row="' + entryId + '"] .stop-title')
                || itineraryList.value.querySelector('button');
            target?.focus();
        };

        // Una parada que cambia de día se dibuja de nuevo en otro grupo: si tenía el foco, lo conserva.
        watch(() => planPlaces.value.map((stop) => stop.visitDate).join(), async () => {
            const row = document.activeElement?.closest('[data-stop-row]');
            await nextTick();
            if (row && document.activeElement === document.body) focusStop(row.dataset.stopRow);
        });

        /* Las paradas quitadas y, de cada una, la que tenía justo antes, que también puede estar
           quitada: así vuelven a su lugar aunque se hayan quitado varias y se deshagan en cualquier
           orden. */
        const removedAfter = new Map();
        const forgetPlace = (index) => {
            const item = planPlaces.value[index];
            let previous = planPlaces.value[index - 1] || null;
            let hidden;
            while ((hidden = [...removedAfter].find(([, before]) => before === previous))) [previous] = hidden;
            removedAfter.set(item, previous);
            planPlaces.value = planPlaces.value.filter((stop) => stop !== item);
        };
        const positionOfRemoved = (item) => {
            let previous = removedAfter.get(item);
            while (removedAfter.has(previous)) previous = removedAfter.get(previous);
            return planPlaces.value.indexOf(previous) + 1;
        };

        /* Un plan puede pasar dos veces por el mismo lugar. Al quitar una parada se anota con qué otras
           de su lugar convivía: si al deshacer hay una con la que nunca estuvo, el lugar se volvió a
           agregar en su reemplazo. */
        const twins = new WeakMap();
        const twinsOf = (item) => twins.get(item) || twins.set(item, new Set()).get(item);
        const copiesOf = (item) => planPlaces.value.filter((stop) => stop.id === item.id && stop !== item);

        const removePlace = (index, event) => {
            // Un clic sin puntero es del teclado o de un lector de pantalla.
            if (!saving.value) removeStop(planPlaces.value[index], event.detail === 0);
        };
        const removeStop = async (item, byKeyboard) => {
            await save(async () => {
                await itineraryRequest('/' + item.entryId, { method: 'DELETE' });
                const index = planPlaces.value.indexOf(item);
                delete failures.value[draftKey(item, 'remove')];
                copiesOf(item).forEach((copy) => {
                    twinsOf(item).add(copy);
                    twinsOf(copy).add(item);
                });
                forgetPlace(index);
                offerUndo(item, index, byKeyboard);
                // El servidor recalcula el plan sin la parada borrada: las que quedan cambian de
                // hora y el refresco las trae.
                await refreshSchedule();
                syncEstimatedCost();
            }, '', (_, error) => setFailure(item, 'remove', error, () => removeStop(item, byKeyboard)));
            await nextTick();
            // La papelera estuvo deshabilitada mientras se guardaba y soltó el foco.
            if (focusWasLost()) rowOf(item)?.querySelector('.stop-remove').focus({ preventScroll: true });
        };

        /* Quitar es de un toque porque se puede deshacer. El botón que tenía el foco se fue con la
           parada: con teclado el foco pasa a «Deshacer», y al cerrar el aviso, a la parada que quedó
           en ese lugar. Si deshacer falla, el aviso vuelve y lo dice. */
        const offerUndo = (item, index, takeFocus, failure = null) => {
            const undoButton = window.planitToast(
                failure
                    ? 'No se pudo volver a poner ' + item.name + '. ' + failure.message
                    : 'Quitaste ' + item.name + '.',
                toastAction(failure || {}, {
                    label: failure ? 'Reintentar' : 'Deshacer',
                    run: () => undoRemoval(item, index),
                    onClose: () => focusStop((planPlaces.value[index] || planPlaces.value.at(-1))?.entryId)
                })
            );
            if (takeFocus && document.activeElement === document.body) undoButton.focus();
        };

        const undoRemoval = (item, index) => {
            save(async () => {
                if (copiesOf(item).some((copy) => !twinsOf(item).has(copy))) {
                    requestNotice.value = item.name + ' ya está en el recorrido.';
                    return;
                }
                const position = positionOfRemoved(item);
                const entry = await itineraryRequest('/restore', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({
                        placeId: item.id,
                        position,
                        visit: visitPayload(item, { description: item.description })
                    })
                });
                removedAfter.delete(item);
                item.entryId = entry.id;
                applyEntry(item, entry);
                planPlaces.value.splice(position, 0, item);
                await refreshSchedule();
                syncEstimatedCost();
                if (document.activeElement === document.body) await focusStop(item.entryId);
            }, 'Probá de nuevo.', (message, { status }) => offerUndo(item, index, true, { message, status }));
        };

        /* [REO] Ranura de inserción bajo el puntero (29-REO, variante B): la primera fila cuyo
           punto medio queda debajo del puntero, o la última si el puntero pasa el final. Las
           filas de todos los grupos de día en orden del DOM son el orden del itinerario, y su
           data-stop-row (entryId) es solo la clave de la fila, no un índice. */
        const slotFromPointer = (clientY) => {
            const panel = itineraryList.value;
            const rows = panel ? panel.querySelectorAll('[data-stop-row]') : [];
            for (let i = 0; i < rows.length; i++) {
                const rect = rows[i].getBoundingClientRect();
                if (clientY < rect.top + rect.height / 2) return i;
            }
            return Math.max(0, rows.length - 1);
        };

        /* [REO] Con la parada levantada, acercar el puntero al borde de arriba o de abajo desplaza
           la página: en celular el recorrido no entra en pantalla y la manija bloquea el scroll,
           así que sin esto no se podía llegar a las paradas que quedaban afuera. Al desplazar
           cambia qué fila hay bajo el puntero quieto, por eso se recalcula la ranura. Devuelve
           la función que lo corta. */
        const EDGE_ZONE = 72;
        const EDGE_MAX_STEP = 14;
        const followEdge = (getPointerY) => {
            let frame = 0;
            const step = () => {
                const y = getPointerY();
                const panel = itineraryList.value;
                if (panel && y !== null && y >= 0 && y <= window.innerHeight) {
                    const limits = panel.getBoundingClientRect();
                    const nearTop = EDGE_ZONE - y;
                    const nearBottom = EDGE_ZONE - (window.innerHeight - y);
                    // Solo mientras quede recorrido por ver: pasado el final no hay dónde soltar.
                    let depth = 0;
                    if (nearTop > 0 && limits.top < EDGE_ZONE) depth = -nearTop;
                    if (nearBottom > 0 && limits.bottom > window.innerHeight - EDGE_ZONE) depth = nearBottom;
                    if (depth !== 0) {
                        const top = Math.round(EDGE_MAX_STEP * depth / EDGE_ZONE) || Math.sign(depth);
                        window.scrollBy({ top, behavior: 'instant' });
                        hoverSlot.value = slotFromPointer(y);
                    }
                }
                frame = window.requestAnimationFrame(step);
            };
            /* Sin esto el navegador "corrige" el scroll cada vez que una fila cambia de lugar y la
               página rebota en vez de avanzar. */
            const root = document.documentElement;
            root.style.overflowAnchor = 'none';
            frame = window.requestAnimationFrame(step);
            return () => {
                window.cancelAnimationFrame(frame);
                root.style.overflowAnchor = '';
            };
        };

        /* [REO] D-1: la manija es el único origen del arrastre. pointerdown sobre el botón más
           setPointerCapture mantiene vivos los movimientos aunque el puntero salga de la
           card, y es la base del táctil (D-8: touch-action none solo acá). saving vuelve la
           manija inerte: sin drag mientras hay un guardado en curso. pointercancel restaura
           como un drop cancelado. */
        const onHandleDown = (event, index) => {
            if (!canReorderStops || saving.value || event.button > 0) return;
            // Permite arrastrar desde la fila/manija, pero no al interactuar con controles.
            const interactive = event.target && event.target.closest ? event.target.closest('a, button, input, select, textarea, label') : null;
            const isHandle = event.target && event.target.closest ? event.target.closest('.drag-handle') : null;
            if (interactive && !isHandle) return;
            // [REO] Con el dedo se arrastra solo desde la manija: levantar la fila entera le
            // robaba el scroll a la página, y en celular el recorrido ocupa toda la pantalla.
            if (event.pointerType === 'touch' && !isHandle) return;
            event.preventDefault();
            event.stopPropagation();
            draggingIndex.value = index;
            hoverSlot.value = index;
            /* [DIS] La captura va en el panel y los listeners en window: una parada que cruza de
               día se remonta en otro <ol>, y con todo colgado de la fila el drag moría ahí. */
            const panel = itineraryList.value;
            /* [REO] La captura es lo que mantiene vivo el drag cuando el puntero sale de la
               card. Con un puntero real siempre está activa al momento del down; con el
               PointerEvent sintético del E2E no lo está y setPointerCapture rechaza, lo que
               mataría el pointerdown entero. Sin captura el drag igual funciona acá: el
               dispatch va sobre la manija y burbujea hasta window. */
            try { panel.setPointerCapture(event.pointerId); } catch (error) { /* sin captura */ }
            let pointerY = null;
            const stopEdgeScroll = followEdge(() => pointerY);
            const onMove = (moveEvent) => {
                pointerY = moveEvent.clientY;
                hoverSlot.value = slotFromPointer(pointerY);
            };
            const detach = () => {
                stopEdgeScroll();
                window.removeEventListener('pointermove', onMove);
                window.removeEventListener('pointerup', onUp);
                window.removeEventListener('pointercancel', onCancel);
            };
            const onUp = () => { detach(); finishDrag(); };
            const onCancel = () => { detach(); cancelDrag(); };
            window.addEventListener('pointermove', onMove);
            window.addEventListener('pointerup', onUp);
            window.addEventListener('pointercancel', onCancel);
        };

        /* [REO] D-12: texto del aria-live mientras se arrastra: nombre de la parada (el lector
             lo nombra, la posición sola no dice qué se movió), ranura destino y total. El hint
             extra solo lo suma el teclado (instrucciones al levantar). */
        const announcePosition = (hint = '') => {
            const from = draggingIndex.value;
            if (from === null) return;
            const item = planPlaces.value[from];
            dragAnnouncement.value = 'Parada ' + (item ? item.name : '')
                + ', posición ' + (hoverSlot.value + 1) + ' de ' + planPlaces.value.length + '.' + hint;
        };

        /** Baja la parada levantada donde estaba. */
        const cancelDrag = () => {
            keyboardDrag = false;
            draggingIndex.value = null;
            hoverSlot.value = null;
            dragAnnouncement.value = 'Reorden cancelado.';
        };

        /* [REO] D-7: al soltar por teclado el foco vuelve a la manija de la fila movida: sin
             esto queda en el body y el siguiente Enter no sabe de qué parada habla. Vue pudo
             remontar la fila (cambió de grupo de día, D-11), así que se busca por data-stop-row
             después del commit y del re-render. */
        const refocusHandle = async (entryId) => {
            if (!entryId) return;
            await nextTick();
            const panel = itineraryList.value;
            const handle = panel
                && panel.querySelector('[data-stop-row="' + entryId + '"] .drag-handle');
            if (handle) handle.focus();
        };

        /* [REO] D-2/D-7: el drop es el mismo commit para puntero y teclado; solo cambia el
             anuncio ("soltada en la posición N") y que el teclado devuelve el foco a la manija
             movida, también cuando no hubo movimiento (from === to). */
        const finishDrag = async () => {
            const from = draggingIndex.value;
            const to = hoverSlot.value;
            const movedEntryId = from !== null && planPlaces.value[from]
                ? planPlaces.value[from].entryId : null;
            const wasKeyboard = keyboardDrag;
            keyboardDrag = false;
            draggingIndex.value = null;
            hoverSlot.value = null;
            if (from === null || to === null || from === to) {
                if (wasKeyboard) await refocusHandle(movedEntryId);
                return;
            }
            dragAnnouncement.value = 'Parada soltada en la posición ' + (to + 1) + '.';
            if (wasKeyboard) {
                await commitReorder(from, to);
                // Mientras se guardaba la manija estuvo deshabilitada y soltó el foco. Si la
                // persona ya siguió con otra cosa, se queda ahí.
                if (document.activeElement === document.body) await refocusHandle(movedEntryId);
                return;
            }
            commitReorder(from, to);
        };

        /* [REO] D-7: la manija es un botón real, así que el teclado vive en su keydown: Enter
             o Espacio levanta y suelta, flechas mueven la ranura (limitada al total de
             paradas) y Escape cancela. Sin drag en curso las flechas y Escape no hacen nada
             (la manija sigue siendo un botón normal), y mientras se guarda la manija está
             deshabilitada: no hay teclas que atender. */
        const onHandleKeydown = (event, index) => {
            if (event.key === 'Enter' || event.key === ' ') {
                event.preventDefault();
                if (draggingIndex.value === null) {
                    keyboardDrag = true;
                    draggingIndex.value = index;
                    hoverSlot.value = index;
                    announcePosition(' Usá las flechas para moverla y Enter para soltar.');
                    refocusHandle(planPlaces.value[index].entryId);
                } else {
                    finishDrag();
                }
                return;
            }
            if (draggingIndex.value === null) return;
            if (event.key === 'ArrowUp' || event.key === 'ArrowDown') {
                event.preventDefault();
                const next = Math.min(Math.max(hoverSlot.value + (event.key === 'ArrowUp' ? -1 : 1), 0), planPlaces.value.length - 1);
                if (next !== hoverSlot.value) {
                    hoverSlot.value = next;
                    announcePosition();
                    // Mover la fila en el DOM le saca el foco a su manija.
                    refocusHandle(planPlaces.value[draggingIndex.value].entryId);
                }
                return;
            }
            if (event.key === 'Escape') {
                cancelDrag();
                refocusHandle(planPlaces.value[index].entryId);
            }
        };

        /* [REO] D-2/D-11: FLIP barato para el commit del drop: mide los tops de las filas que
           persisten, muta el orden y anima el delta al volver. Una fila que cambia de grupo de
           día se remonta (clave nueva en otro <ol>) y no anima, aceptado por la spec.
           prefers-reduced-motion la apaga (D-12). */
        const flipReorder = async (mutate) => {
            const panel = itineraryList.value;
            const reduceMotion = window.matchMedia
                && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
            if (!panel || reduceMotion) { mutate(); return; }
            const before = new Map();
            panel.querySelectorAll('[data-stop-row]').forEach((row) => {
                before.set(row.dataset.stopRow, row.getBoundingClientRect().top);
            });
            mutate();
            await nextTick();
            panel.querySelectorAll('[data-stop-row]').forEach((row) => {
                const previousTop = before.get(row.dataset.stopRow);
                if (previousTop === null || previousTop === undefined) return;
                const delta = previousTop - row.getBoundingClientRect().top;
                if (!delta) return;
                row.style.transition = 'none';
                row.style.transform = 'translateY(' + delta + 'px)';
                requestAnimationFrame(() => {
                    row.style.transition = 'transform 180ms ease';
                    row.style.transform = '';
                });
            });
        };

        /* [REO] D-4: la persistencia es la de siempre: splice optimista (con FLIP, D-2), POST
           /reorder con los entryId en el orden nuevo y rollback si el servidor falla; el mapa
           se redibuja al soltar (D-10) y refreshSchedule trae después las horas derivadas. El aviso
           de un orden que no se guardó dura hasta el próximo cambio. */
        const commitReorder = (from, to) => {
            const previous = [...planPlaces.value];
            const moved = previous[from];
            previous.forEach((stop) => { delete failures.value[draftKey(stop, 'order')]; });
            flipReorder(() => {
                const movedItem = planPlaces.value.splice(from, 1)[0];
                planPlaces.value.splice(to, 0, movedItem);
            });
            const order = planPlaces.value.map(item => item.entryId);
            return save(async () => {
                try {
                    await itineraryRequest('/reorder', {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify(order)
                    });
                } catch (error) {
                    // Sin una respuesta clara no se sabe si se guardó: lo dice el recorrido del servidor.
                    const entries = isRefusal(error) ? null : await itineraryRequest().catch(() => null);
                    const isGone = entries !== null && !entries.some(({ id }) => id === moved.entryId);
                    if (entries) await applyItinerary(entries, isGone);
                    else planPlaces.value = previous;
                    // Alguien quitó la parada: ya lo dijo la lista nueva y no hay nada que reintentar.
                    if (isGone) return;
                    if (planPlaces.value.map((item) => item.entryId).join() !== order.join()) throw error;
                }
                // [SCH] Reordenar vuelve a derivar el horario: el refresco trae las horas nuevas y
                // deja intacto el orden optimista que ya está pintado.
                await refreshSchedule();
                syncEstimatedCost();
            }, '', (_, error) => setFailure(moved, 'order', error, () => {
                const current = planPlaces.value.findIndex(({ entryId }) => entryId === moved.entryId);
                if (current >= 0) return commitReorder(current, Math.min(to, planPlaces.value.length - 1));
            }));
        };

        /* [SURPRISE] "Otra sugerencia" se lleva las paradas de ahora: hay que preguntar si se va
           algo que cargó una persona. Una sugerencia trae hasta tres paradas: si hay más, alguna se
           agregó. La duración siempre viene escrita; es de la persona cuando no es la que le toca
           al lugar. Espeja SurprisePlanServiceImpl.losesWork(). */
        const suggestionLosesWork = computed(() => planPlaces.value.length > 3 || planPlaces.value.some((item) => Boolean(
            item.description || item.timePinned || item.transportModeToNext || item.travelMinutesToNext
            || (item.durationMinutes
                && item.durationMinutes !== effectiveMinutes({ place: scheduleStopOf(item).place }))
        )));
        // Se pide una sola vez: hasta que llega la página nueva el botón queda deshabilitado.
        const suggesting = ref(false);
        const onSuggest = () => { suggesting.value = !suggestionLosesWork.value; };
        const onSuggestConfirmed = (event) => {
            event.target.elements.discardEdits.value = 'true';
            suggesting.value = true;
        };
        window.addEventListener('pageshow', () => { suggesting.value = false; });

        /* La card que toca abrir al llegar: la del formulario que el servidor rechazó, con lo que
           se escribió y el foco en el campo, o la que pide el ancla del link. */
        const openFromTheServer = async () => {
            const rejected = configDialog.value?.dataset;
            if (rejected?.planInvalid === 'true' || rejected?.budgetInvalid === 'true') {
                activeConfigTab.value = rejected.planInvalid === 'true' ? 'datos' : 'presupuesto';
                configRejected = true;
                await nextTick();
                openConfig();
                const panel = document.getElementById('config-' + activeConfigTab.value);
                (panel.querySelector('[aria-invalid="true"]') || panel.querySelector('.field')).focus();
            } else if (participantsDialog.value.dataset.inviteInvalid === 'true') {
                inviteOpen.value = true;
                await nextTick();
                openParticipants();
                document.getElementById('invitation-email')?.focus();
            } else if (window.location.hash === '#join-requests-heading') {
                requestsDialog.value?.showModal();
            } else if (window.location.hash === '#config-roles' && configDialog.value) {
                activeConfigTab.value = 'roles';
                openConfig();
            } else {
                // Al montar, Vue vuelve a dibujar el destino del ancla y se pierde el foco.
                const heading = window.location.hash === '#itinerary-heading' ? '#itinerary-heading, ' : '';
                document.querySelector(heading + '#surprise-notice')?.focus();
            }
        };

        /* En desktop el recorrido tiene scroll propio: mientras quede algo más abajo, el pie de la
           columna lo dice. Mientras está, el margen es su alto: lo que solo él deja afuera no cuenta
           como más recorrido, porque entra apenas se va. */
        const itineraryEnd = ref(null);
        const moreBelow = ref(false);
        let endObserver = null;
        const watchItineraryEnd = () => {
            endObserver?.disconnect();
            endObserver = new IntersectionObserver((changes) => { moreBelow.value = !changes.at(-1).isIntersecting; },
                { root: itineraryList.value, rootMargin: moreBelow.value ? '0px 0px 40px 0px' : '0px' });
            endObserver.observe(itineraryEnd.value);
        };
        watch(moreBelow, watchItineraryEnd, { flush: 'post' });

        onMounted(async () => {
            // Vue saca v-cloak recién después de montar: antes nada tiene layout, así que el mapa no
            // sabe cuánto mide y el diálogo perdía el foco y el salto hasta el error.
            await nextTick();
            openFromTheServer();
            recoverConfig();
            recoverDrafts();
            // El recorrido viene con la página: el mapa no espera al catálogo. Va en su propia tarea:
            // crearlo junto con el resto dejaba la página trabada más tiempo en un celular lento.
            window.setTimeout(initMap);
            watchItineraryEnd();
            syncEstimatedCost();

            loadCatalog();
        });

        /** Los lugares para agregar. Si no llegan lo dice el buscador, que es donde hacen falta. */
        const loadCatalog = async () => {
            catalogLoading.value = true;
            catalogError.value = '';
            try {
                const response = await apiFetch(catalogUrl);
                const catalog = await response.json();
                allPlaces.value = (catalog || []).map(parsePlace).filter(p => p && p.id);
            } catch (error) {
                catalogError.value = error instanceof ApiError && error.status === 401
                    ? error.message
                    : 'No se pudo cargar el listado de lugares.';
            } finally {
                catalogLoading.value = false;
            }
        };

        watch([estimatedTotal, () => planPlaces.value.length], syncEstimatedCost);
        // post: el chip se monta recién cuando el plan vuelve a tener paradas.
        watch(itineraryHeadline, syncItineraryHeadline, { flush: 'post' });
        // El papel dice lo guardado, no la vista previa del arrastre: así sale bien con el botón, con
        // Ctrl+P o desde el menú del navegador.
        const printStops = () => planPlaces.value.map((item) => ({ ...item, place: item }));
        markPrintOverlaps(printStops(), planDate.value);
        watch(planPlaces, () => {
            renderPrintSheet(printStops(), transportMode, planDate.value);
        }, { deep: true });
        // Los pines y la línea siguen al orden visible: el guardado o, durante el arrastre, el de la
        // vista previa.
        watch(displayPlaces, () => { if (map) renderStops(); }, { deep: true });
        watch([addPlaceOpen, availablePlaces], () => { if (map) renderCatalog(); });
        // Los globos son del mapa y no de la plantilla: el bloqueo de un guardado se les pasa a mano.
        watch(saving, (busy) => { pinButtons.forEach((button) => { button.disabled = busy; }); });
        // Agregar, quitar o reordenar cambia el recorrido y el mapa lo vuelve a mostrar entero,
        // aunque alguien lo haya movido; cambiar un horario o arrastrar sin soltar, no.
        watch(() => planPlaces.value.map(p => p.entryId).join(), () => { if (map) frameStops(); });

        return {
            planPlaces, selectedStop, selectedConflicts, requestError, requestNotice, saving,
            inviteOpen, addPlaceOpen, addPlaceToggle, placeQuery, placeResults, matchingPlaces, shownPlaces,
            pickerStatus, catalogError, loadCatalog, addNotice,
            configDialog, openConfig, activeConfigTab, pendingConfig, CLOSE_CONFIG, keepConfigButton,
            configRecovered, onConfigInput, onConfigFocus, onConfigSubmit, closeConfig, onConfigClosed,
            selectConfigTab, discardConfigChanges, keepConfigChanges, onConfigTabKeydown,
            bannedDialog, bannedTrigger, openBanned,
            participantsDialog, openParticipants, requestsDialog, openRequests,
            placeDialog, dayGroups, dayCount, directionsUrl, itineraryList,
            dragSummary,
            dragAnnouncement, conflictAnnouncement, canReorderStops, planDate, defaultModeLabel, LEG_ICONS,
            planHeading, nameInput, renameButton, renaming, nameDraft, startRename, cancelRename, saveName,
            noticeBox, errorBox, itineraryNotice, itineraryNoticeBox, ...privateShare, categoryStyle, suggestionLosesWork, suggesting, onSuggest,
            onSuggestConfirmed,
            getCategoryLabel, costLabel, iconHtml, categoryIconHtml, showPlace, updateEntry,
            formatDate, onPlaceClosed, setDraft, fieldValue, updateDuration, onFieldLeft, releaseSchedule, released,
            saveStatus, saveAnnouncement, failureOf, failuresOf, retryFailure, planUrl, itineraryEnd, moreBelow, addPlace,
            removePlace, onHandleDown, onHandleKeydown
        };
    }
}).component('ErrorText', ErrorText).component('SaveFailure', SaveFailure).mount('#plan-app');
initReadMore(document.querySelector('[data-plan-description]'), 'plan-description-clamp');
initBudgetDescription();
