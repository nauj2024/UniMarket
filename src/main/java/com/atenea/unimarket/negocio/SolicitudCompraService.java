package com.atenea.unimarket.negocio;

import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.atenea.unimarket.datos.modelo.EstadoServicio;
import com.atenea.unimarket.datos.modelo.EstadoSolicitud;
import com.atenea.unimarket.datos.modelo.Propuesta;
import com.atenea.unimarket.datos.modelo.Servicio;
import com.atenea.unimarket.datos.modelo.SolicitudCompra;
import com.atenea.unimarket.datos.modelo.TipoNotificacion;
import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.datos.repositorio.PropuestaRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

@Service
public class SolicitudCompraService {

    private static final Locale COLOMBIA = Locale.forLanguageTag("es-CO");

    private final SolicitudCompraRepository solicitudes;
    private final PropuestaRepository propuestas;
    private final ServicioRepository servicios;
    private final UsuarioRepository usuarios;
    private final Notificador notificador;
    private final Clock reloj;

    public SolicitudCompraService(SolicitudCompraRepository solicitudes, PropuestaRepository propuestas,
            ServicioRepository servicios, UsuarioRepository usuarios, Notificador notificador, Clock reloj) {
        this.solicitudes = solicitudes;
        this.propuestas = propuestas;
        this.servicios = servicios;
        this.usuarios = usuarios;
        this.notificador = notificador;
        this.reloj = reloj;
    }

    /**
     * COMPRA-CLI-H01 / HU-04: the client requests an available service. The request starts
     * NEGOCIANDO with a first-round proposal by the client, and the offerer is notified. The
     * weekly hours are always the published ones: only the offerer can change them. Without a
     * rate the client takes the published conditions as they are.
     */
    @Transactional
    public SolicitudCompra crear(Integer clienteId, Integer servicioId, Integer tarifaPorHora) {
        Usuario cliente = usuarios.findById(clienteId)
                .orElseThrow(() -> new IllegalArgumentException("El cliente no existe."));
        Servicio servicio = servicios.findById(servicioId).orElseThrow(ServicioNoEncontradoException::new);
        if (servicio.getEstado() != EstadoServicio.DISPONIBLE) {
            throw new SolicitudNoPermitidaException("Este servicio ya no está disponible.");
        }
        if (servicio.getOfertador().getId().equals(clienteId)) {
            throw new SolicitudNoPermitidaException("No puedes solicitar tu propio servicio.");
        }
        if (solicitudes.existsByClienteIdAndServicioIdAndEstado(clienteId, servicioId, EstadoSolicitud.NEGOCIANDO)) {
            throw new SolicitudNoPermitidaException("Ya tienes una solicitud en negociación para este servicio.");
        }
        int tarifa = tarifaPorHora != null ? tarifaPorHora : servicio.getTarifaPorHora();
        Instant ahora = Instant.now(reloj);
        SolicitudCompra solicitud = solicitudes.save(new SolicitudCompra(cliente, servicio, ahora));
        propuestas.save(new Propuesta(solicitud, cliente, tarifa, servicio.getIntensidadHoraria(), 1, ahora));
        notificador.notificar(servicio.getOfertador(), solicitud, TipoNotificacion.SOLICITUD_RECIBIDA,
                cliente.getNombre() + " quiere contratar «" + servicio.getTitulo() + "» a " + pesos(tarifa)
                        + " por hora (" + servicio.getIntensidadHoraria() + " horas por semana).");
        return solicitud;
    }

    /** COMPRA-CLI-H02: la contraparte responde con una nueva tarifa (y horas semanales si es ofertador). */
    @Transactional
    public SolicitudCompra contraproponer(Integer solicitudId, Integer usuarioId, Integer tarifaPorHora, Integer intensidadHoraria) {
        SolicitudCompra solicitud = solicitudes.findById(solicitudId)
            .orElseThrow(SolicitudNoEncontradaException::new);

        exigirParticipante(solicitud, usuarioId);
        if (solicitud.getEstado() != EstadoSolicitud.NEGOCIANDO) {
            throw new SolicitudNoPermitidaException("La solicitud no se encuentra en negociación.");
        }

        // Obtener la propuesta vigente (la última ronda)
        Propuesta ultimaPropuesta = propuestas.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitudId)
                .orElseThrow(() -> new IllegalStateException("La solicitud no contiene propuestas previas."));

