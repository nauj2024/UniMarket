package com.atenea.unimarket.negocio;

/** La reseña infringe una regla de CU-06; el mensaje le explica al usuario cuál. */
public class ResenaNoPermitidaException extends RuntimeException {

    public ResenaNoPermitidaException(String mensaje) {
        super(mensaje);
    }
}
