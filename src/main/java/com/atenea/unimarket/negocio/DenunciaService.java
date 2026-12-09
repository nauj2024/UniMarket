package com.atenea.unimarket.negocio;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.atenea.unimarket.datos.modelo.Denuncia;
import com.atenea.unimarket.datos.modelo.EstadoDenuncia;
import com.atenea.unimarket.datos.modelo.EstadoSolicitud;
import com.atenea.unimarket.datos.modelo.SolicitudCompra;
import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.datos.repositorio.DenunciaRepository;
import com.atenea.unimarket.datos.repositorio.DenunciaResumen;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;

/**
 * DENUNCIA-USR-H01: registrar denuncias de incumplimiento con evidencia sobre servicios activos o cerrados.
 * DENUNCIA-USR-H02: rechazar denuncias ajenas, duplicadas o sobre servicios inexistentes antes de guardar nada.
 */
@Service
public class DenunciaService {

    public static final int MOTIVO_MAXIMO = 500;
    public static final int EVIDENCIA_TEXTO_MAXIMA = 2000;
    public static final int IMAGEN_MAXIMA_BYTES = 2 * 1024 * 1024;

    public static final String SERVICIO_INEXISTENTE = "El servicio que elegiste no existe. Elige uno de tu historial.";

    private static final Set<String> TIPOS_IMAGEN = Set.of("image/png", "image/jpeg", "image/webp");
    private static final Set<EstadoSolicitud> DENUNCIABLES = Set.of(EstadoSolicitud.ACTIVA, EstadoSolicitud.CERRADA);

    private final DenunciaRepository denuncias;
    private final SolicitudCompraRepository solicitudes;
    private final Clock reloj;
    private final SancionService sanciones;    

    public DenunciaService(DenunciaRepository denuncias, SolicitudCompraRepository solicitudes, Clock reloj, SancionService sanciones) {
        this.denuncias = denuncias;
        this.solicitudes = solicitudes;
        this.reloj = reloj;
        this.sanciones = sanciones;
    }

    /** Servicios activos o cerrados del historial del usuario, entre los que puede elegir para denunciar. */
    @Transactional(readOnly = true)
    public List<SolicitudCompra> historialDenunciable(Integer usuarioId) {
        return solicitudes.participadasPor(usuarioId, DENUNCIABLES);
    }

    @Transactional(readOnly = true)
    public boolean yaDenuncio(Integer solicitudId, Integer usuarioId) {
        return denuncias.existsBySolicitudIdAndDenuncianteId(solicitudId, usuarioId);
    }

    /** Si el usuario puede denunciar esta solicitud: está activa o cerrada y aún no la ha denunciado. */
    @Transactional(readOnly = true)
    public boolean puedeDenunciar(SolicitudCompra solicitud, Integer usuarioId) {
        return DENUNCIABLES.contains(solicitud.getEstado()) && !yaDenuncio(solicitud.getId(), usuarioId);
    }

    /** Una denuncia por su id, solo si la presentó ese usuario. */
    @Transactional(readOnly = true)
    public Optional<Denuncia> deDenunciante(Integer denunciaId, Integer usuarioId) {
        return denuncias.findById(denunciaId)
                .filter(d -> d.getDenunciante().getId().equals(usuarioId));
    }

    /** Denuncias que el usuario ha presentado, de la más reciente a la más antigua. */
    @Transactional(readOnly = true)
    public List<Denuncia> denunciasDe(Integer usuarioId) {
        return denuncias.findByDenuncianteIdOrderByFechaRegistroDesc(usuarioId);
    }

    /** INICIO-USR-H01: denuncias activas que el usuario presentó, sin su evidencia. */
    @Transactional(readOnly = true)
    public List<DenunciaResumen> activasPresentadasPor(Integer usuarioId) {
        return denuncias.resumenesPresentadas(usuarioId, EstadoDenuncia.ACTIVA);
    }

    /** INICIO-USR-H01: denuncias activas en contra del usuario, sin su evidencia. */
    @Transactional(readOnly = true)
    public List<DenunciaResumen> activasRecibidasPor(Integer usuarioId) {
        return denuncias.resumenesRecibidas(usuarioId, EstadoDenuncia.ACTIVA);
    }

    /** INICIO-USR-H01: resumen de una denuncia, solo para su denunciante o su denunciado. */
    @Transactional(readOnly = true)
    public Optional<DenunciaResumen> resumenParaParte(Integer denunciaId, Integer usuarioId) {
        return denuncias.resumenParaParte(denunciaId, usuarioId);
    }

