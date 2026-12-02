package com.atenea.unimarket.negocio;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.atenea.unimarket.datos.modelo.EstadoServicio;
import com.atenea.unimarket.datos.modelo.Servicio;
import com.atenea.unimarket.datos.modelo.ServicioGuardado;
import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.datos.repositorio.ServicioGuardadoRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

@Service
public class ServicioGuardadoService {

    private final ServicioGuardadoRepository guardados;
    private final ServicioRepository servicios;
    private final UsuarioRepository usuarios;
    private final Clock reloj;

    public ServicioGuardadoService(ServicioGuardadoRepository guardados, ServicioRepository servicios,
            UsuarioRepository usuarios, Clock reloj) {
        this.guardados = guardados;
        this.servicios = servicios;
        this.usuarios = usuarios;
        this.reloj = reloj;
    }

    /** Guarda el servicio para el usuario; repetir la operación conserva el registro existente. */
    @Transactional
    public ServicioGuardado guardar(Integer usuarioId, Integer servicioId) {
        guardados.insertarSiDisponible(usuarioId, servicioId, Instant.now(reloj));
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new IllegalArgumentException("El usuario no existe."));
        Servicio servicio = servicios.findById(servicioId).orElseThrow(ServicioNoEncontradoException::new);
        if (servicio.getOfertador().getId().equals(usuarioId)) {
            throw new ServicioGuardadoNoPermitidoException();
        }
        if (servicio.getEstado() != EstadoServicio.DISPONIBLE) {
            throw new ServicioNoDisponibleException();
        }
        return guardados.findByUsuarioIdAndServicioId(usuarioId, servicioId)
                .orElseThrow(() -> new IllegalStateException("No se pudo registrar el servicio guardado."));
    }

    @Transactional(readOnly = true)
    public boolean estaGuardado(Integer usuarioId, Integer servicioId) {
        return guardados.existsByUsuarioIdAndServicioId(usuarioId, servicioId);
    }

    /** Los servicios guardados más recientemente aparecen primero. */
    @Transactional(readOnly = true)
    public List<ServicioGuardado> listar(Integer usuarioId) {
        return guardados.findByUsuarioIdOrderByFechaGuardadoDescIdDesc(usuarioId);
    }
}
