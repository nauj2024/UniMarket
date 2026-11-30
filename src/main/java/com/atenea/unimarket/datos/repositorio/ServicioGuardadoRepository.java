package com.atenea.unimarket.datos.repositorio;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.atenea.unimarket.datos.modelo.ServicioGuardado;

public interface ServicioGuardadoRepository extends JpaRepository<ServicioGuardado, Integer> {

    Optional<ServicioGuardado> findByUsuarioIdAndServicioId(Integer usuarioId, Integer servicioId);

    boolean existsByUsuarioIdAndServicioId(Integer usuarioId, Integer servicioId);

    List<ServicioGuardado> findByUsuarioIdOrderByFechaGuardadoDescIdDesc(Integer usuarioId);
}
