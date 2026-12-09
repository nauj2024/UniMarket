package com.atenea.unimarket.negocio;

import java.time.Instant;

/** El ofertador tiene una suspensión de publicaciones vigente por denuncias acumuladas (DENUNCIA-USR-H03). */
public class PublicacionSuspendidaException extends RuntimeException {

    private final Instant hasta;

    public PublicacionSuspendidaException(Instant hasta) {
        super("Tus publicaciones están suspendidas por denuncias acumuladas.");
        this.hasta = hasta;
    }

    public Instant getHasta() {
        return hasta;
    }
}