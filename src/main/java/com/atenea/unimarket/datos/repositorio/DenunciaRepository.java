package com.atenea.unimarket.datos.repositorio;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.atenea.unimarket.datos.modelo.Denuncia;

public interface DenunciaRepository extends JpaRepository<Denuncia, Integer> {

    boolean existsBySolicitudIdAndDenuncianteId(Integer solicitudId, Integer denuncianteId);

    List<Denuncia> findByDenuncianteIdOrderByFechaRegistroDesc(Integer denuncianteId);
}
