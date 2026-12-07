package com.atenea.unimarket.datos.repositorio;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.atenea.unimarket.datos.modelo.EstadoSolicitud;
import com.atenea.unimarket.datos.modelo.SolicitudCompra;

public interface SolicitudCompraRepository extends JpaRepository<SolicitudCompra, Integer> {

    boolean existsByServicioIdAndEstadoIn(Integer servicioId, Collection<EstadoSolicitud> estados);

    boolean existsByClienteIdAndServicioIdAndEstado(Integer clienteId, Integer servicioId, EstadoSolicitud estado);

    @Query("""
            select count(s) > 0 from SolicitudCompra s
            where s.estado = com.atenea.unimarket.datos.modelo.EstadoSolicitud.ACTIVA
              and (s.servicio.ofertador.id = :usuarioId or s.cliente.id = :usuarioId)
            """)
    boolean tieneServiciosActivos(Integer usuarioId);

    List<SolicitudCompra> findByEstado(EstadoSolicitud estado);

    List<SolicitudCompra> findByClienteIdAndEstadoOrderByFechaCreacionAsc(Integer clienteId, EstadoSolicitud estado);

    /**
     * Solicitudes en las que el usuario participa como cliente u ofertador, en los estados indicados; la de
     * actividad más reciente primero y, a igual actividad, la de mayor id.
     */
    @Query("""
            select s from SolicitudCompra s
            where s.estado in :estados
              and (s.cliente.id = :usuarioId or s.servicio.ofertador.id = :usuarioId)
            order by s.fechaUltimaActividad desc, s.id desc
            """)
    List<SolicitudCompra> participadasPor(@Param("usuarioId") Integer usuarioId,
            @Param("estados") Collection<EstadoSolicitud> estados);
}
