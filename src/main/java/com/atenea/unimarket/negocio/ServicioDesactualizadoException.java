package com.atenea.unimarket.negocio;

/** The edit was based on an older version of the service than the one saved now. */
public class ServicioDesactualizadoException extends RuntimeException {

    public ServicioDesactualizadoException() {
        super("Este servicio cambió desde que abriste el formulario y tus cambios no se guardaron.");
    }
}
