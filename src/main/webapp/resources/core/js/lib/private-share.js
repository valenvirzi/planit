/**
 * Compartir un plan privado pregunta antes: quien reciba el link va a necesitar cuenta y aprobación,
 * y quien lo manda tiene que saberlo. share-plan.js avisa con el evento `share-plan`, que se cancela
 * mientras el plan sea privado; el diálogo está en plans/detail.html.
 */
import { ApiError, apiFetch } from './api.js';

const { ref, nextTick } = Vue;

/** `onPublished` pone al día lo que la página ya decía de la visibilidad. */
export function usePrivateShare({ startsPublic, publishUrl, onPublished }) {
    const planIsPublic = ref(startsPublic);
    const shareDialog = ref(null);
    const shareNowButton = ref(null);
    const shareError = ref('');
    const publishing = ref(false);
    let share = null;

    const onShare = (event) => {
        if (planIsPublic.value) return;
        event.preventDefault();
        share = event.detail.share;
        shareError.value = '';
        shareDialog.value.showModal();
    };

    /* El menú del sistema y el portapapeles piden un gesto: salen del mismo clic. El diálogo se
       cierra antes, porque detrás de él nada se puede seleccionar para copiar, y el foco vuelve a
       "Compartir", que es donde se lee "Link copiado". */
    const shareNow = () => {
        shareDialog.value.close();
        share();
    };

    const publishAndShare = async () => {
        if (publishing.value) return;
        publishing.value = true;
        shareError.value = '';
        try {
            await apiFetch(publishUrl, { method: 'POST' });
        } catch (error) {
            shareError.value = 'El plan sigue siendo privado. '
                + (error instanceof ApiError ? error.message : 'Probá de nuevo.');
            return;
        } finally {
            publishing.value = false;
        }
        planIsPublic.value = true;
        onPublished();
        window.planitToast('El plan ahora es público.');
        if (!shareDialog.value.open) return;
        // Con la red lenta el permiso de aquel clic ya venció: queda un botón para compartir.
        if (navigator.userActivation?.isActive === false) {
            await nextTick();
            shareNowButton.value.focus();
            return;
        }
        shareNow();
    };

    return {
        planIsPublic, shareDialog, shareNowButton, shareError, publishing, onShare, shareNow, publishAndShare,
        // El botón dice lo que va a pasar: el menú del sistema o el portapapeles.
        opensShareSheet: Boolean(navigator.share)
    };
}
