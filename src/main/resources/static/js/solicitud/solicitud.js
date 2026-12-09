// Detalles de la página de una solicitud que el HTML solo no cubre.

/** Desactiva el botón de envío al enviar, para no registrar dos veces una aceptación o una contrapropuesta. */
export function enviarUnaVez(documento = document) {
    const formularios = [...documento.querySelectorAll('form[data-enviar-una-vez]')];
    for (const formulario of formularios) {
        formulario.addEventListener('submit', () => {
            for (const boton of formulario.querySelectorAll('button[type=submit]')) boton.disabled = true;
        });
    }
    // Al volver con "Atrás" el navegador puede restaurar la página con los botones aún desactivados.
    documento.defaultView?.addEventListener('pageshow', () => {
        for (const formulario of formularios) {
            for (const boton of formulario.querySelectorAll('button[type=submit]')) boton.disabled = false;
            formulario.dispatchEvent(new Event('input'));
        }
    });
}

/** Una contrapropuesta debe cambiar algo: el botón se habilita solo cuando algún valor difiere del vigente. */
export function exigirCambio(formulario) {
    const campos = [...formulario.querySelectorAll('input[data-vigente]')];
    const boton = formulario.querySelector('button[type=submit]');
    const actualizar = () => {
        const valido = campos.every(campo => campo.checkValidity());
        const cambio = campos.some(campo => campo.value.trim() !== '' && Number(campo.value) !== Number(campo.dataset.vigente));
        boton.disabled = !(valido && cambio);
    };
    formulario.addEventListener('input', actualizar);
    actualizar();
}

if (typeof document !== 'undefined') {
    enviarUnaVez();
    document.querySelectorAll('form[data-contrapropuesta]').forEach(exigirCambio);
}
