package com.atenea.unimarket.datos.repositorio;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.atenea.unimarket.datos.modelo.Denuncia;
import com.atenea.unimarket.datos.modelo.EstadoDenuncia;

public interface DenunciaRepository extends JpaRepository<Denuncia, Integer> {

    boolean existsBySolicitudIdAndDenuncianteId(Integer solicitudId, Integer denuncianteId);

    List<Denuncia> findByDenuncianteIdOrderByFechaRegistroDesc(Integer denuncianteId);

    /** INICIO-USR-H01: denuncias presentadas por el usuario en ese estado, la más reciente primero. */
    @Query("""
            select new com.atenea.unimarket.datos.repositorio.DenunciaResumen(
                d.id, s.id, sv.titulo, d.motivo, d.estado, d.fechaRegistro, d.denunciante.id)
            from Denuncia d join d.solicitud s join s.servicio sv
            where d.denunciante.id = :usuarioId and d.estado = :estado
            order by d.fechaRegistro desc, d.id desc
            """)
    List<DenunciaResumen> resumenesPresentadas(@Param("usuarioId") Integer usuarioId,
            @Param("estado") EstadoDenuncia estado);

    /** INICIO-USR-H01: denuncias recibidas por el usuario en ese estado, la más reciente primero. */
    @Query("""
            select new com.atenea.unimarket.datos.repositorio.DenunciaResumen(
                d.id, s.id, sv.titulo, d.motivo, d.estado, d.fechaRegistro, d.denunciante.id)
            from Denuncia d join d.solicitud s join s.servicio sv
            where d.denunciado.id = :usuarioId and d.estado = :estado
            order by d.fechaRegistro desc, d.id desc
            """)
    List<DenunciaResumen> resumenesRecibidas(@Param("usuarioId") Integer usuarioId,
            @Param("estado") EstadoDenuncia estado);

    /** INICIO-USR-H01: la denuncia, solo si el usuario es el denunciante o el denunciado. */
    @Query("""
            select new com.atenea.unimarket.datos.repositorio.DenunciaResumen(
                d.id, s.id, sv.titulo, d.motivo, d.estado, d.fechaRegistro, d.denunciante.id)
            from Denuncia d join d.solicitud s join s.servicio sv
            where d.id = :denunciaId and (d.denunciante.id = :usuarioId or d.denunciado.id = :usuarioId)
            """)
    Optional<DenunciaResumen> resumenParaParte(@Param("denunciaId") Integer denunciaId,
            @Param("usuarioId") Integer usuarioId);
}