        // Regla de turnos: solo la contraparte puede responder
        if (ultimaPropuesta.getAutor().getId().equals(usuarioId)) {
            throw new SolicitudNoPermitidaException("Debes esperar la respuesta de la otra persona antes de contraproponer.");
        }

        Usuario autor = usuarios.findById(usuarioId)
                .orElseThrow(() -> new IllegalArgumentException("El usuario no existe."));

        boolean esCliente = solicitud.getCliente().getId().equals(usuarioId);

        // Si la tarifa enviada es nula, mantiene la de la última propuesta
        int tarifa = tarifaPorHora != null ? tarifaPorHora : ultimaPropuesta.getTarifaPorHora();

        // El cliente no modifica la intensidad horaria; solo el ofertador puede cambiarla
        int intensidad = esCliente 
                ? ultimaPropuesta.getIntensidadHoraria() 
                : (intensidadHoraria != null ? intensidadHoraria : ultimaPropuesta.getIntensidadHoraria());

        // Una contrapropuesta debe cambiar algo: si queda igual a la vigente, no es una propuesta nueva
        if (tarifa == ultimaPropuesta.getTarifaPorHora()
                && intensidad == ultimaPropuesta.getIntensidadHoraria()) {
            throw new SolicitudNoPermitidaException(
                    "Tu contrapropuesta no cambia las condiciones vigentes. Modifica la tarifa o acepta la propuesta.");
        }         

        Instant ahora = Instant.now(reloj);

        // Crear la nueva propuesta incrementando el número de ronda
        Propuesta nuevaPropuesta = new Propuesta(
                solicitud,
                autor,
                tarifa,
                intensidad,
                ultimaPropuesta.getNumeroRonda() + 1,
                ahora
        );
        propuestas.save(nuevaPropuesta);

