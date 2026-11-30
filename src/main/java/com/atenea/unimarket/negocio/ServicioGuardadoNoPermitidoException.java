package com.atenea.unimarket.negocio;

/** La acción de guardar el servicio infringe una regla de negocio. */
public class ServicioGuardadoNoPermitidoException extends RuntimeException {

    public ServicioGuardadoNoPermitidoException() {
        super("No puedes guardar tu propio servicio.");
    }
}
