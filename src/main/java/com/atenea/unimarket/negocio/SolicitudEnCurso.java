package com.atenea.unimarket.negocio;

import com.atenea.unimarket.datos.modelo.SolicitudCompra;

/** INICIO-USR-H01: una solicitud en curso vista por uno de sus participantes. */
public record SolicitudEnCurso(SolicitudCompra solicitud, boolean esCliente, boolean esMiTurno) {
}
