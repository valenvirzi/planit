/**
 * The plan detail view: map, itinerary and catalogue, extracted from
 * WEB-INF/templates/pages/plans/detail.html (docs/guide-js.md R4).
 *
 * The page hands this module four values through `window.PLAN_DETAIL_SEED` (see the
 * bootstrap script in the template): a module cannot read Thymeleaf, and the two lists are
 * object graphs that a data-* attribute cannot carry without a serializer.
 */
import { apiFetch } from '../lib/api.js';
import { categoryColor } from '../lib/category-colors.js';
import { categoryLabel } from '../lib/category-labels.js';
import { initBudgetDescription } from '../lib/plan-budget.js';
import { el } from '../lib/dom.js';
import { letOneFingerScroll } from '../lib/map-gestures.js';
import {
    MAX_VISIT_MINUTES,
    MIN_VISIT_MINUTES,
    formatClock,
    formatDate,
    formatDuration,
    itineraryHeadline as headlineOf,
    scheduleStops
} from '../lib/plan-schedule.js';
import {
    buildMarker,
    categoryIconHtml,
    categoryIconNode,
    directionsLink,
    directionsUrl
} from '../lib/places-map.js';
import { renderPrintSheet } from '../lib/print-sheet.js';

const { createApp, ref, computed, onMounted, nextTick, watch } = Vue;
const seed = window.PLAN_DETAIL_SEED || {};
const nameUrl = seed.nameUrl || '';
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
        id: target.id || p.placeId,
        name: target.name || 'Sin nombre',
        category,
        // [MAPS] La direccion viaja en el modelo para armar el "Como llegar" de la ficha,
        // el popup y la lista del itinerario (el dataset trae direccion y coordenada
        // desfasadas, asi que el link usa el texto).
        address: target.address,
        // Sin fecha el plan no guarda la duración de cada parada: vale la típica del lugar.
        defaultDurationMinutes: target.defaultDurationMinutes ?? null,
        latitude: target.latitude ?? target.lat,
        longitude: target.longitude ?? target.lng
    };
};

const money = (value) => Number(value || 0).toLocaleString('es-AR', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
});

/* Precio visible al usuario: los lugares gratuitos dicen "Gratis" y el resto viaja con el
   simbolo. Cuando se indico gente, multiplica: "$12.000 × 2". El select de alta y las paradas
   del itinerario usan la misma etiqueta. */
const costLabel = (value) => {
    const cost = Number(value) || 0;
    const label = cost === 0 ? 'Gratis' : '$' + money(cost);
    return budgetPeople > 1 ? label + ' × ' + budgetPeople : label;
};

const hasCoordinates = (place) => place.latitude != null && place.longitude != null;

/* El encuadre del mapa. El margen de arriba a la izquierda esquiva los botones de zoom y el
   acercamiento tiene tope: con una sola parada, o varias en la misma cuadra, no hay área que
   ajustar y el mapa se iba al detalle de la calle. Sin paradas se ve la ciudad, no el catálogo:
   un lugar cargado lejos no tiene que alejar el mapa de nadie. */
