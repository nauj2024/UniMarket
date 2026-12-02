package com.atenea.unimarket.datos.repositorio;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.atenea.unimarket.datos.modelo.ServicioGuardado;

public interface ServicioGuardadoRepository extends JpaRepository<ServicioGuardado, Integer> {

    @Modifying
    @Query(value = """
            INSERT INTO servicio_guardado (usuario_id, servicio_id, fecha_guardado)
            SELECT :usuarioId, servicio.id, :fechaGuardado
            FROM servicio
            WHERE servicio.id = :servicioId
              AND servicio.estado = 'DISPONIBLE'
              AND servicio.ofertador_id <> :usuarioId
              AND EXISTS (SELECT 1 FROM usuario WHERE usuario.id = :usuarioId)
            ON CONFLICT (usuario_id, servicio_id) DO NOTHING
            """, nativeQuery = true)
    int insertarSiDisponible(@Param("usuarioId") Integer usuarioId,
            @Param("servicioId") Integer servicioId, @Param("fechaGuardado") Instant fechaGuardado);

    Optional<ServicioGuardado> findByUsuarioIdAndServicioId(Integer usuarioId, Integer servicioId);

    boolean existsByUsuarioIdAndServicioId(Integer usuarioId, Integer servicioId);

    List<ServicioGuardado> findByUsuarioIdOrderByFechaGuardadoDescIdDesc(Integer usuarioId);
}
