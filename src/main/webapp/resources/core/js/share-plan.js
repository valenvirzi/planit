document.addEventListener('click', (event) => {
  const button = event.target.closest('[data-share-plan]');
  if (!button) return;
  event.preventDefault();
  const url = button.dataset.shareUrl;
  if (!url) return;
  // La URL publica sale de <meta name="public-base-url"> (PUBLIC_BASE_URL en el servidor):
  // detras de ngrok el link que hay que compartir no es el host que ve el navegador.
  const base =
    document.querySelector('meta[name="public-base-url"]')?.content || window.location.origin;
  const absoluteUrl = new URL(url, base).href;
  const share = () => shareLink(absoluteUrl, button);
  // Quien tenga algo que decir antes cancela el evento y llama a share() desde su propio clic: el
  // menu del sistema y el portapapeles necesitan el gesto (lib/private-share.js).
  const asked = new CustomEvent('share-plan', { bubbles: true, cancelable: true, detail: { share } });
  if (button.dispatchEvent(asked)) share();
});

function shareLink(absoluteUrl, button) {
  // Solo la URL: con title o text en el payload, WhatsApp y compañía concatenan ese texto
  // antes del link en el mensaje. La descripcion del plan ya la muestra la tarjeta OG del
  // preview, asi que cualquier texto extra es redundancia.
  if (navigator.share) {
    navigator.share({ url: absoluteUrl }).catch((error) => {
      if (error.name !== 'AbortError') copyLink(absoluteUrl, button);
    });
    return;
  }
  copyLink(absoluteUrl, button);
}

// El texto nuevo del botón no se anuncia, y en los de solo ícono lo tapa el aria-label: el aviso va
// aparte. La región existe desde la carga porque una que nace con el texto puesto no se lee.
const copyStatus = document.createElement('p');
copyStatus.className = 'sr-only';
copyStatus.setAttribute('role', 'status');
document.body.append(copyStatus);

// Camino para navegadores sin portapapeles asíncrono. Devuelve si se copió: execCommand no lanza.
function copyWithSelection(url) {
  const focused = document.activeElement;
  const input = document.createElement('input');
  input.value = url;
  input.style.position = 'fixed';
  input.style.opacity = '0';
  document.body.appendChild(input);
  input.select();
  const copied = document.execCommand('copy');
  input.remove();
  focused?.focus({ preventScroll: true });
  return copied;
}

async function copyLink(url, button) {
  try {
    await navigator.clipboard.writeText(url);
  } catch {
    if (!copyWithSelection(url)) {
      window.planitToast(`No se pudo copiar el link. Copialo desde acá: ${url}`);
      return;
    }
  }
  // Se guardan los nodos, no el texto: el ícono es un <svg> y con textContent no volvía. Un
  // segundo click mientras dice "Link copiado" no pisa el contenido original.
  if (button.dataset.shareCopied) return;
  const original = [...button.childNodes];
  button.dataset.shareCopied = 'true';
  button.textContent = 'Link copiado';
  copyStatus.textContent = 'Link copiado';
  setTimeout(() => {
    button.replaceChildren(...original);
    copyStatus.textContent = '';
    delete button.dataset.shareCopied;
  }, 2000);
}
