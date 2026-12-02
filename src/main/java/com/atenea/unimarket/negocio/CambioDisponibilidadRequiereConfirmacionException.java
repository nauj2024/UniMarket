package com.atenea.unimarket.negocio;

public class CambioDisponibilidadRequiereConfirmacionException extends RuntimeException {

    public CambioDisponibilidadRequiereConfirmacionException() {
        super("Tienes un servicio activo con horario acordado; confirma el cambio de disponibilidad para futuras negociaciones.");
    }
}
