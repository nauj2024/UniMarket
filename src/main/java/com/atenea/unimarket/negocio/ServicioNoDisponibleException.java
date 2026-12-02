package com.atenea.unimarket.negocio;

/** El servicio ya no está disponible para guardarlo. */
public class ServicioNoDisponibleException extends RuntimeException {

    public ServicioNoDisponibleException() {
        super("Este servicio ya no está disponible y no se puede guardar.");
    }
}
