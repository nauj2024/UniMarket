package com.atenea.unimarket.negocio;

/** La denuncia infringe una regla de CU-07; el mensaje le explica al usuario cuál. */
public class DenunciaNoPermitidaException extends RuntimeException {

    public DenunciaNoPermitidaException(String mensaje) {
        super(mensaje);
    }
}