    /**
     * El denunciante (cliente u ofertador) denuncia a su contraparte por un servicio activo o cerrado.
     * Exige motivo y al menos una evidencia (texto o imagen) y una sola denuncia por denunciante y servicio.
     */
    @Transactional
    public Denuncia registrar(Integer solicitudId, Integer denuncianteId, String motivo,
            String evidenciaTexto, byte[] imagen, String tipoImagen) {
        // DENUNCIA-USR-H02: la relación con el servicio y la unicidad se validan antes que el contenido,
        // para que una denuncia ajena o repetida se rechace por esa razón y no por un campo del formulario.
        SolicitudCompra solicitud = validarRelacion(solicitudId, denuncianteId);
        Usuario cliente = solicitud.getCliente();
        Usuario ofertador = solicitud.getServicio().getOfertador();
        boolean esCliente = cliente.getId().equals(denuncianteId);

        String motivoLimpio = motivo == null ? "" : motivo.strip();
        if (motivoLimpio.isEmpty()) {
            throw new DenunciaNoPermitidaException("Indica el motivo del incumplimiento.");
        }
        if (motivoLimpio.length() > MOTIVO_MAXIMO) {
            throw new DenunciaNoPermitidaException("El motivo no puede superar " + MOTIVO_MAXIMO + " caracteres.");
        }

        String texto = (evidenciaTexto == null || evidenciaTexto.isBlank()) ? null : evidenciaTexto.strip();
        boolean hayImagen = imagen != null && imagen.length > 0;
        if (texto == null && !hayImagen) {
            throw new DenunciaNoPermitidaException("Adjunta al menos una evidencia: un texto o una imagen.");
        }
        if (texto != null && texto.length() > EVIDENCIA_TEXTO_MAXIMA) {
            throw new DenunciaNoPermitidaException(
                    "La evidencia en texto no puede superar " + EVIDENCIA_TEXTO_MAXIMA + " caracteres.");
        }
        if (hayImagen) {
            if (tipoImagen == null || !TIPOS_IMAGEN.contains(tipoImagen.toLowerCase())) {
                throw new DenunciaNoPermitidaException("La imagen debe ser PNG, JPG o WEBP.");
            }
            if (imagen.length > IMAGEN_MAXIMA_BYTES) {
                throw new DenunciaNoPermitidaException("La imagen no puede superar 2 MB.");
            }
        }

        Usuario denunciante = esCliente ? cliente : ofertador;
        Usuario denunciado = esCliente ? ofertador : cliente;
        Denuncia guardada = denuncias.save(new Denuncia(solicitud, denunciante, denunciado, motivoLimpio, texto,
                hayImagen ? imagen : null, hayImagen ? tipoImagen.toLowerCase() : null, Instant.now(reloj)));
        sanciones.evaluarSancion(guardada);
        return guardada;
    }

    /**
     * DENUNCIA-USR-H02: la razón por la que este usuario no puede denunciar esa solicitud, o vacío si puede.
     * Sirve para avisar antes de que llene el formulario.
     */
    @Transactional(readOnly = true)
    public Optional<String> motivoDeRechazo(Integer solicitudId, Integer denuncianteId) {
        try {
            validarRelacion(solicitudId, denuncianteId);
            return Optional.empty();
        } catch (DenunciaNoPermitidaException rechazo) {
            return Optional.of(rechazo.getMessage());
        }
    }

    /**
     * DENUNCIA-USR-H02: el servicio existe, el denunciante participa en él, está activo o cerrado
     * y ese denunciante aún no lo ha denunciado. Si algo falla, no se registra nada.
     */
    private SolicitudCompra validarRelacion(Integer solicitudId, Integer denuncianteId) {
        SolicitudCompra solicitud = solicitudId == null ? null : solicitudes.findById(solicitudId).orElse(null);
        if (solicitud == null) {
            throw new DenunciaNoPermitidaException(SERVICIO_INEXISTENTE);
        }
        boolean esCliente = solicitud.getCliente().getId().equals(denuncianteId);
        boolean esOfertador = solicitud.getServicio().getOfertador().getId().equals(denuncianteId);
        if (!esCliente && !esOfertador) {
            throw new DenunciaNoPermitidaException("Solo los participantes del servicio pueden denunciar.");
        }
        if (!DENUNCIABLES.contains(solicitud.getEstado())) {
            throw new DenunciaNoPermitidaException("Solo puedes denunciar un servicio activo o cerrado.");
        }
        if (denuncias.existsBySolicitudIdAndDenuncianteId(solicitudId, denuncianteId)) {
            throw new DenunciaNoPermitidaException("Ya denunciaste este servicio.");
        }
        return solicitud;
    }
}
