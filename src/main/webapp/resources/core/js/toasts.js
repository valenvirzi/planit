import t from './texts/layout.js';

(function () {
  const region = document.createElement('div');
  region.className = 'planit-toasts';
  region.setAttribute('aria-live', 'polite');
  region.setAttribute('aria-relevant', 'additions');
  document.body.appendChild(region);

  /* `action` suma un botón al aviso, que entonces dura más para dar tiempo a usarlo:
     `{ label, run, onClose }`. `onClose` corre si se cierra sin usarlo y con el foco adentro: quien
     lo pidió decide adónde vuelve. Devuelve ese botón. */
  const DURATION = 6000;
  const ACTION_DURATION = 12000;
  function show(message, action = null) {
    if (!message) return null;
    const toast = document.createElement('div');
    toast.className = 'planit-toast';
    toast.setAttribute('role', 'status');
    const text = document.createElement('span');
    text.textContent = message;
    const close = document.createElement('button');
    close.type = 'button';
    // Un <svg> creado con createElement no se dibuja: necesita su namespace.
    const svgNode = (tag, attributes) => {
      const node = document.createElementNS('http://www.w3.org/2000/svg', tag);
      Object.entries(attributes).forEach(([name, value]) => node.setAttribute(name, value));
      return node;
    };
    const icon = svgNode('svg', {
      viewBox: '0 0 24 24', width: '20', height: '20', fill: 'none', stroke: 'currentColor',
      'stroke-width': '2', 'stroke-linecap': 'round', 'aria-hidden': 'true'
    });
    icon.append(svgNode('path', { d: 'M18 6 6 18M6 6l12 12' }));
    close.append(icon);
    close.setAttribute('aria-label', t.closeNotice);
    const progress = document.createElement('div');
    progress.className = 'planit-toast-progress';
    progress.setAttribute('aria-hidden', 'true');
    const actionButton = document.createElement('button');
    if (action) {
      actionButton.type = 'button';
      actionButton.className = 'planit-toast-action';
      actionButton.textContent = action.label;
    }
    toast.append(text, ...(action ? [actionButton] : []), close, progress);
    region.appendChild(toast);
    const animation = progress.animate(
      [{ transform: 'scaleX(0)' }, { transform: 'scaleX(1)' }],
      { duration: action ? ACTION_DURATION : DURATION, easing: 'linear', fill: 'forwards' }
    );
    const dismiss = () => {
      const hadFocus = toast.contains(document.activeElement);
      animation.cancel();
      toast.remove();
      return hadFocus;
    };
    let hovered = false;
    const syncPlayback = () => {
      if (hovered || toast.contains(document.activeElement)) animation.pause();
      else animation.play();
    };
    animation.finished.then(() => toast.remove()).catch(() => {});
    close.addEventListener('click', () => { if (dismiss()) action?.onClose?.(); });
    actionButton.addEventListener('click', () => { dismiss(); action.run(); });
    toast.addEventListener('mouseenter', () => { hovered = true; syncPlayback(); });
    toast.addEventListener('mouseleave', () => { hovered = false; syncPlayback(); });
    toast.addEventListener('focusin', syncPlayback);
    toast.addEventListener('focusout', () => queueMicrotask(syncPlayback));
    syncPlayback();
    return action ? actionButton : null;
  }
  window.planitToast = show;
  document.querySelectorAll('[data-toast]').forEach(node => {
    show(node.textContent.trim());
    node.remove();
  });
  const url = new URL(window.location.href);
  const messages = {
    passwordChanged: t.passwordChanged,
    saved: t.settingsSaved
  };
  let consumed = false;
  Object.entries(messages).forEach(([key, message]) => {
    if (url.searchParams.get(key) === 'true') {
      show(message);
      url.searchParams.delete(key);
      consumed = true;
    }
  });
  if (consumed) history.replaceState(history.state, '', url.pathname + url.search + url.hash);
})();
