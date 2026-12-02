package com.atenea.unimarket.negocio;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.atenea.unimarket.datos.modelo.EstadoSolicitud;
import com.atenea.unimarket.datos.modelo.TipoNotificacion;
import com.atenea.unimarket.datos.repositorio.ConversacionRepository;
import com.atenea.unimarket.datos.repositorio.MensajeRepository;
import com.atenea.unimarket.datos.repositorio.NotificacionRepository;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.PropuestaRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Escrituras que llegan a la vez, como dos pestañas que envían al mismo tiempo. Cada llamada
 * corre en su propio hilo y su propia transacción contra SQLite real; ninguna debe fallar por
 * la base bloqueada (SQLITE_BUSY). Las independientes se guardan todas y las duplicadas siguen
 * las reglas del dominio.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/escrituras-concurrentes-test.db")
class EscriturasConcurrentesTests {

    private static final int HILOS = 6;

    @Autowired
    ServicioService catalogo;
    @Autowired
    ChatService chat;
    @Autowired
    SolicitudCompraService compras;
    @Autowired
    PerfilService perfiles;
    @Autowired
    MensajeRepository mensajes;
    @Autowired
    ConversacionRepository conversaciones;
    @Autowired
    NotificacionRepository notificaciones;
    @Autowired
    PropuestaRepository propuestas;
    @Autowired
    SolicitudCompraRepository solicitudes;
    @Autowired
    ServicioRepository servicios;
    @Autowired
    PerfilRepository perfilRepository;
    @Autowired
    UsuarioRepository usuarios;

    Integer anaId;
    Integer betoId;
    Integer tutorias;
    Integer servicioId;

    @BeforeEach
    void preparar() {
        mensajes.deleteAll();
        conversaciones.deleteAll();
        notificaciones.deleteAll();
        propuestas.deleteAll();
        solicitudes.deleteAll();
        servicios.deleteAll();
        perfilRepository.deleteAll();
        usuarios.deleteAll();
        anaId = perfiles.registrar("sub-ana", "ana@unal.edu.co", "Ana", "3001234567", List.of()).getUsuario().getId();
        betoId = perfiles.registrar("sub-beto", "beto@unal.edu.co", "Beto", "3109876543", List.of()).getUsuario().getId();
        tutorias = catalogo.categorias().stream().filter(c -> c.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
        servicioId = publicar("Cálculo I");
    }

    @RepeatedTest(3)
    void publicacionesSimultaneasDelMismoOfertadorSeGuardanTodas() throws Exception {
        List<Resultado> resultados = enParalelo(i -> () -> publicar("Servicio " + i));

        assertThat(resultados).allSatisfy(r -> assertThat(r.error()).isNull());
        assertThat(servicios.count()).isEqualTo(1 + HILOS);
    }

    @RepeatedTest(3)
    void primerosMensajesSimultaneosCompartenUnaConversacion() throws Exception {
        List<Resultado> resultados = enParalelo(i -> () -> chat.enviarAlOfertador(betoId, servicioId, "Hola " + i));

        assertThat(resultados).allSatisfy(r -> assertThat(r.error()).isNull());
        assertThat(conversaciones.count()).isEqualTo(1);
        assertThat(mensajes.count()).isEqualTo(HILOS);
    }

    @RepeatedTest(3)
    void mensajesSimultaneosEnUnChatExistenteSeGuardanTodos() throws Exception {
        Integer conversacionId = chat.enviarAlOfertador(betoId, servicioId, "Hola").getId();

        List<Resultado> resultados = enParalelo(i ->
                () -> chat.enviar(conversacionId, i % 2 == 0 ? anaId : betoId, "Mensaje " + i));

        assertThat(resultados).allSatisfy(r -> assertThat(r.error()).isNull());
        assertThat(mensajes.count()).isEqualTo(1 + HILOS);
    }

    @RepeatedTest(3)
    void solicitudesDuplicadasSimultaneasCreanSoloUna() throws Exception {
        List<Resultado> resultados = enParalelo(i -> () -> compras.crear(betoId, servicioId, null));

        assertThat(resultados).filteredOn(r -> r.error() == null).hasSize(1);
        assertThat(resultados).filteredOn(r -> r.error() != null)
                .allSatisfy(r -> assertThat(r.error()).isInstanceOf(SolicitudNoPermitidaException.class));
        assertThat(solicitudes.count()).isEqualTo(1);
        assertThat(propuestas.count()).isEqualTo(1);
    }

    @RepeatedTest(3)
    void aceptacionesRepetidasSimultaneasConfirmanUnSoloAcuerdo() throws Exception {
        Integer solicitudId = compras.crear(betoId, servicioId, null).getId();
        Integer propuestaId = compras.propuestasDe(solicitudId).getFirst().getId();

        List<Resultado> resultados = enParalelo(i -> () -> compras.aceptar(solicitudId, anaId, propuestaId));

        assertThat(resultados).filteredOn(r -> r.error() == null).hasSize(1);
        assertThat(resultados).filteredOn(r -> r.error() != null)
                .allSatisfy(r -> assertThat(r.error()).isInstanceOf(SolicitudNoPermitidaException.class));
        assertThat(solicitudes.findById(solicitudId).orElseThrow().getEstado()).isEqualTo(EstadoSolicitud.ACTIVA);
        assertThat(notificaciones.findAll()).filteredOn(n -> n.getTipo() == TipoNotificacion.ACUERDO_CONFIRMADO)
                .hasSize(2);
    }

    private Integer publicar(String titulo) {
        return catalogo.publicar(anaId, new DatosServicio(tutorias, titulo,
                "Tutorías de cálculo diferencial.", 25000, 4, null, null, List.of())).getId();
    }

    private record Resultado(Object valor, Throwable error) {
    }

    /** Lanza HILOS llamadas que arrancan juntas y espera el resultado o el error de cada una. */
    private static List<Resultado> enParalelo(IntFunction<Callable<?>> llamada) throws Exception {
        CyclicBarrier salida = new CyclicBarrier(HILOS);
        ExecutorService hilos = Executors.newFixedThreadPool(HILOS);
        try {
            List<Future<Resultado>> pendientes = new ArrayList<>();
            for (int i = 0; i < HILOS; i++) {
                Callable<?> tarea = llamada.apply(i);
                pendientes.add(hilos.submit(() -> {
                    salida.await();
                    try {
                        return new Resultado(tarea.call(), null);
                    } catch (Exception e) {
                        return new Resultado(null, e);
                    }
                }));
            }
            List<Resultado> resultados = new ArrayList<>();
            for (Future<Resultado> pendiente : pendientes) {
                resultados.add(pendiente.get(30, TimeUnit.SECONDS));
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
        }
    }
}
