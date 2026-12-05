package com.atenea.unimarket.datos.repositorio;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.atenea.unimarket.datos.modelo.Resena;

public interface ResenaRepository extends JpaRepository<Resena, Integer> {

    boolean existsBySolicitudIdAndAutorId(Integer solicitudId, Integer autorId);

    /** Reseñas recibidas por un usuario, de la más reciente a la más antigua. */
    List<Resena> findByResenadoIdOrderByFechaPublicacionDesc(Integer resenadoId);

    /** Reseñas recibidas que el usuario todavía no ha visto. */
    List<Resena> findByResenadoIdAndFechaVistaIsNullOrderByFechaPublicacionDesc(Integer resenadoId);

    /** Promedio de las calificaciones recibidas; {@code null} si el usuario no tiene reseñas. */
    @Query("SELECT AVG(r.calificacion) FROM Resena r WHERE r.resenado.id = :resenadoId")
    Double promedioDe(@Param("resenadoId") Integer resenadoId);
}