        // Actualizar la última fecha de movimiento en la solicitud
        solicitud.registrarActividad(ahora);
        solicitudes.save(solicitud);
        Usuario destinatario = esCliente ? solicitud.getServicio().getOfertador() : solicitud.getCliente();
        notificador.notificar(destinatario, solicitud, TipoNotificacion.CONTRAPROPUESTA_RECIBIDA,
                autor.getNombre() + " envió una contrapropuesta para «" + solicitud.getServicio().getTitulo()
                        + "» a " + pesos(tarifa) + " por hora (" + intensidad + " horas por semana).");
        return solicitud;
    }

    /** Acepta la propuesta vigente sin cancelar otras solicitudes del cliente. */
    @Transactional
    public SolicitudCompra aceptar(Integer solicitudId, Integer usuarioId, Integer propuestaId) {
        return aceptar(solicitudId, usuarioId, propuestaId, List.of());
    }

    /**
     * La contraparte acepta la propuesta vigente: la solicitud y el servicio pasan a estar ACTIVA/ACTIVO.
     * Un servicio admite un solo acuerdo activo: si otra solicitud del mismo servicio ya lo activó,
     * incluso en una aceptación concurrente, esta falla con {@link SolicitudNoPermitidaException},
     * no cambia nada ni notifica, y la solicitud sigue en negociación.
     * <p>
     * COMPRA-CLI-H04: si acepta el cliente, en la misma transacción se cancelan las solicitudes que él
     * eligió en {@code cancelar} entre sus otras negociaciones abiertas, y se avisa a esos ofertadores.
     * Los identificadores que no son negociaciones abiertas del cliente se ignoran; si alguno ya tiene
     * un acuerdo activo del cliente, la aceptación falla sin cambiar nada.
     * <p>
     * La transacción escribe antes de leer: en SQLite, una transacción que leyó y luego intenta
     * escribir puede fallar con SQLITE_BUSY en lugar de esperar el bloqueo. Al tomar el servicio
     * primero, una aceptación concurrente espera y luego encuentra el servicio ya activo. Si la
     * aceptación no es válida, la excepción deshace esa toma.
     */
    @Transactional
    public SolicitudCompra aceptar(Integer solicitudId, Integer usuarioId, Integer propuestaId,
            Collection<Integer> cancelar) {
        boolean servicioTomado = servicios.activarSiDisponible(solicitudId) == 1;
        SolicitudCompra solicitud = solicitudes.findById(solicitudId)
                .orElseThrow(SolicitudNoEncontradaException::new);

        exigirParticipante(solicitud, usuarioId);
        if (solicitud.getEstado() != EstadoSolicitud.NEGOCIANDO) {
            throw new SolicitudNoPermitidaException("La solicitud no se encuentra en negociación.");
        }

        Propuesta ultimaPropuesta = propuestas.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitudId)
                .orElseThrow(() -> new IllegalStateException("La solicitud no contiene propuestas previas."));

        // No puedes aceptar tu propia propuesta
        if (ultimaPropuesta.getAutor().getId().equals(usuarioId)) {
            throw new SolicitudNoPermitidaException("No puedes aceptar tu propia propuesta.");
        }

        if (!ultimaPropuesta.getId().equals(propuestaId)) {
            throw new SolicitudNoPermitidaException("La propuesta cambió. Revisa las condiciones actuales antes de aceptar.");
        }
        if (!servicioTomado) {
            throw new SolicitudNoPermitidaException(solicitud.getServicio().getEstado() == EstadoServicio.ACTIVO
                    ? "Este servicio ya tiene un acuerdo activo con otro cliente. No se registró el acuerdo."
                    : "Este servicio ya no está disponible. No se registró el acuerdo.");
        }
        boolean aceptaCliente = solicitud.getCliente().getId().equals(usuarioId);
        // Solo la primera aceptación de la misma búsqueda genera el acuerdo, aunque llegue desde otra pestaña
        if (aceptaCliente && !cancelar.isEmpty() && solicitudes.findAllById(cancelar).stream()
                .anyMatch(otra -> otra.getCliente().getId().equals(usuarioId)
                        && otra.getEstado() == EstadoSolicitud.ACTIVA)) {
            throw new SolicitudNoPermitidaException(
                    "Ya tienes un acuerdo activo en una de las solicitudes que marcaste. No se registró el acuerdo.");
        }
        Instant ahora = Instant.now(reloj);

        // Cambiar la solicitud a activa; el servicio ya quedó activo al tomarlo
        solicitud.activar(ahora);
        solicitudes.save(solicitud);
        Servicio servicio = solicitud.getServicio();

        String mensaje = "Acuerdo confirmado para «" + servicio.getTitulo() + "» entre "
                + solicitud.getCliente().getNombre() + " y " + servicio.getOfertador().getNombre()
                + " a " + pesos(ultimaPropuesta.getTarifaPorHora()) + " por hora ("
                + ultimaPropuesta.getIntensidadHoraria() + " horas por semana). El servicio está activo.";
        notificador.notificar(solicitud.getCliente(), solicitud, TipoNotificacion.ACUERDO_CONFIRMADO, mensaje);
        notificador.notificar(servicio.getOfertador(), solicitud, TipoNotificacion.ACUERDO_CONFIRMADO, mensaje);

        if (aceptaCliente && !cancelar.isEmpty()) {
            for (SolicitudCompra otra : otrasNegociacionesDe(usuarioId, solicitudId)) {
                if (!cancelar.contains(otra.getId())) {
                    continue;
                }
                otra.cancelar(ahora);
                solicitudes.save(otra);
                notificador.notificar(otra.getServicio().getOfertador(), otra, TipoNotificacion.SOLICITUD_RECHAZADA,
                        solicitud.getCliente().getNombre() + " contrató otro servicio y canceló su solicitud de «"
                                + otra.getServicio().getTitulo() + "».");
            }
        }

        return solicitud;
    }

    /**
     * COMPRA-CLI-H05: el cliente confirma la finalización del servicio contratado. Marca la
     * solicitud como CERRADA y el servicio como CERRADO, conserva el historial y notifica al ofertador.
     */
    @Transactional
    public SolicitudCompra confirmarFinalizacion(Integer solicitudId, Integer usuarioId) {
        SolicitudCompra solicitud = solicitudes.findById(solicitudId)
                .orElseThrow(SolicitudNoEncontradaException::new);

        if (!solicitud.getCliente().getId().equals(usuarioId)) {
            throw new SolicitudNoPermitidaException("Solo el cliente puede confirmar la finalización del servicio.");
        }
        if (solicitud.getEstado() != EstadoSolicitud.ACTIVA) {
            throw new SolicitudNoPermitidaException("Solo se puede finalizar una solicitud que esté activa.");
        }

        Propuesta acuerdo = propuestas.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitudId)
                .orElseThrow(() -> new IllegalStateException("No existe una propuesta acordada para esta solicitud."));

        Instant ahora = Instant.now(reloj);
        solicitud.cerrar(ahora);
        solicitudes.save(solicitud);

        Servicio servicio = solicitud.getServicio();
        servicio.cerrar();
        servicios.save(servicio);

        notificador.notificar(
                servicio.getOfertador(),
                solicitud,
                TipoNotificacion.SERVICIO_FINALIZADO,
                solicitud.getCliente().getNombre() + " confirmó la finalización del servicio «"
                        + servicio.getTitulo() + "» (" + pesos(acuerdo.getTarifaPorHora()) + " por hora, "
                        + acuerdo.getIntensidadHoraria() + " horas por semana). La solicitud quedó cerrada.");

        return solicitud;
    }
    
    /**
     * The offerer rejects without a counterproposal: the request becomes CANCELADA, the client is
     * notified and the service stays as it was (still available).
     */
    @Transactional
    public SolicitudCompra rechazar(Integer solicitudId, Integer usuarioId) {
        SolicitudCompra solicitud = solicitudes.findById(solicitudId)
                .orElseThrow(SolicitudNoEncontradaException::new);
        Servicio servicio = solicitud.getServicio();
        if (!servicio.getOfertador().getId().equals(usuarioId)) {
            throw new SolicitudNoPermitidaException("Solo el ofertador puede rechazar la solicitud.");
        }
        solicitud.cancelar(Instant.now(reloj));
        solicitudes.save(solicitud);
        notificador.notificar(solicitud.getCliente(), solicitud, TipoNotificacion.SOLICITUD_RECHAZADA,
                servicio.getOfertador().getNombre() + " rechazó tu solicitud de «" + servicio.getTitulo()
                        + "». El servicio sigue disponible.");
        return solicitud;
    }

    /**
     * COMPRA-CLI-H03: el cliente se retira de una negociación abierta. La solicitud queda
     * CANCELADA, se notifica al ofertador y el servicio sigue disponible.
     */
    @Transactional
    public SolicitudCompra retirar(Integer solicitudId, Integer usuarioId) {
        SolicitudCompra solicitud = solicitudes.findById(solicitudId)
                .orElseThrow(SolicitudNoEncontradaException::new);
        if (!solicitud.getCliente().getId().equals(usuarioId)) {
            throw new SolicitudNoPermitidaException("Solo el cliente puede retirarse de la solicitud.");
        }
        Servicio servicio = solicitud.getServicio();
        solicitud.cancelar(Instant.now(reloj));
        solicitudes.save(solicitud);
         // SOLICITUD_RECHAZADA cubre todo cierre de una negociación sin acuerdo (rechazo, retiro o vencimiento);
        // el motivo se distingue en el mensaje.
        notificador.notificar(servicio.getOfertador(), solicitud, TipoNotificacion.SOLICITUD_RECHAZADA,
                solicitud.getCliente().getNombre() + " se retiró de la negociación de «" + servicio.getTitulo()
                        + "». El servicio sigue disponible.");
        return solicitud;
    }

    /** Tiempo sin respuesta del ofertador, tras una propuesta del cliente, antes de cerrar la solicitud. */
    static final Duration PLAZO_INACTIVIDAD = Duration.ofDays(7);

    /**
     * Cierra las negociaciones en las que el ofertador no respondió en una semana a la
     * última propuesta del cliente. Cada una queda CANCELADA, se notifica al cliente y el servicio
     * sigue disponible. Devuelve cuántas cerró.
     */
    @Transactional
    public int cerrarInactivas(Instant ahora) {
        Instant limite = ahora.minus(PLAZO_INACTIVIDAD);
        int cerradas = 0;
        for (SolicitudCompra solicitud : solicitudes.findByEstado(EstadoSolicitud.NEGOCIANDO)) {
            if (solicitud.getFechaUltimaActividad().isAfter(limite)) {
                continue;
            }
            Propuesta ultima = propuestas.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitud.getId())
                    .orElseThrow(() -> new IllegalStateException("La solicitud no contiene propuestas previas."));
            if (!ultima.getAutor().getId().equals(solicitud.getCliente().getId())) {
                continue;
            }
            Servicio servicio = solicitud.getServicio();
            solicitud.cancelar(ahora);
            solicitudes.save(solicitud);
            notificador.notificar(solicitud.getCliente(), solicitud, TipoNotificacion.SOLICITUD_RECHAZADA,
                    servicio.getOfertador().getNombre() + " no respondió en una semana a tu propuesta para «"
                            + servicio.getTitulo() + "». La solicitud se cerró por inactividad y el servicio sigue disponible.");
            cerradas++;
        }
        return cerradas;
    }

    /** COMPRA-CLI-H04: the client's other requests still in negotiation, oldest first. */
    @Transactional(readOnly = true)
    public List<SolicitudCompra> otrasNegociacionesDe(Integer clienteId, Integer solicitudId) {
        return solicitudes.findByClienteIdAndEstadoOrderByFechaCreacionAsc(clienteId, EstadoSolicitud.NEGOCIANDO)
                .stream().filter(otra -> !otra.getId().equals(solicitudId)).toList();
    }

    /**
     * INICIO-USR-H01: solicitudes en negociación o activas en las que participa el usuario, con su rol
     * y si la siguiente respuesta le corresponde.
     */
    @Transactional(readOnly = true)
    public List<SolicitudEnCurso> enCursoDe(Integer usuarioId) {
        return solicitudes.deParticipanteEnEstados(usuarioId,
                        List.of(EstadoSolicitud.NEGOCIANDO, EstadoSolicitud.ACTIVA))
                .stream()
                .map(solicitud -> {
                    boolean esCliente = solicitud.getCliente().getId().equals(usuarioId);
                    boolean esMiTurno = solicitud.getEstado() == EstadoSolicitud.NEGOCIANDO
                            && propuestas.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitud.getId())
                                    .map(ultima -> !ultima.getAutor().getId().equals(usuarioId))
                                    .orElse(false);
                    return new SolicitudEnCurso(solicitud, esCliente, esMiTurno);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<SolicitudCompra> buscarPorId(Integer id) {
        return solicitudes.findById(id);
    }

    /** The proposals of a request, oldest round first: the negotiation history. */
    @Transactional(readOnly = true)
    public List<Propuesta> propuestasDe(Integer solicitudId) {
        return propuestas.findBySolicitudIdOrderByNumeroRondaAsc(solicitudId);
    }

    private static void exigirParticipante(SolicitudCompra solicitud, Integer usuarioId) {
        if (!solicitud.getCliente().getId().equals(usuarioId)
                && !solicitud.getServicio().getOfertador().getId().equals(usuarioId)) {
            throw new SolicitudNoPermitidaException("Solo las partes de la solicitud pueden modificarla.");
        }
    }

    private static String pesos(int valor) {
        return "$" + NumberFormat.getIntegerInstance(COLOMBIA).format(valor) + " COP";
    }
}
