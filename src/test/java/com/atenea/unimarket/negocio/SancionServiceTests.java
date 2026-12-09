package com.atenea.unimarket.negocio;

import java.util.List;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.atenea.unimarket.datos.modelo.Notificacion;
import com.atenea.unimarket.datos.modelo.Sancion;
import com.atenea.unimarket.datos.modelo.TipoNotificacion;
import com.atenea.unimarket.datos.modelo.TipoSancion;
import com.atenea.unimarket.datos.repositorio.DenunciaRepository;
import com.atenea.unimarket.datos.repositorio.NotificacionRepository;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.PropuestaRepository;
import com.atenea.unimarket.datos.repositorio.SancionRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;
import com.atenea.unimarket.datos.modelo.Denuncia;
import com.atenea.unimarket.datos.modelo.Servicio;
import com.atenea.unimarket.datos.modelo.SolicitudCompra;
import com.atenea.unimarket.datos.modelo.Usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** DENUNCIA-USR-H03: una prueba por criterio de aceptación. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/sancion-service-test.db",
        "unimarket.sanciones.umbral-denuncias=3",
        "unimarket.sanciones.dias-suspension=30" })
class SancionServiceTests {

    @Autowired
    DenunciaService denuncias;

    @Autowired
    SancionService sanciones;

    @Autowired
    SolicitudCompraService solicitudes;

    @Autowired
    PerfilService perfiles;

    @Autowired
    ServicioService catalogo;

    @Autowired
    SancionRepository sancionRepository;

    @Autowired
    DenunciaRepository denunciaRepository;

    @Autowired
    NotificacionRepository notificacionRepository;

    @Autowired
    PropuestaRepository propuestaRepository;

    @Autowired
    SolicitudCompraRepository solicitudRepository;

    @Autowired
    ServicioRepository servicios;

    @Autowired
    PerfilRepository perfilRepository;

    @Autowired
    UsuarioRepository usuarios;

    Integer anaId;
    Integer betoId;
    Integer tutorias;

