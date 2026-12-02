package com.atenea.unimarket.negocio;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.atenea.unimarket.datos.modelo.EstadoServicio;
import com.atenea.unimarket.datos.modelo.EstadoSolicitud;
import com.atenea.unimarket.datos.modelo.Notificacion;
import com.atenea.unimarket.datos.modelo.Propuesta;
import com.atenea.unimarket.datos.modelo.SolicitudCompra;
import com.atenea.unimarket.datos.modelo.TipoNotificacion;
import com.atenea.unimarket.datos.repositorio.NotificacionRepository;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.PropuestaRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/solicitud-service-test.db")
class SolicitudCompraServiceTests {

    @Autowired
    SolicitudCompraService solicitudes;

    @Autowired
    NotificacionService notificaciones;

    @Autowired
    PerfilService perfiles;

    @Autowired
    ServicioService catalogo;

    @Autowired
    SolicitudCompraRepository solicitudRepository;

    @Autowired
    PropuestaRepository propuestaRepository;

    @Autowired
    NotificacionRepository notificacionRepository;

    @Autowired
    ServicioRepository servicios;

    @Autowired
    PerfilRepository perfilRepository;

    @Autowired
    UsuarioRepository usuarios;

    @Autowired
    JdbcTemplate jdbc;

    Integer anaId;
    Integer betoId;
    Integer servicioId;

