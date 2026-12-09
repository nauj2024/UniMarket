package com.atenea.unimarket.datos.repositorio;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.atenea.unimarket.datos.modelo.EstadoServicio;
import com.atenea.unimarket.datos.modelo.Servicio;

public interface ServicioRepository extends JpaRepository<Servicio, Integer> , JpaSpecificationExecutor<Servicio>{

    @Override
    @EntityGraph(attributePaths = {"categoria", "ofertador"})
    Page<Servicio> findAll(Specification<Servicio> spec, Pageable pageable);

    List<Servicio> findByCategoriaIdAndEstadoOrderByFechaPublicacionAsc(Integer categoriaId, EstadoServicio estado);

    List<Servicio> findByOfertadorIdAndEstadoOrderByFechaPublicacionAsc(Integer ofertadorId, EstadoServicio estado);

    List<Servicio> findByOfertadorIdAndEstadoInOrderByFechaPublicacionDescIdDesc(Integer ofertadorId,
            Collection<EstadoServicio> estados);

    @EntityGraph(attributePaths = {"categoria"})
    List<Servicio> findByOfertadorIdAndCategoriaIdAndEstadoInOrderByFechaPublicacionDescIdDesc(
            Integer ofertadorId, Integer categoriaId, Collection<EstadoServicio> estados);

    /**
     * Marks the service of a request ACTIVO only if it is still DISPONIBLE, in one statement.
     * Returns 1 if this call took the service and 0 if it was not available, so at most one
     * agreement can activate it.
     */
    @Modifying
    @Query("""
            update Servicio s set s.estado = com.atenea.unimarket.datos.modelo.EstadoServicio.ACTIVO
            where s.estado = com.atenea.unimarket.datos.modelo.EstadoServicio.DISPONIBLE
              and s.id = (select sc.servicio.id from SolicitudCompra sc where sc.id = :solicitudId)
            """)
    int activarSiDisponible(@Param("solicitudId") Integer solicitudId);

    Optional<Servicio> findByOfertadorIdAndClavePublicacion(Integer ofertadorId, String clavePublicacion);

}