    @BeforeEach
    void preparar() {
        // El orden importa: primero lo que apunta a otras tablas, al final los usuarios.
        sancionRepository.deleteAll();
        denunciaRepository.deleteAll();
        notificacionRepository.deleteAll();
        propuestaRepository.deleteAll();
        solicitudRepository.deleteAll();
        servicios.deleteAll();
        perfilRepository.deleteAll();
        usuarios.deleteAll();
        anaId = perfiles.registrar("sub-ana", "ana@unal.edu.co", "Ana", "3001234567", List.of()).getUsuario().getId();
        betoId = perfiles.registrar("sub-beto", "beto@unal.edu.co", "Beto", "3109876543", List.of()).getUsuario().getId();
        tutorias = catalogo.categorias().stream().filter(c -> c.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
    }

    // Criterio 2: por debajo del umbral la denuncia queda en el historial, sin sanción inmediata
    @Test
    void porDebajoDelUmbralNoSeSancionaYLaDenunciaQuedaRegistrada() {
        denunciarServicioDeAna("Cálculo I");
        denunciarServicioDeAna("Física");

        assertThat(denunciaRepository.count()).isEqualTo(2);
        assertThat(sancionRepository.count()).isZero();
        assertThat(sanciones.suspensionVigente(anaId)).isEmpty();
        assertThat(sancionesNotificadasA(anaId)).isEmpty();
        // Sigue pudiendo publicar
        assertThat(publicar("Álgebra")).isNotNull();
    }

    // Criterio 1 y 3: al llegar al umbral con servicios distintos se aplica la sanción y se notifica
    @Test
    void alLlegarAlUmbralSeAplicaLaSancionYSeNotificaAlDenunciado() {
        denunciarServicioDeAna("Cálculo I");
        denunciarServicioDeAna("Física");
        denunciarServicioDeAna("Álgebra");

        Sancion sancion = sancionRepository.findTopByUsuarioIdOrderByFechaAplicacionDesc(anaId).orElseThrow();
        assertThat(sancion.getTipo()).isEqualTo(TipoSancion.SUSPENSION_PUBLICACIONES);
        assertThat(sancion.getDenunciasContadas()).isEqualTo(3);
        assertThat(sancion.getFechaFin()).isAfter(sancion.getFechaAplicacion());
        assertThat(sanciones.suspensionVigente(anaId)).isPresent();

        List<Notificacion> avisos = sancionesNotificadasA(anaId);
        assertThat(avisos).hasSize(1);
        assertThat(avisos.get(0).getMensaje()).contains("suspendidas");
    }

    // Criterio 1: solo cuentan las denuncias contra el perfil denunciado
    @Test
    void lasDenunciasContraOtroPerfilNoSumanAlConteo() {
        denunciarServicioDeAna("Cálculo I");
        denunciarServicioDeAna("Física");
        // Ana denuncia a Beto en una tercera solicitud: eso cuenta para Beto, no para Ana
        Integer tercera = cerrada(publicar("Álgebra"));
        denuncias.registrar(tercera, anaId, "No pagó", "Mensajes", null, null);

        assertThat(sanciones.suspensionVigente(anaId)).isEmpty();
        assertThat(sanciones.suspensionVigente(betoId)).isEmpty();
        assertThat(sancionRepository.count()).isZero();
    }

    // Después de sancionar, el conteo arranca de nuevo: una denuncia más no repite la sanción
    // Después de sancionar, el conteo arranca de nuevo: una denuncia más no repite la sanción
    @Test
    void unaDenunciaPosteriorNoRepiteLaSancionYaAplicada() throws InterruptedException {
        // Ana publica los 4 servicios ANTES de la sanción (después ya no podría publicar)
        Integer s1 = publicar("Cálculo I");
        Integer s2 = publicar("Física");
        Integer s3 = publicar("Álgebra");
        Integer s4 = publicar("Estadística");

        denunciarServicio(s1);
        denunciarServicio(s2);
        denunciarServicio(s3);
        assertThat(sancionRepository.count()).isEqualTo(1);

        Thread.sleep(20); // para que la nueva denuncia quede claramente después de la sanción
        denunciarServicio(s4);

        assertThat(sancionRepository.count()).isEqualTo(1);
        assertThat(sancionesNotificadasA(anaId)).hasSize(1);
    }

    // Consecuencia: mientras dure la suspensión no se pueden publicar servicios nuevos
    @Test
    void unaPersonaSuspendidaNoPuedePublicarPeroOtraSi() {
        denunciarServicioDeAna("Cálculo I");
        denunciarServicioDeAna("Física");
        denunciarServicioDeAna("Álgebra");
        Sancion sancion = sancionRepository.findTopByUsuarioIdOrderByFechaAplicacionDesc(anaId).orElseThrow();

        assertThatThrownBy(() -> publicar("Química"))
                .isInstanceOf(PublicacionSuspendidaException.class)
                .satisfies(e -> assertThat(((PublicacionSuspendidaException) e).getHasta())
                        .isEqualTo(sancion.getFechaFin()));

        Integer servicioDeBeto = catalogo.publicar(betoId, new DatosServicio(tutorias, "Inglés",
                "Tutorías de Inglés.", 20000, 2, null, null, List.of())).getId();
        assertThat(servicioDeBeto).isNotNull();
    }
    // Varias denuncias sobre el mismo servicio publicado cuentan como una
    @Test
    void variasDenunciasSobreElMismoServicioCuentanComoUna() {
        Servicio servicio = servicios.findById(publicar("Cálculo I")).orElseThrow();
        Usuario ana = usuarios.findById(anaId).orElseThrow();
        Usuario beto = usuarios.findById(betoId).orElseThrow();
        Instant ahora = Instant.now();
        for (int i = 0; i < 3; i++) {
            SolicitudCompra solicitud = solicitudRepository.save(new SolicitudCompra(beto, servicio, ahora));
            denunciaRepository.save(new Denuncia(solicitud, beto, ana, "No se presentó", "Capturas", null, null, ahora));
        }

        assertThat(denunciaRepository.count()).isEqualTo(3);
        assertThat(denunciaRepository.contarServiciosDenunciados(anaId, Instant.EPOCH)).isEqualTo(1);
    }

    // Denuncias de servicios distintos suman una por servicio
    @Test
    void denunciasDeServiciosDistintosSumanUnaPorServicio() {
        denunciarServicioDeAna("Cálculo I");
        denunciarServicioDeAna("Física");

        assertThat(denunciaRepository.contarServiciosDenunciados(anaId, Instant.EPOCH)).isEqualTo(2);
    }
    
    // ---------------------------------------------------------------------------------------------

    /** Ana publica un servicio, Beto lo contrata, se cierra y Beto denuncia a Ana. */
    private void denunciarServicioDeAna(String titulo) {
        Integer solicitudId = cerrada(publicar(titulo));
        denuncias.registrar(solicitudId, betoId, "No se presentó", "Capturas del chat", null, null);
    }
        /** Beto contrata un servicio ya publicado, se cierra y Beto denuncia a Ana. */
    private void denunciarServicio(Integer servicioId) {
        Integer solicitudId = cerrada(servicioId);
        denuncias.registrar(solicitudId, betoId, "No se presentó", "Capturas del chat", null, null);
    }
    private List<Notificacion> sancionesNotificadasA(Integer usuarioId) {
        return notificacionRepository.findByUsuarioIdOrderByFechaCreacionDescIdDesc(usuarioId).stream()
                .filter(n -> n.getTipo() == TipoNotificacion.SANCION_APLICADA)
                .toList();
    }

    private Integer publicar(String titulo) {
        return catalogo.publicar(anaId, new DatosServicio(tutorias, titulo,
                "Tutorías de " + titulo + ".", 25000, 4, null, null, List.of())).getId();
    }

    /** Beto contrata el servicio y Ana acepta: la solicitud queda activa. */
    private Integer activa(Integer servicioId) {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        return solicitudId;
    }

    /** Además, Beto confirma la finalización: la solicitud queda cerrada. */
    private Integer cerrada(Integer servicioId) {
        Integer solicitudId = activa(servicioId);
        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        return solicitudId;
    }

    private Integer vigente(Integer solicitudId) {
        return propuestaRepository.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitudId).orElseThrow().getId();
    }
}