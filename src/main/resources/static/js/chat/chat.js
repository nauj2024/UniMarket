// Actualiza la conversación sin recargar: consulta cada pocos segundos si hay mensajes nuevos.
// Se pausa mientras la pestaña no está visible y se reanuda, con una consulta inmediata, al volver a ella.
// Los mensajes nuevos se dibujan igual que los que trae la página (conversacion/ver.html).

const INTERVALO_MS = 5000;
const INTERVALO_MAXIMO_MS = 60000;
const ZONA = 'America/Bogota';

const claveDia = new Intl.DateTimeFormat('en-CA', { timeZone: ZONA, year: 'numeric', month: '2-digit', day: '2-digit' });
const hora = new Intl.DateTimeFormat('es-CO', { timeZone: ZONA, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
const fechaDia = new Intl.DateTimeFormat('es-CO', { timeZone: ZONA, day: 'numeric', month: 'long' });

/** Id del último mensaje que la página ya muestra (0 si no hay ninguno). */
export function ultimoIdDe(lista) {
    const ids = [...lista.querySelectorAll('li[data-id]')].map(item => Number(item.dataset.id));
    return ids.length > 0 ? Math.max(...ids) : 0;
}

/** Iniciales de un nombre, p. ej. "AR" para "Ana Rodríguez". */
export function iniciales(nombre) {
    return nombre.trim().split(/\s+/).slice(0, 2).map(parte => [...parte][0] ?? '').join('').toUpperCase();
}

/**
 * Deja como máximo una línea en blanco seguida al mostrar un mensaje. El mensaje guardado no cambia
 * (es evidencia para denuncias); conversacion/ver.html aplica la misma expresión al dibujarlo.
 */
export function limitarLineasEnBlanco(texto) {
    return texto.replace(/(\r?\n)[ \t]*\r?\n[ \t]*(?:\r?\n[ \t]*)+/g, '$1$1');
}

/** Día del mensaje en hora de Bogotá, como "2026-12-08". */
export function diaDe(fechaIso) {
    return claveDia.format(new Date(fechaIso));
}

/** Separador de día: "Hoy" o "8 de diciembre". */
export function crearSeparador(documento, fechaIso, hoy = diaDe(new Date().toISOString())) {
    const item = documento.createElement('li');
    item.className = 'chat-event chat-day';
    const tiempo = documento.createElement('time');
    tiempo.dateTime = diaDe(fechaIso);
    tiempo.textContent = tiempo.dateTime === hoy ? 'Hoy' : fechaDia.format(new Date(fechaIso));
    item.append(tiempo);
    return item;
}

/**
 * Crea el <li> de un mensaje. {@code anterior} es el último mensaje de la lista, para agrupar
 * mensajes seguidos de la misma persona. El texto entra con textContent, que nunca interpreta HTML.
 */
export function crearItem(documento, mensaje, anterior = null) {
    const dia = diaDe(mensaje.fechaIso);
    const item = documento.createElement('li');
    item.className = 'chat-message';
    item.classList.toggle('is-own', mensaje.propio);
    item.classList.toggle('is-continued', anterior?.dataset.dia === dia
        && anterior?.dataset.propio === String(mensaje.propio));
    item.dataset.id = mensaje.id;
    item.dataset.dia = dia;
    item.dataset.propio = String(mensaje.propio);

    if (!mensaje.propio) {
        const avatar = documento.createElement('span');
        avatar.className = 'chat-avatar';
        avatar.setAttribute('aria-hidden', 'true');
        avatar.textContent = iniciales(mensaje.autor);
        item.append(avatar);
    }

    const burbuja = documento.createElement('div');
    burbuja.className = 'chat-bubble chat-text';

    const autor = documento.createElement('span');
    autor.className = 'visually-hidden';
    autor.textContent = mensaje.propio ? 'Tú:' : `${mensaje.autor}:`;

    const contenido = documento.createElement('p');
    contenido.className = 'chat-text-body';
    contenido.id = `mensaje-${mensaje.id}`;
    contenido.textContent = limitarLineasEnBlanco(mensaje.contenido);

    const tiempo = documento.createElement('time');
    tiempo.className = 'chat-time';
    tiempo.dateTime = mensaje.fechaIso;
    tiempo.title = mensaje.fechaTexto;
    tiempo.textContent = hora.format(new Date(mensaje.fechaIso));

    burbuja.append(autor, contenido, tiempo);
    item.append(burbuja);
    return item;
}

/** Enter envía y Shift+Enter hace salto de línea, solo con teclado físico. */
export function enviarConEnter(documento = document) {
    const campo = documento.getElementById('contenido');
    if (!campo?.form || !documento.defaultView?.matchMedia?.('(pointer: fine)').matches) return;
    campo.addEventListener('keydown', evento => {
        if (evento.key !== 'Enter' || evento.shiftKey || evento.isComposing) return;
        evento.preventDefault();
        // requestSubmit() ignora que el botón esté desactivado: sin esta guarda, otro Enter reenviaría el mensaje.
        const boton = campo.form.querySelector('button[type=submit]');
        if (campo.value.trim() !== '' && !boton?.disabled) campo.form.requestSubmit();
    });
}

/** Donde el navegador no ajusta solo el alto del campo (field-sizing), lo ajusta al contenido. */
export function crecerCampo(documento = document) {
    const campo = documento.getElementById('contenido');
    if (!campo || documento.defaultView?.CSS?.supports?.('field-sizing', 'content')) return;
    const ajustar = () => {
        campo.style.height = 'auto';
        // El tope lo pone max-height en el CSS; desde ahí el campo hace scroll.
        campo.style.height = `${campo.scrollHeight + campo.offsetHeight - campo.clientHeight}px`;
    };
    campo.addEventListener('input', ajustar);
    ajustar();
}

/**
 * Pliega los mensajes de más de {@code lineas} líneas y agrega "Ver más". Solo pliega si sobran al
 * menos dos líneas, para no esconder una sola línea detrás de un botón. Los ya revisados se saltan.
 */
export function plegarLargos(raiz, lineas = 8) {
    for (const texto of raiz.querySelectorAll('.chat-text-body:not([data-plegable])')) {
        const estilo = getComputedStyle(texto);
        const alto = parseFloat(estilo.lineHeight) || parseFloat(estilo.fontSize) * 1.5;
        const plegable = texto.scrollHeight > alto * (lineas + 2);
        texto.dataset.plegable = String(plegable);
        if (!plegable) continue;
        texto.classList.add('is-collapsed');
        const boton = texto.ownerDocument.createElement('button');
        boton.type = 'button';
        boton.className = 'chat-more';
        boton.textContent = 'Ver más';
        boton.setAttribute('aria-expanded', 'false');
        if (texto.id) boton.setAttribute('aria-controls', texto.id);
        boton.addEventListener('click', () => {
            const plegado = texto.classList.toggle('is-collapsed');
            boton.textContent = plegado ? 'Ver más' : 'Ver menos';
            boton.setAttribute('aria-expanded', String(!plegado));
        });
        texto.after(boton);
    }
}

/** Muestra cuántos caracteres quedan cuando el mensaje se acerca al límite. */
export function contarCaracteres(documento = document, aviso = 100) {
    const campo = documento.getElementById('contenido');
    const contador = documento.getElementById('contenido-contador');
    if (!campo || !contador || !campo.maxLength || campo.maxLength < 0) return;
    const actualizar = () => {
        const quedan = campo.maxLength - campo.value.length;
        contador.hidden = quedan > aviso;
        contador.textContent = quedan === 1 ? 'Queda 1 carácter' : `Quedan ${quedan} caracteres`;
    };
    campo.addEventListener('input', actualizar);
    actualizar();
}

/** Con teclado físico el campo queda listo para escribir; en móvil no, para no abrir el teclado sin pedirlo. */
export function enfocarAlAbrir(documento = document) {
    const campo = documento.getElementById('contenido');
    if (!campo || !documento.defaultView?.matchMedia?.('(pointer: fine)').matches) return;
    campo.focus({ preventScroll: true });
    campo.setSelectionRange(campo.value.length, campo.value.length);
}

/** Al volver con "Atrás" el navegador puede restaurar el botón de envío desactivado. */
export function reactivarEnvio(documento = document) {
    documento.defaultView?.addEventListener('pageshow', () => {
        const boton = documento.getElementById('contenido')?.form?.querySelector('button[type=submit]');
        if (boton) boton.disabled = false;
    });
}

/**
 * La lista usa column-reverse: scrollTop es 0 abajo y negativo al subir. Si la persona está leyendo
 * mensajes anteriores, un mensaje nuevo no la mueve; en cambio aparece un botón para bajar.
 */
export function seguirAbajo(documento = document) {
    const zona = documento.querySelector('.chat-scroll');
    const boton = documento.getElementById('ir-al-final');
    if (!zona || !boton) return () => {};
    const estaAbajo = () => Math.abs(zona.scrollTop) < 48;
    zona.addEventListener('scroll', () => { if (estaAbajo()) boton.hidden = true; }, { passive: true });
    boton.addEventListener('click', () => {
        zona.scrollTo({ top: 0, behavior: 'smooth' });
        boton.hidden = true;
    });
    return () => {
        if (estaAbajo()) zona.scrollTop = 0;
        else boton.hidden = false;
    };
}

export function iniciarChat(documento = document, buscar = fetch, alAgregar = () => {}) {
    const lista = documento.getElementById('lista-mensajes');
    const url = lista?.dataset.urlMensajes;
    if (!url) return; // chat nuevo: todavía no hay conversación que actualizar

    let ultimoId = ultimoIdDe(lista);
    let espera = INTERVALO_MS;
    let temporizador = null;
    let enCurso = false;

    function agregar(mensajes) {
        for (const mensaje of mensajes) {
            if (mensaje.id <= ultimoId) continue; // ya está en la página
            const anterior = [...lista.querySelectorAll('li[data-id]')].at(-1) ?? null;
            if (anterior?.dataset.dia !== diaDe(mensaje.fechaIso)) {
                lista.append(crearSeparador(documento, mensaje.fechaIso));
            }
            lista.append(crearItem(documento, mensaje, anterior));
            ultimoId = mensaje.id;
        }
        if (mensajes.length > 0) {
            documento.getElementById('sin-mensajes')?.remove();
            plegarLargos(lista);
            alAgregar();
        }
    }

    async function consultar() {
        if (enCurso) return;
        enCurso = true;
        try {
            const respuesta = await buscar(`${url}?despues=${ultimoId}`, {
                headers: { Accept: 'application/json' },
            });
            if (respuesta.redirected || !respuesta.ok ||
                !respuesta.headers.get('content-type')?.includes('application/json')) {
                throw new Error('consulta fallida');
            }
            agregar(await respuesta.json());
            espera = INTERVALO_MS;
        } catch {
            espera = Math.min(espera * 2, INTERVALO_MAXIMO_MS); // si falla, reintenta más despacio
        } finally {
            enCurso = false;
        }
        programar();
    }

    /** Agenda la próxima consulta, salvo que la pestaña esté oculta. */
    function programar() {
        clearTimeout(temporizador);
        temporizador = documento.hidden ? null : setTimeout(consultar, espera);
    }

    documento.addEventListener('visibilitychange', () => {
        clearTimeout(temporizador);
        temporizador = null;
        if (!documento.hidden) consultar();
    });

    programar();
}

if (typeof document !== 'undefined') {
    enviarConEnter();
    crecerCampo();
    contarCaracteres();
    const lista = document.getElementById('lista-mensajes');
    if (lista) plegarLargos(lista);
    enfocarAlAbrir();
    reactivarEnvio();
    iniciarChat(document, fetch, seguirAbajo());
}