const FRAME = { paddingTopLeft: [60, 44], paddingBottomRight: [44, 44], maxZoom: 16, animate: false };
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
            .map((entry, index) => parsePlace({ ...entry, travelMinutesToNext: seed.travelMinutes?.[index] }))
            .filter(p => p && p.id));
        // [SCH] Fecha de la jornada inicial: una parada que cae en ella no repite la fecha en la
        // lista, y las que se corren a otro día sí la muestran.
        const planDate = ref(seed.planDate || '');

        const selectedPlaceId = ref(null);
        const selectedEntry = ref(null);
        const requestError = ref('');
        const requestNotice = ref('');
        // Cuántos cambios faltan guardar, contando el que está viajando; ver save().
        const pendingSaves = ref(0);
        const saving = computed(() => pendingSaves.value > 0);
        const placeDialog = ref(null);
        // [STD] La configuración del plan y los miembros baneados son cards centradas: se abren
        // desde la cabecera y desde Participantes, sin navegar ni sumar scroll a la página.
        const configDialog = ref(null);
        const openConfig = () => configDialog.value.showModal();
        const bannedDialog = ref(null);
        // [STD-009] bannedTrigger devuelve el foco al botón de Participantes al cerrar el diálogo.
        const bannedTrigger = ref(null);
        const openBanned = () => bannedDialog.value.showModal();
        // [STD] Solicitudes y Participantes son cards resumen: el contenido completo se abre en
        // una card centrada (la notificación de solicitudes abre la misma card).
        const participantsDialog = ref(null);
        const openParticipants = () => participantsDialog.value.showModal();
        const requestsDialog = ref(null);
        const openRequests = () => requestsDialog.value.showModal();
        // [STD] 25-STD: los dos paneles plegables (invitar, agregar lugar) arrancan cerrados
        // para que la vista base no pinte formularios ni consuma scroll.
        const inviteOpen = ref(false);
        const addPlaceOpen = ref(false);

        /* [SORPRENDME] Editar el título del plan sorpresa en el lugar. El h2 lo pinta el servidor:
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
                    configDialog.value.querySelector('[name="name"]').value = name;
                    const printTitle = document.querySelector('.print-sheet-title');
                    if (printTitle) printTitle.textContent = name;
                }
                // Si mientras tanto se escribió otro nombre, el campo sigue abierto con ese.
                if (renaming.value && nameDraft.value.trim() === name) await cancelRename();
            }, 'No se pudo cambiar el nombre.');
        };

        /* En celular la ficha queda varias pantallas arriba del recorrido, que es donde se hace
           la accion: sin esto un alta rechazada no mostraba nada. En desktop ya esta a la vista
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
        };

        /* Todo lo que escribe pasa por acá, y los cambios viajan de a uno y en el orden en que se
           hicieron: el siguiente sale cuando el anterior terminó, también si falló, y así ninguno
           se arma con datos viejos ni pisa a otro. Mientras tanto la lista queda bloqueada a la
           vista (saving); lo que se escribe en la ficha o en el nombre espera su turno. */
        let lastSave = Promise.resolve();
        const save = (change, failure) => {
            clearNotices();
            // Una parada levantada sin soltar todavía no es un cambio, y no convive con otro.
            if (draggingIndex.value !== null) cancelDrag();
            pendingSaves.value++;
            lastSave = lastSave
                .then(change)
                .catch((error) => { requestError.value = error.status ? error.message : failure; })
                .finally(() => { pendingSaves.value--; });
            return lastSave;
        };
        // Salir con un cambio sin guardar lo perdería: el navegador pregunta antes.
        window.addEventListener('beforeunload', (event) => { if (saving.value) event.preventDefault(); });

        /* El servidor recalcula el plan entero después de cada cambio de horario, de un reorden o
           de una baja: copiar solo los cuatro campos del horario sobre las paradas ya presentes
           evita reemplazar el array y perder el orden optimista de la UI. Va siempre después de un
           cambio que el servidor ya guardó: si falla, no lo deshace ni lo da por perdido. */
        const refreshSchedule = async () => {
            let entries;
            try { entries = await itineraryRequest(); } catch (error) {
                requestError.value = error.status === 401
                    ? error.message
                    : 'El cambio se guardó, pero no se pudo actualizar el horario. Recargá la página.';
                return;
            }
            if (!Array.isArray(entries)) return;
            const byId = new Map(planPlaces.value.map(p => [p.entryId, p]));
            const ordered = [];
            entries.forEach((entry) => {
                const item = byId.get(entry.id);
                if (!item) return;
                item.visitDate = entry.visitDate;
                item.visitTime = entry.visitTime;
                item.durationMinutes = entry.durationMinutes;
                item.timePinned = entry.timePinned === true;
                item.travelMinutesToNext = entry.travelMinutesToNext ?? null;
                item.transportModeToNext = entry.transportModeToNext || '';
                if (entry.estimatedCost != null) item.estimatedCost = Number(entry.estimatedCost);
                ordered.push(item);
            });
            // Conserva el orden devuelto por el servidor y agrega cualquier entrada local no presente.
            if (ordered.length === planPlaces.value.length) {
                planPlaces.value = ordered;
            } else if (ordered.length > 0) {
                const seen = new Set(ordered.map(p => p.entryId));
                planPlaces.value = ordered.concat(planPlaces.value.filter(p => !seen.has(p.entryId)));
            }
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

        /* [REO] Las paradas del reacomodo: el item del preview cuando lo hay (horas derivadas
           del espejo), si no el item real del servidor. Cada una lleva su índice plano (para
           eliminar), su posición visible (numeración) y las marcas del drag. */
        const displayStops = computed(() => {
            const schedule = previewSchedule.value;
            return displayPlaces.value.map((pair, position) => {
                const slot = schedule ? schedule[position] : null;
                const item = slot
                    ? { ...pair.item, visitDate: slot.date, visitTime: formatClock(slot.startMinutes) }
                    : pair.item;
                const isDragged = draggingIndex.value !== null && pair.index === draggingIndex.value;
                return {
                    item,
                    planIndex: pair.index,
                    position,
                    isDragged,
                    dimmed: draggingIndex.value !== null && !isDragged,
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

        const dayCount = computed(() => dayGroups.value.length);

        /* [SURPRISE] Costo por persona de todo el recorrido en vivo: el precio de cada lugar
           mas el traslado de cada tramo hacia la parada siguiente (el ultimo no tiene destino,
           asi que no suma). El servidor valida el tope al agregar con la misma cuenta; acá se
           muestra y se avisa cuando queda por encima del presupuesto. */
        const estimatedTotal = computed(() => {
            const stops = planPlaces.value;
            let total = 0;
            for (let i = 0; i < stops.length; i++) {
                total += Number(stops[i].estimatedCost) || 0;
                if (i + 1 < stops.length) {
                    total += travelCostOf(stops[i].transportModeToNext);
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
            cost.textContent = money(estimatedTotal.value);
            // El multiplicador de personas solo viaja si el server lo renderizo (gente > 1).
            const peopleTotal = document.getElementById('itinerary-estimated-total');
            if (peopleTotal) peopleTotal.textContent = money(estimatedTotal.value * (budgetPeople || 1));
            const amount = overBudgetAmount.value;
            if (over) over.hidden = !(amount > 0);
            if (overAmount) overAmount.textContent = money(amount);
        };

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
        const drawPin = (layer, place, { stopNumber = null, shift = 0 } = {}) => {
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
                // la coordenada, que el dataset trae desfasada), con el nombre delante para
                // desambiguar; mismo criterio que el resto.
                el('br'),
                directionsLink(place, { class: 'link mt-1 inline-block py-1 font-medium' })
            ]);
            const marker = buildMarker(place, { badge, shift, popupAnchor: [shift, 0] })
                .addTo(layer).bindPopup(popup);
            // Leaflet hace del pin un botón enfocable, pero sin nombre.
            marker.getElement()?.setAttribute(
                'aria-label',
                (stopNumber ? 'Parada ' + stopNumber + ': ' : '') + place.name
            );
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
        const renderCatalog = () => {
            catalogLayer.clearLayers();
            if (!addPlaceOpen.value) return;
            availablePlaces.value.filter(hasCoordinates).forEach((place) => drawPin(catalogLayer, place));
        };

        /** Encuadra las paradas del plan, y nada más que ellas. */
        const frameStops = () => {
            const points = planPlaces.value.filter(hasCoordinates).map(p => [p.latitude, p.longitude]);
            // Al imprimir el tablero no se dibuja y el mapa mide 0: no hay donde ajustar nada.
            const fits = points.length > 0 && map.getSize().x > 0;
            framing = true;
            if (fits) map.fitBounds(points, FRAME);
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

        const showPlace = async (item) => {
            clearNotices();
            // La ficha lee lo guardado: con un cambio en viaje mostraría, y repetiría al editar, lo
            // de antes.
            await lastSave;
            try {
                const entries = await itineraryRequest();
                const entry = entries.find(candidate => candidate.id === item.entryId);
                if (!entry) throw new Error('Este lugar ya no pertenece al plan. Recargá la página.');
                // La ficha muestra el horario ya formateado: el rango, la duración y el día se
                // calculan acá, igual que en la lista, y no en el template.
                selectedEntry.value = { ...entry, ...describeStop(entry) };
                drafts.value = {};
                durationRejected.value = false;
                // [MERGE] El spread de describeStop (feature) y el nextTick de main (DIS-B04) no
                // se pisan: el nextTick va después de montar selectedEntry, que es lo que el
                // <template v-if> necesita para renderizar antes de showModal.
                await nextTick();
                if (!placeDialog.value.open) placeDialog.value.showModal();
            } catch (error) { requestError.value = error.message || 'No se pudo consultar el lugar.'; }
        };

        /* Lo escrito en la ficha y todavía sin guardar, por campo. Cada respuesta del servidor
           vuelve a pintar la ficha entera: sin esto borraba lo que se estaba escribiendo. */
        const drafts = ref({});
        const fieldValue = (field) => drafts.value[field] ?? selectedEntry.value[field] ?? '';
        // El último valor confirmado de cada campo: los intermedios que no llegaron a salir (al
        // teclear una hora hay uno por dígito) no viajan.
        const confirmed = {};

        /* El PUT reemplaza los campos del horario, así que el payload viaja completo: el
           campo editado y los otros tal como están. Los dos de fecha y hora solo se repiten
           si la parada está fijada a mano o si se está editando justamente uno de ellos; si no,
           van en null para que cambiar solo la duración no convierta una parada derivada en una
           fijada. El traslado fijo no tiene pin: viaja como está, y vaciarlo lo devuelve al
           cálculo (null en el servidor). Se arma recién al salir, con lo que dejó el cambio
           anterior. */
        const schedulePayload = (entry, field, value) => {
            const editsSchedule = field === 'visitDate' || field === 'visitTime';
            const keepsSchedule = entry.timePinned || editsSchedule;
            return {
                durationMinutes: field === 'durationMinutes'
                    ? (value === '' ? null : Number(value))
                    : (entry.durationMinutes ?? null),
                transportModeToNext: entry.transportModeToNext || null,
                travelMinutesToNext: field === 'travelMinutesToNext'
                    ? (value === '' ? null : Number(value))
                    : (entry.travelMinutesToNext ?? null),
                visitDate: field === 'visitDate'
                    ? (value || null)
                    : (keepsSchedule ? (entry.visitDate || null) : null),
                visitTime: field === 'visitTime'
                    ? (value || null)
                    : (keepsSchedule ? (entry.visitTime || null) : null)
            };
        };

        const updateEntry = (field, value) => {
            const entry = selectedEntry.value;
            confirmed[field] = value;
            save(async () => {
                if (confirmed[field] !== value) return;
                try {
                    const updated = await itineraryRequest('/' + entry.id, {
                        method: 'PUT',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify(schedulePayload(entry, field, value))
                    });
                    Object.assign(entry, updated);
                } finally {
                    // Guardado o rechazado, el campo muestra lo que quedó en el servidor, salvo que
                    // ya tenga algo más nuevo.
                    if (drafts.value[field] === value) delete drafts.value[field];
                }
                // Fijar una parada corre las siguientes: sin este refresco la lista muestra las
                // horas viejas hasta recargar la página.
                await refreshSchedule();
                Object.assign(entry, describeStop(entry));
                syncEstimatedCost();
            }, 'No se pudo actualizar el lugar.');
        };

        /* La duración que no se puede guardar queda escrita en el campo, con el aviso al lado, y no
           llega al servidor. Vaciar el campo es válido y vuelve a la duración del lugar. */
        const durationRejected = ref(false);
        const updateDuration = (event) => {
            const { value, validity } = event.target;
            const minutes = Number(value);
            const valid = !validity.badInput && (value === '' || (
                Number.isInteger(minutes) && minutes >= MIN_VISIT_MINUTES && minutes <= MAX_VISIT_MINUTES
            ));
            durationRejected.value = !valid;
            if (valid) updateEntry('durationMinutes', value);
        };

        const addPlace = () => {
            const place = allPlaces.value.find(p => p.id === selectedPlaceId.value);
            if (saving.value || !place) return;
            // El servidor rechaza el alta cuando el nuevo total pasa el presupuesto por más de
            // $2.000: el plan queda como estaba y el mensaje viaja al alert rojo.
            save(async () => {
                const entry = await itineraryRequest('?placeId=' + place.id, { method: 'POST' });
                planPlaces.value.push({
                    ...place,
                    entryId: entry.id,
                    description: entry.description,
                    visitDate: entry.visitDate,
                    visitTime: entry.visitTime,
                    durationMinutes: entry.durationMinutes,
                    timePinned: entry.timePinned === true,
                    transportModeToNext: entry.transportModeToNext || '',
                    travelMinutesToNext: entry.travelMinutesToNext ?? null,
                    estimatedCost: Number(entry.estimatedCost ?? place.estimatedCost ?? 0)
                });
                // Mientras se agregaba este, ya se pudo haber elegido el siguiente.
                if (selectedPlaceId.value === place.id) selectedPlaceId.value = null;
                await refreshSchedule();
                syncEstimatedCost();
                if (overBudgetAmount.value > 0) {
                    requestNotice.value = 'Se agregó «' + place.name + '». El itinerario queda $'
                        + money(overBudgetAmount.value)
                        + ' sobre tu presupuesto de $' + money(budgetMaximum) + '.';
                }
            }, 'No se pudo agregar el lugar.');
        };

        const removePlace = (index) => {
            if (saving.value) return;
            const { entryId } = planPlaces.value[index];
            save(async () => {
                await itineraryRequest('/' + entryId, { method: 'DELETE' });
                planPlaces.value = planPlaces.value.filter(p => p.entryId !== entryId);
                // El servidor recalcula el plan sin la parada borrada: las que quedan cambian de
                // hora y el refresco las trae.
                await refreshSchedule();
                syncEstimatedCost();
            }, 'No se pudo eliminar el lugar.');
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
           se redibuja al soltar (D-10) y refreshSchedule trae después las horas derivadas. */
        const commitReorder = (from, to) => {
            const previous = [...planPlaces.value];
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
                } catch (error) { planPlaces.value = previous; throw error; }
                // [SCH] Reordenar vuelve a derivar el horario: el refresco trae las horas nuevas y
                // deja intacto el orden optimista que ya está pintado.
                await refreshSchedule();
                syncEstimatedCost();
            }, 'No se pudo reordenar.');
        };

        onMounted(async () => {
            // Vue saca v-cloak recién después de montar: antes nada tiene layout, así que el mapa no
            // sabe cuánto mide y el diálogo perdía el foco y el salto hasta el error.
            await nextTick();
            if (configDialog.value?.dataset.planInvalid === 'true') {
                openConfig();
                configDialog.value.querySelector('[aria-invalid="true"]')?.focus();
            }
            if (configDialog.value?.dataset.budgetInvalid === 'true') {
                openConfig();
                document.getElementById('config-presupuesto')?.scrollIntoView({ block: 'start' });
            }
            // El recorrido viene con la página: el mapa no espera al catálogo.
            initMap();
            syncEstimatedCost();

            try {
                const response = await apiFetch(catalogUrl);
                const catalog = await response.json();
                allPlaces.value = (catalog || []).map(parsePlace).filter(p => p && p.id);
            } catch (error) {
                allPlaces.value = [];
                requestError.value = error.status === 401
                    ? error.message
                    : 'No se pudo cargar el listado de lugares.';
            }
        });

        watch([estimatedTotal, () => planPlaces.value.length], syncEstimatedCost);
        // post: el chip se monta recién cuando el plan vuelve a tener paradas.
        watch(itineraryHeadline, syncItineraryHeadline, { flush: 'post' });
        // El papel dice lo guardado, no la vista previa del arrastre: así sale bien con el botón, con
        // Ctrl+P o desde el menú del navegador.
        watch(planPlaces, (places) => {
            renderPrintSheet(places.map((item) => ({ ...item, place: item })), transportMode);
        }, { deep: true });
        // Los pines y la línea siguen al orden visible: el guardado o, durante el arrastre, el de la
        // vista previa.
        watch(displayPlaces, () => { if (map) renderStops(); }, { deep: true });
        watch([addPlaceOpen, availablePlaces], () => { if (map) renderCatalog(); });
        // Agregar, quitar o reordenar cambia el recorrido y el mapa lo vuelve a mostrar entero,
        // aunque alguien lo haya movido; cambiar un horario o arrastrar sin soltar, no.
        watch(() => planPlaces.value.map(p => p.entryId).join(), () => { if (map) frameStops(); });

        return {
            allPlaces, planPlaces, selectedPlaceId, selectedEntry, requestError, requestNotice, saving,
            inviteOpen, addPlaceOpen,
            configDialog, openConfig, bannedDialog, bannedTrigger, openBanned,
            participantsDialog, openParticipants, requestsDialog, openRequests,
            placeDialog, availablePlaces, dayGroups, dayCount, directionsUrl, itineraryList,
            dragSummary,
            dragAnnouncement, canReorderStops,
            planHeading, nameInput, renameButton, renaming, nameDraft, startRename, cancelRename, saveName,
            noticeBox, errorBox, categoryStyle,
            getCategoryLabel, costLabel, iconHtml, categoryIconHtml, showPlace, updateEntry,
            drafts, fieldValue, durationRejected, updateDuration, addPlace,
            removePlace, onHandleDown, onHandleKeydown
        };
    }
}).mount('#plan-app');
initBudgetDescription();
