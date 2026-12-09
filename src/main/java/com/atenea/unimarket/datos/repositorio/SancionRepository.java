package com.atenea.unimarket.datos.repositorio;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.atenea.unimarket.datos.modelo.Sancion;

public interface SancionRepository extends JpaRepository<Sancion, Integer> {

    /** La sanción más reciente del usuario, si tiene alguna. */
    Optional<Sancion> findTopByUsuarioIdOrderByFechaAplicacionDesc(Integer usuarioId);
}