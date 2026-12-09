package com.atenea.unimarket.negocio;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.atenea.unimarket.datos.modelo.EstadoDenuncia;
import com.atenea.unimarket.datos.modelo.EstadoSolicitud;
import com.atenea.unimarket.datos.modelo.Resena;
import com.atenea.unimarket.datos.modelo.SolicitudCompra;
import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.datos.repositorio.ResenaRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;

/** RESEÑA-USR-H01: publicar reseñas sobre solicitudes cerradas y consultar la reputación de un perfil. */
@Service
public class ResenaService {

    public static final int CALIFICACION_MINIMA = 1;
    public static final int CALIFICACION_MAXIMA = 5;

    private final ResenaRepository resenas;
    private final SolicitudCompraRepository solicitudes;
    private final Clock reloj;

    public ResenaService(ResenaRepository resenas, SolicitudCompraRepository solicitudes, Clock reloj) {
        this.resenas = resenas;
        this.solicitudes = solicitudes;
        this.reloj = reloj;
    }

    /**
     * El autor (cliente u ofertador) califica a su contraparte. Solo sobre una solicitud CERRADA,
     * con calificación obligatoria de 1 a 5, comentario opcional y una sola reseña por autor y solicitud.
     */
    @Transactional
    public Resena publicar(Integer solicitudId, Integer autorId, Integer calificacion, String comentario) {
        SolicitudCompra solicitud = validarSolicitudYCalificacion(solicitudId, autorId, calificacion);
        if (resenas.existsBySolicitudIdAndAutorId(solicitudId, autorId)) {
            throw new ResenaNoPermitidaException("Ya publicaste una reseña para este servicio. Puedes editarla abajo.");
        }

        Usuario cliente = solicitud.getCliente();
        Usuario ofertador = solicitud.getServicio().getOfertador();
        boolean esCliente = cliente.getId().equals(autorId);
        Usuario autor = esCliente ? cliente : ofertador;
        Usuario resenado = esCliente ? ofertador : cliente;
        String texto = (comentario == null || comentario.isBlank()) ? null : comentario.strip();

        return resenas.save(new Resena(solicitud, autor, resenado, calificacion, texto, Instant.now(reloj)));
    }

    /** RESEÑA-USR-H02: consulta la reseña que el autor ya publicó sobre una solicitud, si existe. */
    @Transactional(readOnly = true)
    public Optional<Resena> buscarDeAutor(Integer solicitudId, Integer autorId) {
        return resenas.findBySolicitudIdAndAutorId(solicitudId, autorId);
    }

    /** RESEÑA-USR-H02: actualiza la calificación y el comentario de una reseña existente. */
    @Transactional
    public Resena editar(Integer solicitudId, Integer autorId, Integer calificacion, String comentario) {
        validarSolicitudYCalificacion(solicitudId, autorId, calificacion);
        Resena existente = resenas.findBySolicitudIdAndAutorId(solicitudId, autorId)
                .orElseThrow(() -> new ResenaNoPermitidaException("Aún no has publicado una reseña para este servicio."));

        String texto = (comentario == null || comentario.isBlank()) ? null : comentario.strip();
        existente.actualizar(calificacion, texto, Instant.now(reloj));
        return resenas.save(existente);
    }

    private SolicitudCompra validarSolicitudYCalificacion(Integer solicitudId, Integer autorId, Integer calificacion) {
        SolicitudCompra solicitud = solicitudes.findById(solicitudId)
                .orElseThrow(SolicitudNoEncontradaException::new);

        boolean esCliente = solicitud.getCliente().getId().equals(autorId);
        boolean esOfertador = solicitud.getServicio().getOfertador().getId().equals(autorId);
        if (!esCliente && !esOfertador) {
            throw new ResenaNoPermitidaException("Solo los participantes del servicio pueden reseñarlo.");
        }
        if (solicitud.getEstado() != EstadoSolicitud.CERRADA) {
            throw new ResenaNoPermitidaException("Solo puedes reseñar un servicio que ya fue cerrado.");
        }
        if (calificacion == null) {
            throw new ResenaNoPermitidaException("La calificación es obligatoria.");
        }
        if (calificacion < CALIFICACION_MINIMA || calificacion > CALIFICACION_MAXIMA) {
            throw new ResenaNoPermitidaException("La calificación debe estar entre "
                    + CALIFICACION_MINIMA + " y " + CALIFICACION_MAXIMA + ".");
        }
        return solicitud;
    }

    @Transactional(readOnly = true)
    public boolean yaReseno(Integer solicitudId, Integer autorId) {
        return resenas.existsBySolicitudIdAndAutorId(solicitudId, autorId);
    }

    /** Promedio de calificaciones recibidas por el usuario; {@code null} si aún no tiene reseñas. */
    @Transactional(readOnly = true)
    public Double promedioDe(Integer usuarioId) {
        return resenas.promedioDe(usuarioId);
    }

    /**
     * INICIO-USR-H01: reseñas recibidas que el usuario aún no había visto. Quedan marcadas como vistas
     * en la misma transacción, así que la próxima consulta ya no las devuelve; siguen en el perfil.
     */
    @Transactional
    public List<Resena> nuevasPara(Integer usuarioId) {
        List<Resena> nuevas = pendientesDe(usuarioId);
        Instant ahora = Instant.now(reloj);
        nuevas.forEach(resena -> resena.marcarVista(ahora));
        return nuevas;
    }

    /** Las mismas reseñas que {@link #nuevasPara}, sin marcarlas como vistas. */
    @Transactional(readOnly = true)
    public List<Resena> pendientesDe(Integer usuarioId) {
        return resenas.findByResenadoIdAndFechaVistaIsNullOrderByFechaPublicacionDesc(usuarioId);
    }

    /** Reseñas recibidas por el usuario, de la más reciente a la más antigua. */
    @Transactional(readOnly = true)
    public List<Resena> resenasDe(Integer usuarioId) {
        return resenas.findByResenadoIdOrderByFechaPublicacionDesc(usuarioId);
    }

    /**
     * RESEÑA-USR-H03: ids de las reseñas recibidas por el usuario que se muestran "en revisión" porque hay una
     * denuncia ACTIVA contra él por la misma solicitud. Se calcula al consultar, así que la marca desaparece
     * cuando la denuncia deja de estar activa.
     */
    @Transactional(readOnly = true)
    public Set<Integer> enRevisionDe(Integer usuarioId) {
        return resenas.idsConDenunciaDe(usuarioId, EstadoDenuncia.ACTIVA);
    }
}
