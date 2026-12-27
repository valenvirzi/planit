/**
 * The one request path for view-layer JavaScript. See docs/guide-js.md R6.
 *
 * Writing `fetch` by hand in each page cost us the same three things every time:
 * the CSRF header spelled out from two <meta> tags, a bare status number where the
 * user needed a sentence, and -- the one that actually bit -- an expired session
 * that answers /api/* with the login page and HTTP 200. The caller then reads
 * HTML as JSON, the parse error reaches the screen, and nothing says "log in".
 */

/** `status` es el de la respuesta, o 0 cuando no hubo ninguna (sin conexión). */
export class ApiError extends Error {
  constructor(message, status, options) {
    super(message, options);
    this.name = 'ApiError';
    this.status = status;
  }
}

/** Así termina el mensaje de una sesión vencida: quien lo muestra puede volverlo un link. */
export const SIGN_IN_AGAIN = 'Iniciá sesión de nuevo';

/** El login que, al entrar, vuelve a `path`: esta página si no se dice otra. */
export function signInUrl(path = window.location.pathname + window.location.search) {
  return '/auth/login?redirect=' + encodeURIComponent(path);
}

export function csrfToken() {
  // La vista publica del plan hereda solo headContent, sin los metas de CSRF, pero su form
  // lleva el token como input oculto. El fallback permite que el toggle de esa vista tambien
  // use la API sin duplicar el token en el <head>.
  return document.querySelector('meta[name="_csrf"]')?.content
    ?? document.querySelector('input[name="_csrf"]')?.value
    ?? null;
}

function csrfHeaderName() {
  return document.querySelector('meta[name="_csrf_header"]')?.content ?? 'X-CSRF-TOKEN';
}

/* Sin red, fetch rechaza con un TypeError cuyo texto pone el navegador, en inglés. El pedido se
   arma afuera del try: una URL o unas opciones mal escritas también son un TypeError, y eso es un
   error del código, no de la conexión. Un AbortError sigue de largo con su nombre: quien cancela
   a propósito tiene que poder distinguirlo. */
async function send(url, options) {
  const request = new Request(url, options);
  try {
    return await fetch(request);
  } catch (error) {
    if (!(error instanceof TypeError)) throw error;
    throw new ApiError('Sin conexión. Probá de nuevo.', 0, { cause: error });
  }
}

/** A failed request, as a sentence and a status the caller can branch on. */
export async function apiFetch(url, { method = 'GET', body, headers = {}, signal } = {}) {
  const token = csrfToken();
  const response = await send(url, {
    method,
    body,
    signal,
    headers: token ? { [csrfHeaderName()]: token, ...headers } : headers
  });

  // The login page is the tell, not the status: the redirect lands on a 200 whose body
  // is HTML. Keying off the content type also catches a deployment that rewrites the
  // redirect away and leaves the page as a plain 200. HTML with an error status is not the
  // login: it is an error page, the app's own or a proxy's, and it is told by its status.
  // A redirect always counts, whatever comes after it: no endpoint called from here answers one,
  // and a session closed elsewhere repeats the request as a guest, who may get a 404.
  const contentType = response.headers.get('content-type') || '';
  const isPage = contentType.includes('text/html');
  const isLogin = response.redirected || (response.ok && isPage);
  // A write never gets that far: its CSRF token went away with the session, and the refusal is
  // a 403. The app sends it bare, and Jetty adds a page of its own when the method is POST, so
  // the body cannot be asked for. A GET carries no token to be refused: its 403 page is a real no.
  const staleToken = response.status === 403 && (!contentType || (isPage && method !== 'GET'));
  if (isLogin || staleToken) {
    throw new ApiError(`Tu sesión venció. ${SIGN_IN_AGAIN}.`, 401);
  }

  if (!response.ok) {
    throw new ApiError(await messageOf(response), response.status);
  }

  return response;
}

/**
 * GET de un fragmento HTML server-rendered, como el feed paginado de /for-you. No usa `apiFetch`
 * porque ahi `text/html` es la senal de sesion vencida; en un endpoint parcial el HTML ES la
 * respuesta valida. Sigue siendo el unico lugar del view layer que llama a `fetch`.
 */
export async function fetchFragment(url, { signal } = {}) {
  const response = await send(url, {
    signal,
    headers: { Accept: 'text/html' }
  });
  if (!response.ok) {
    throw new ApiError(await messageOf(response), response.status);
  }
  return response.text();
}

// The API answers errors as a JSON body with a `message` on a good day, and as anything
// else on a bad one. Either way the status is the only part that is always true.
async function messageOf(response) {
  const detail = await response.text().catch(() => '');
  try {
    const parsed = JSON.parse(detail);
    if (parsed && typeof parsed.message === 'string' && parsed.message) {
      return parsed.message;
    }
    if (parsed && typeof parsed.error === 'string' && parsed.error) {
      return parsed.error;
    }
  } catch {
    // Not JSON: an error page, a proxy, a stack trace. Fall through to the status.
  }
  return `La operación falló (${response.status}).`;
}
