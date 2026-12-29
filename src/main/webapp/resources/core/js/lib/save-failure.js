/**
 * Los avisos de lo que no se pudo guardar (plans/detail.html), como componentes de Vue. El texto
 * siempre se inserta como texto.
 */
import { SIGN_IN_AGAIN, signInUrl } from './api.js';
import t from '../texts/plan.js';

const { h } = Vue;

/** Un mensaje de error. El de la sesión vencida trae el link para entrar y volver a `returnTo`. */
export const ErrorText = {
    props: { text: String, returnTo: String },
    render() {
        const [before, after] = this.text.split(SIGN_IN_AGAIN);
        if (after === undefined) return h('span', before);
        return h('span', [
            before,
            h('a', { class: 'link', href: signInUrl(this.returnTo) }, SIGN_IN_AGAIN),
            after
        ]);
    }
};

/**
 * Un cambio que no se guardó, con el botón para resolverlo: `retry` lo manda otra vez y `fix` lleva
 * al campo. Mientras se reintenta el botón sigue en su lugar, así no se pierde el foco.
 */
export const SaveFailure = {
    props: { failure: Object, textId: String, returnTo: String, fixable: Boolean },
    emits: ['retry', 'fix'],
    render() {
        const { failure } = this;
        if (!failure) return null;
        const button = (label, event) => h('button', {
            type: 'button',
            class: 'btn-app btn-app--sm btn-app--neutral',
            'aria-disabled': failure.retrying ? 'true' : null,
            onClick: () => this.$emit(event, failure)
        }, label);
        return h('div', { class: 'save-failure' }, [
            h('p', { id: this.textId, role: 'alert' }, failure.retrying
                ? t.saving
                : [h(ErrorText, { text: failure.text, returnTo: this.returnTo })]),
            failure.retry ? button(t.retry, 'retry') : null,
            this.fixable && failure.invalid ? button(t.fix, 'fix') : null
        ]);
    }
};
