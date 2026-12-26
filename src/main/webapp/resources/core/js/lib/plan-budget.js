import { initReadMore } from './read-more.js';

/** Collapse budget notes only when their rendered text exceeds one line. */
export function initBudgetDescription() {
    initReadMore(document.querySelector('[data-budget-description]'), 'plan-budget-notes--collapsed');
}
