package com.atenea.unimarket.datos.repositorio;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.atenea.unimarket.datos.modelo.Denuncia;

public interface DenunciaRepository extends JpaRepository<Denuncia, Integer> {

    boolean existsBySolicitudIdAndDenuncianteId(Integer solicitudId, Integer denuncianteId);

    List<Denuncia> findByDenuncianteIdOrderByFechaRegistroDesc(Integer denuncianteId);

    /**
     * Servicios distintos (solicitudes, como en el UNIQUE de la denuncia) con denuncias ACTIVA contra el
     * usuario, registradas después de {@code desde}. Es el conteo que usa la sanción de DENUNCIA-USR-H03.
     */
    @Query("""
            select count(distinct d.solicitud.id) from Denuncia d
            where d.denunciado.id = :denunciadoId
              and d.estado = com.atenea.unimarket.datos.modelo.EstadoDenuncia.ACTIVA
              and d.fechaRegistro > :desde
            """)
    long contarServiciosDenunciados(@Param("denunciadoId") Integer denunciadoId, @Param("desde") Instant desde);
}