    @BeforeEach
    void preparar() {
        notificacionRepository.deleteAll();
        propuestaRepository.deleteAll();
        solicitudRepository.deleteAll();
        servicios.deleteAll();
        perfilRepository.deleteAll();
        usuarios.deleteAll();
        anaId = perfiles.registrar("sub-ana", "ana@unal.edu.co", "Ana", "3001234567", List.of()).getUsuario().getId();
        betoId = perfiles.registrar("sub-beto", "beto@unal.edu.co", "Beto", "3109876543", List.of()).getUsuario().getId();
        Integer tutorias = catalogo.categorias().stream().filter(c -> c.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
        servicioId = catalogo.publicar(anaId, new DatosServicio(tutorias, "Cálculo I",
                "Tutorías de cálculo diferencial.", 25000, 4, null, null, List.of())).getId();
    }

    @Test
    void contraproponerNotificaSoloALaContraparteConLasCondicionesVigentes() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();

        solicitudes.contraproponer(solicitudId, anaId, 30000, 6);

        List<Notificacion> delCliente = notificaciones.deUsuario(betoId);
        assertThat(delCliente).hasSize(1);
        assertThat(delCliente.getFirst().getTipo()).isEqualTo(TipoNotificacion.CONTRAPROPUESTA_RECIBIDA);
        assertThat(delCliente.getFirst().getSolicitud().getId()).isEqualTo(solicitudId);
        assertThat(delCliente.getFirst().getMensaje()).contains("Ana", "Cálculo I", "$30.000 COP", "6 horas por semana");
        assertThat(notificaciones.deUsuario(anaId)).hasSize(1);

        solicitudes.contraproponer(solicitudId, betoId, 28000, null);;

        List<Notificacion> delOfertador = notificaciones.deUsuario(anaId);
        assertThat(delOfertador).hasSize(2);
        assertThat(delOfertador.getFirst().getTipo()).isEqualTo(TipoNotificacion.CONTRAPROPUESTA_RECIBIDA);
        assertThat(delOfertador.getFirst().getSolicitud().getId()).isEqualTo(solicitudId);
        assertThat(delOfertador.getFirst().getMensaje()).contains("Beto", "Cálculo I", "$28.000 COP", "6 horas por semana");
        assertThat(notificaciones.deUsuario(betoId)).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aceptarNotificaElAcuerdoAAmbasPartesSinDuplicarlo(boolean aceptaCliente) {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, 20000).getId();
        if (aceptaCliente) {
            solicitudes.contraproponer(solicitudId, anaId, 30000, 6);
        }
        Integer aceptanteId = aceptaCliente ? betoId : anaId;

        solicitudes.aceptar(solicitudId, aceptanteId, vigente(solicitudId));

        for (Integer destinatarioId : List.of(anaId, betoId)) {
            List<Notificacion> acuerdos = notificaciones.deUsuario(destinatarioId).stream()
                    .filter(n -> n.getTipo() == TipoNotificacion.ACUERDO_CONFIRMADO).toList();
            assertThat(acuerdos).hasSize(1);
            assertThat(acuerdos.getFirst().getSolicitud().getId()).isEqualTo(solicitudId);
            assertThat(acuerdos.getFirst().getMensaje()).contains("Cálculo I", "Ana", "Beto",
                    aceptaCliente ? "$30.000 COP" : "$20.000 COP",
                    aceptaCliente ? "6 horas por semana" : "4 horas por semana");
        }
        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado()).isEqualTo(EstadoSolicitud.ACTIVA);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.ACTIVO);

        long cantidad = notificacionRepository.count();
        assertThatThrownBy(() -> solicitudes.aceptar(solicitudId, aceptanteId, vigente(solicitudId)))
                .isInstanceOf(SolicitudNoPermitidaException.class);
        assertThat(notificacionRepository.count()).isEqualTo(cantidad);
    }

    @Test
    void unServicioAdmiteUnSoloAcuerdoAunqueElOfertadorAcepteDosSolicitudes() {
        Integer carlosId = perfiles.registrar("sub-carlos", "carlos@unal.edu.co", "Carlos", "3001112233", List.of())
                .getUsuario().getId();
        Integer lauraId = perfiles.registrar("sub-laura", "laura@unal.edu.co", "Laura", "3002223344", List.of())
                .getUsuario().getId();
        Integer deCarlos = solicitudes.crear(carlosId, servicioId, null).getId();
        Integer deLaura = solicitudes.crear(lauraId, servicioId, null).getId();
        Integer propuestaLaura = vigente(deLaura);
        long avisos = notificacionRepository.count();

        solicitudes.aceptar(deCarlos, anaId, vigente(deCarlos));

        assertThatThrownBy(() -> solicitudes.aceptar(deLaura, anaId, propuestaLaura))
                .isInstanceOf(SolicitudNoPermitidaException.class)
                .hasMessageContaining("ya tiene un acuerdo activo");
        assertThat(solicitudRepository.findById(deCarlos).orElseThrow().getEstado()).isEqualTo(EstadoSolicitud.ACTIVA);
        assertThat(solicitudRepository.findById(deLaura).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.ACTIVO);
        List<Notificacion> acuerdos = notificacionRepository.findAll().stream()
                .filter(n -> n.getTipo() == TipoNotificacion.ACUERDO_CONFIRMADO).toList();
        assertThat(acuerdos).hasSize(2).allSatisfy(n -> assertThat(n.getSolicitud().getId()).isEqualTo(deCarlos));
        assertThat(notificacionRepository.count()).isEqualTo(avisos + 2);
        assertThat(notificaciones.deUsuario(lauraId)).isEmpty();
    }

    @Test
    void entreAceptacionesConcurrentesDelMismoServicioSoloUnaRegistraElAcuerdo() throws Exception {
        int clientes = 4;
        List<Integer> pendientes = new ArrayList<>();
        for (int i = 0; i < clientes; i++) {
            Integer clienteId = perfiles.registrar("sub-cliente-" + i, "cliente" + i + "@unal.edu.co", "Cliente " + i,
                    "300555000" + i, List.of()).getUsuario().getId();
            pendientes.add(solicitudes.crear(clienteId, servicioId, null).getId());
        }
        List<Integer> propuestasVigentes = pendientes.stream().map(this::vigente).toList();
        long avisos = notificacionRepository.count();

        CyclicBarrier salida = new CyclicBarrier(clientes);
        ExecutorService hilos = Executors.newFixedThreadPool(clientes);
        List<Future<?>> intentos = new ArrayList<>();
        try {
            for (int i = 0; i < clientes; i++) {
                Integer solicitudId = pendientes.get(i);
                Integer propuestaId = propuestasVigentes.get(i);
                intentos.add(hilos.submit(() -> {
                    salida.await();
                    return solicitudes.aceptar(solicitudId, anaId, propuestaId);
                }));
            }
            int aceptadas = 0;
            for (Future<?> intento : intentos) {
                try {
                    intento.get();
                    aceptadas++;
                } catch (java.util.concurrent.ExecutionException fallo) {
                    assertThat(fallo.getCause()).isInstanceOf(SolicitudNoPermitidaException.class)
                            .hasMessageContaining("ya tiene un acuerdo activo");
                }
            }
            assertThat(aceptadas).isEqualTo(1);
        } finally {
            hilos.shutdownNow();
        }

        List<SolicitudCompra> activas = solicitudRepository.findAll().stream()
                .filter(s -> s.getEstado() == EstadoSolicitud.ACTIVA).toList();
        assertThat(activas).hasSize(1);
        assertThat(solicitudRepository.findAll().stream().filter(s -> s.getEstado() == EstadoSolicitud.NEGOCIANDO))
                .hasSize(clientes - 1);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.ACTIVO);
        assertThat(notificacionRepository.count()).isEqualTo(avisos + 2);
        assertThat(notificacionRepository.findAll().stream()
                .filter(n -> n.getTipo() == TipoNotificacion.ACUERDO_CONFIRMADO))
                .hasSize(2).allSatisfy(n -> assertThat(n.getSolicitud().getId()).isEqualTo(activas.getFirst().getId()));
    }

    @Test
    void operacionesInvalidasNoNotifican() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();

        assertThatThrownBy(() -> solicitudes.contraproponer(solicitudId, betoId, 30000, null))
                .isInstanceOf(SolicitudNoPermitidaException.class);
        assertThatThrownBy(() -> solicitudes.aceptar(solicitudId, betoId, vigente(solicitudId)))
                .isInstanceOf(SolicitudNoPermitidaException.class);
        assertThatThrownBy(() -> solicitudes.contraproponer(solicitudId, anaId, 0, 6))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(notificacionRepository.count()).isEqualTo(1);
    }

        @Test
    void unaContrapropuestaSinCambiosSeRechazaYNoGuardaNiNotificaNada() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, 20000).getId();

        assertThatThrownBy(() -> solicitudes.contraproponer(solicitudId, anaId, 20000, 4))
                .isInstanceOf(SolicitudNoPermitidaException.class)
                .hasMessageContaining("no cambia");

        assertThat(propuestaRepository.findBySolicitudIdOrderByNumeroRondaAsc(solicitudId)).hasSize(1);
        assertThat(notificacionRepository.count()).isEqualTo(1);
    }

    @Test
    void crearConLasCondicionesPublicadasRegistraLaSolicitudYSuPrimeraPropuesta() {
        SolicitudCompra creada = solicitudes.crear(betoId, servicioId, null);

        SolicitudCompra guardada = solicitudRepository.findById(creada.getId()).orElseThrow();
        assertThat(guardada.getEstado()).isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(guardada.getCliente().getId()).isEqualTo(betoId);
        assertThat(guardada.getServicio().getId()).isEqualTo(servicioId);
        assertThat(guardada.getFechaCreacion()).isNotNull();

        List<Propuesta> propuestas = solicitudes.propuestasDe(creada.getId());
        assertThat(propuestas).hasSize(1);
        Propuesta primera = propuestas.getFirst();
        assertThat(primera.getNumeroRonda()).isEqualTo(1);
        assertThat(primera.getAutor().getId()).isEqualTo(betoId);
        assertThat(primera.getTarifaPorHora()).isEqualTo(25000);
        assertThat(primera.getIntensidadHoraria()).isEqualTo(4);
        assertThat(primera.getFechaEnvio()).isNotNull();
    }

    @Test
    void crearConOtraTarifaLaRegistraEnLaPrimeraPropuestaYConservaLaIntensidadPublicada() {
        SolicitudCompra creada = solicitudes.crear(betoId, servicioId, 20000);

        Propuesta primera = solicitudes.propuestasDe(creada.getId()).getFirst();
        assertThat(primera.getTarifaPorHora()).isEqualTo(20000);
        assertThat(primera.getIntensidadHoraria()).isEqualTo(4);
        assertThat(servicios.findById(servicioId).orElseThrow().getTarifaPorHora()).isEqualTo(25000);
    }

    @Test
    void crearNotificaAlOfertadorYElServicioSigueDisponible() {
        SolicitudCompra creada = solicitudes.crear(betoId, servicioId, null);

        List<Notificacion> delOfertador = notificaciones.deUsuario(anaId);
        assertThat(delOfertador).hasSize(1);
        assertThat(delOfertador.getFirst().getTipo()).isEqualTo(TipoNotificacion.SOLICITUD_RECIBIDA);
        assertThat(delOfertador.getFirst().getSolicitud().getId()).isEqualTo(creada.getId());
        assertThat(delOfertador.getFirst().getMensaje()).contains("Beto", "Cálculo I", "25.000");
        assertThat(notificaciones.deUsuario(betoId)).isEmpty();
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.DISPONIBLE);
    }

    @Test
    void noSePuedeSolicitarElPropioServicio() {
        assertThatThrownBy(() -> solicitudes.crear(anaId, servicioId, null))
                .isInstanceOf(SolicitudNoPermitidaException.class)
                .hasMessage("No puedes solicitar tu propio servicio.");
        assertThat(solicitudRepository.count()).isZero();
        assertThat(notificacionRepository.count()).isZero();
    }

    @Test
    void noSePuedeSolicitarUnServicioQueYaNoEstaDisponible() {
        jdbc.update("UPDATE servicio SET estado = 'CERRADO' WHERE id = ?", servicioId);

        assertThatThrownBy(() -> solicitudes.crear(betoId, servicioId, null))
                .isInstanceOf(SolicitudNoPermitidaException.class)
                .hasMessage("Este servicio ya no está disponible.");
        assertThat(solicitudRepository.count()).isZero();
    }

    @Test
    void noSePuedeSolicitarUnServicioInexistente() {
        assertThatThrownBy(() -> solicitudes.crear(betoId, 99999, null))
                .isInstanceOf(ServicioNoEncontradoException.class);
    }

    @Test
    void noSePuedeAbrirUnaSegundaSolicitudEnNegociacionParaElMismoServicio() {
        solicitudes.crear(betoId, servicioId, null);

        assertThatThrownBy(() -> solicitudes.crear(betoId, servicioId, 20000))
                .isInstanceOf(SolicitudNoPermitidaException.class)
                .hasMessage("Ya tienes una solicitud en negociación para este servicio.");
        assertThat(solicitudRepository.count()).isEqualTo(1);
        assertThat(notificacionRepository.count()).isEqualTo(1);
    }

    @Test
    void unaTarifaInvalidaNoDejaNadaGuardado() {
        for (int tarifa : new int[] {0, -5000}) {
            assertThatThrownBy(() -> solicitudes.crear(betoId, servicioId, tarifa))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(solicitudRepository.count()).isZero();
        assertThat(propuestaRepository.count()).isZero();
        assertThat(notificacionRepository.count()).isZero();
    }

    @Test
    void rechazarCancelaLaSolicitudNotificaAlClienteYElServicioSigueDisponible() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();

        solicitudes.rechazar(solicitudId, anaId);

        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.CANCELADA);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.DISPONIBLE);
        List<Notificacion> delCliente = notificaciones.deUsuario(betoId);
        assertThat(delCliente).hasSize(1);
        assertThat(delCliente.getFirst().getTipo()).isEqualTo(TipoNotificacion.SOLICITUD_RECHAZADA);
        assertThat(delCliente.getFirst().getMensaje()).contains("Ana", "Cálculo I");
    }

    @Test
    void despuesDeUnRechazoElClientePuedeSolicitarDeNuevo() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.rechazar(solicitudId, anaId);

        SolicitudCompra otra = solicitudes.crear(betoId, servicioId, 22000);

        assertThat(otra.getId()).isNotEqualTo(solicitudId);
        assertThat(otra.getEstado()).isEqualTo(EstadoSolicitud.NEGOCIANDO);
    }

    @Test
    void soloElOfertadorPuedeRechazar() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();

        assertThatThrownBy(() -> solicitudes.rechazar(solicitudId, betoId))
                .isInstanceOf(SolicitudNoPermitidaException.class);
        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(notificaciones.deUsuario(betoId)).isEmpty();
    }

    @Test
    void unaSolicitudYaRechazadaNoSePuedeRechazarDeNuevo() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.rechazar(solicitudId, anaId);

        assertThatThrownBy(() -> solicitudes.rechazar(solicitudId, anaId))
                .isInstanceOf(IllegalStateException.class);
        assertThat(notificaciones.deUsuario(betoId)).hasSize(1);
    }

    @Test
    void rechazarUnaSolicitudInexistenteFalla() {
        assertThatThrownBy(() -> solicitudes.rechazar(99999, anaId))
                .isInstanceOf(SolicitudNoEncontradaException.class);
    }
    private Integer vigente(Integer solicitudId) {
        return propuestaRepository.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitudId).orElseThrow().getId();
    }

        @Test
    void retirarseCancelaLaSolicitudNotificaAlOfertadorYElServicioSigueDisponible() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();

        solicitudes.retirar(solicitudId, betoId);

        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.CANCELADA);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.DISPONIBLE);
        List<Notificacion> delOfertador = notificaciones.deUsuario(anaId);
        assertThat(delOfertador).hasSize(2);
        assertThat(delOfertador.getFirst().getMensaje()).contains("Beto", "Cálculo I", "se retiró");
        assertThat(notificaciones.deUsuario(betoId)).isEmpty();
    }

    @Test
    void soloElClientePuedeRetirarse() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();

        assertThatThrownBy(() -> solicitudes.retirar(solicitudId, anaId))
                .isInstanceOf(SolicitudNoPermitidaException.class);
        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(notificaciones.deUsuario(anaId)).hasSize(1);
    }

    @Test
    void noSePuedeRetirarUnaSolicitudQueYaNoEstaEnNegociacion() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.retirar(solicitudId, betoId);

        assertThatThrownBy(() -> solicitudes.retirar(solicitudId, betoId))
                .isInstanceOf(IllegalStateException.class);
        assertThat(notificaciones.deUsuario(anaId)).hasSize(2);
    }

    @Test
    void tercerosNoPuedenAlterarNiAceptarUnaNegociacion() {
        Integer tercero = perfiles.registrar("sub-tercero", "tercero@unal.edu.co", "Tercero", "3201112233", List.of()).getUsuario().getId();
        Integer id = solicitudes.crear(betoId, servicioId, null).getId();
        assertThatThrownBy(() -> solicitudes.contraproponer(id, tercero, 1, 168))
                .isInstanceOf(SolicitudNoPermitidaException.class);
        assertThatThrownBy(() -> solicitudes.aceptar(id, tercero, vigente(id)))
                .isInstanceOf(SolicitudNoPermitidaException.class);
        assertThat(propuestaRepository.findBySolicitudIdOrderByNumeroRondaAsc(id)).hasSize(1);
        assertThat(notificacionRepository.count()).isEqualTo(1);
    }

    @Test
    void noAceptaUnaPropuestaDistintaDeLaMostrada() {
        Integer id = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.contraproponer(id, anaId, 30000, 6);
        Integer mostrada = vigente(id);
        solicitudes.contraproponer(id, betoId, 26000, null);
        solicitudes.contraproponer(id, anaId, 90000, 100);
        long avisos = notificacionRepository.count();
        assertThatThrownBy(() -> solicitudes.aceptar(id, betoId, mostrada))
                .isInstanceOf(SolicitudNoPermitidaException.class).hasMessageContaining("cambió");
        assertThat(solicitudRepository.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.DISPONIBLE);
        assertThat(notificacionRepository.count()).isEqualTo(avisos);
    }

    @Test
    void cierraLaSolicitudSiElOfertadorNoRespondeEnUnaSemana() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, 20000).getId();

        int cerradas = solicitudes.cerrarInactivas(Instant.now().plus(8, ChronoUnit.DAYS));

        assertThat(cerradas).isEqualTo(1);
        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.CANCELADA);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.DISPONIBLE);
        List<Notificacion> delCliente = notificaciones.deUsuario(betoId);
        assertThat(delCliente).hasSize(1);
        assertThat(delCliente.getFirst().getTipo()).isEqualTo(TipoNotificacion.SOLICITUD_RECHAZADA);
        assertThat(delCliente.getFirst().getMensaje()).contains("Ana", "Cálculo I", "inactividad");
    }

    @Test
    void noCierraUnaSolicitudConActividadReciente() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, 20000).getId();

        assertThat(solicitudes.cerrarInactivas(Instant.now().plus(6, ChronoUnit.DAYS))).isZero();

        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(notificaciones.deUsuario(betoId)).isEmpty();
    }

    @Test
    void noCierraSiLaUltimaPropuestaEsDelOfertador() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, 20000).getId();
        solicitudes.contraproponer(solicitudId, anaId, 30000, 6);

        assertThat(solicitudes.cerrarInactivas(Instant.now().plus(8, ChronoUnit.DAYS))).isZero();

        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.NEGOCIANDO);
    }

    @Test
    void noTocaLasSolicitudesQueYaNoEstanEnNegociacion() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.rechazar(solicitudId, anaId);

        assertThat(solicitudes.cerrarInactivas(Instant.now().plus(8, ChronoUnit.DAYS))).isZero();

        assertThat(notificaciones.deUsuario(betoId)).hasSize(1);
    }

    @Test
    void confirmarFinalizacionCierraLaSolicitudYElServicioYAvisaAlOfertador() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        long avisos = notificacionRepository.count();

        solicitudes.confirmarFinalizacion(solicitudId, betoId);

        assertThat(solicitudRepository.findById(solicitudId).orElseThrow().getEstado())
                .isEqualTo(EstadoSolicitud.CERRADA);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.CERRADO);
        assertThat(propuestaRepository.findBySolicitudIdOrderByNumeroRondaAsc(solicitudId)).hasSize(1);
        assertThat(notificacionRepository.count()).isEqualTo(avisos + 1);
        assertThat(notificaciones.deUsuario(anaId).getFirst()).satisfies(n -> {
            assertThat(n.getTipo()).isEqualTo(TipoNotificacion.SERVICIO_FINALIZADO);
            assertThat(n.getSolicitud().getId()).isEqualTo(solicitudId);
            assertThat(n.getMensaje()).contains("Beto", "Cálculo I", "$25.000 COP", "4 horas por semana");
        });
    }

    @Test
    void soloElClienteConfirmaLaFinalizacionDeUnaSolicitudActiva() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();

        assertThatThrownBy(() -> solicitudes.confirmarFinalizacion(solicitudId, betoId))
                .isInstanceOf(SolicitudNoPermitidaException.class).hasMessageContaining("activa");

        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        long avisos = notificacionRepository.count();

        assertThatThrownBy(() -> solicitudes.confirmarFinalizacion(solicitudId, anaId))
                .isInstanceOf(SolicitudNoPermitidaException.class).hasMessageContaining("Solo el cliente");
        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        assertThatThrownBy(() -> solicitudes.confirmarFinalizacion(solicitudId, betoId))
                .isInstanceOf(SolicitudNoPermitidaException.class).hasMessageContaining("activa");

        assertThat(notificacionRepository.count()).isEqualTo(avisos + 1);
        assertThat(servicios.findById(servicioId).orElseThrow().getEstado()).isEqualTo(EstadoServicio.CERRADO);
    }

    @Test
    void alAceptarElClienteCancelaSoloLasOtrasSolicitudesQueElige() {
        Integer carlosId = perfiles.registrar("sub-carlos", "carlos@unal.edu.co", "Carlos", "3001112233", List.of())
                .getUsuario().getId();
        Integer lauraId = perfiles.registrar("sub-laura", "laura@unal.edu.co", "Laura", "3002223344", List.of())
                .getUsuario().getId();
        Integer elegida = solicitudes.crear(betoId, servicioId, null).getId();
        Integer repetida = solicitudes.crear(betoId, publicarDe(carlosId, "Cálculo con Carlos"), null).getId();
        Integer distinta = solicitudes.crear(betoId, publicarDe(carlosId, "Inglés"), null).getId();
        Integer ajena = solicitudes.crear(lauraId, publicarDe(carlosId, "Física"), null).getId();
        solicitudes.contraproponer(elegida, anaId, 30000, 6);

        assertThat(solicitudes.otrasNegociacionesDe(betoId, elegida)).extracting(SolicitudCompra::getId)
                .containsExactly(repetida, distinta);
        long avisos = notificacionRepository.count();

        solicitudes.aceptar(elegida, betoId, vigente(elegida), List.of(repetida, ajena));

        assertThat(estado(elegida)).isEqualTo(EstadoSolicitud.ACTIVA);
        assertThat(estado(repetida)).isEqualTo(EstadoSolicitud.CANCELADA);
        assertThat(estado(distinta)).isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(estado(ajena)).isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(notificacionRepository.count()).isEqualTo(avisos + 3);
        assertThat(notificaciones.deUsuario(carlosId).getFirst()).satisfies(n -> {
            assertThat(n.getTipo()).isEqualTo(TipoNotificacion.SOLICITUD_RECHAZADA);
            assertThat(n.getSolicitud().getId()).isEqualTo(repetida);
            assertThat(n.getMensaje()).contains("Beto contrató otro servicio", "Cálculo con Carlos");
        });
    }

    @Test
    void alAceptarElOfertadorNoSeCancelanOtrasSolicitudesDelCliente() {
        Integer carlosId = perfiles.registrar("sub-carlos", "carlos@unal.edu.co", "Carlos", "3001112233", List.of())
                .getUsuario().getId();
        Integer elegida = solicitudes.crear(betoId, servicioId, null).getId();
        Integer otra = solicitudes.crear(betoId, publicarDe(carlosId, "Cálculo con Carlos"), null).getId();

        solicitudes.aceptar(elegida, anaId, vigente(elegida), List.of(otra));

        assertThat(estado(elegida)).isEqualTo(EstadoSolicitud.ACTIVA);
        assertThat(estado(otra)).isEqualTo(EstadoSolicitud.NEGOCIANDO);
    }

    @Test
    void siElClienteAceptaDosOfertasALaVezCancelandoLaOtraSoloUnaGeneraElAcuerdo() throws Exception {
        Integer carlosId = perfiles.registrar("sub-carlos", "carlos@unal.edu.co", "Carlos", "3001112233", List.of())
                .getUsuario().getId();
        Integer deAna = solicitudes.crear(betoId, servicioId, null).getId();
        Integer deCarlos = solicitudes.crear(betoId, publicarDe(carlosId, "Cálculo con Carlos"), null).getId();
        solicitudes.contraproponer(deAna, anaId, 30000, 6);
        solicitudes.contraproponer(deCarlos, carlosId, 27000, 4);
        Integer propuestaAna = vigente(deAna);
        Integer propuestaCarlos = vigente(deCarlos);

        CyclicBarrier salida = new CyclicBarrier(2);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            Future<?> conAna = hilos.submit(() -> {
                salida.await();
                return solicitudes.aceptar(deAna, betoId, propuestaAna, List.of(deCarlos));
            });
            Future<?> conCarlos = hilos.submit(() -> {
                salida.await();
                return solicitudes.aceptar(deCarlos, betoId, propuestaCarlos, List.of(deAna));
            });
            int aceptadas = 0;
            for (Future<?> intento : List.of(conAna, conCarlos)) {
                try {
                    intento.get();
                    aceptadas++;
                } catch (java.util.concurrent.ExecutionException fallo) {
                    assertThat(fallo.getCause()).isInstanceOf(SolicitudNoPermitidaException.class)
                            .hasMessageContaining("no se encuentra en negociación");
                }
            }
            assertThat(aceptadas).isEqualTo(1);
        } finally {
            hilos.shutdownNow();
        }

        assertThat(List.of(estado(deAna), estado(deCarlos)))
                .containsExactlyInAnyOrder(EstadoSolicitud.ACTIVA, EstadoSolicitud.CANCELADA);
        assertThat(notificacionRepository.findAll().stream()
                .filter(n -> n.getTipo() == TipoNotificacion.ACUERDO_CONFIRMADO)).hasSize(2);
    }

    @Test
    void noAceptaSiElClienteMarcoUnaSolicitudQueYaTieneAcuerdo() {
        Integer carlosId = perfiles.registrar("sub-carlos", "carlos@unal.edu.co", "Carlos", "3001112233", List.of())
                .getUsuario().getId();
        Integer deAna = solicitudes.crear(betoId, servicioId, null).getId();
        Integer deCarlos = solicitudes.crear(betoId, publicarDe(carlosId, "Cálculo con Carlos"), null).getId();
        solicitudes.contraproponer(deAna, anaId, 30000, 6);
        solicitudes.contraproponer(deCarlos, carlosId, 27000, 4);
        Integer propuestaCarlos = vigente(deCarlos);
        solicitudes.aceptar(deAna, betoId, vigente(deAna), List.of());
        long avisos = notificacionRepository.count();

        assertThatThrownBy(() -> solicitudes.aceptar(deCarlos, betoId, propuestaCarlos, List.of(deAna)))
                .isInstanceOf(SolicitudNoPermitidaException.class)
                .hasMessageContaining("Ya tienes un acuerdo activo");

        assertThat(estado(deAna)).isEqualTo(EstadoSolicitud.ACTIVA);
        assertThat(estado(deCarlos)).isEqualTo(EstadoSolicitud.NEGOCIANDO);
        assertThat(servicios.findById(solicitudRepository.findById(deCarlos).orElseThrow().getServicio().getId())
                .orElseThrow().getEstado()).isEqualTo(EstadoServicio.DISPONIBLE);
        assertThat(notificacionRepository.count()).isEqualTo(avisos);
    }

    private Integer publicarDe(Integer ofertadorId, String titulo) {
        Integer tutorias = catalogo.categorias().stream().filter(c -> c.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
        return catalogo.publicar(ofertadorId, new DatosServicio(tutorias, titulo,
                "Tutorías de cálculo diferencial.", 25000, 4, null, null, List.of())).getId();
    }

    private EstadoSolicitud estado(Integer solicitudId) {
        return solicitudRepository.findById(solicitudId).orElseThrow().getEstado();
    }
}
