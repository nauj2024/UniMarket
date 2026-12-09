package com.atenea.unimarket.datos.repositorio;

import java.time.Instant;

import com.atenea.unimarket.datos.modelo.EstadoDenuncia;

/**
 * INICIO-USR-H01: lo que ven de una denuncia el denunciante y el denunciado. No incluye la evidencia, así que
 * consultarla no carga imágenes ni la expone a la contraparte.
 */
public record DenunciaResumen(Integer id, Integer solicitudId, String servicio, String motivo,
        EstadoDenuncia estado, Instant fechaRegistro, Integer denuncianteId) {

    public boolean presentadaPor(Integer usuarioId) {
        return denuncianteId.equals(usuarioId);
    }
}
