package com.atenea.unimarket.presentacion;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.atenea.unimarket.datos.repositorio.DenunciaRepository;
import com.atenea.unimarket.datos.repositorio.NotificacionRepository;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.PropuestaRepository;
import com.atenea.unimarket.datos.repositorio.ResenaRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;
import com.atenea.unimarket.negocio.DatosServicio;
import com.atenea.unimarket.negocio.DenunciaService;
import com.atenea.unimarket.negocio.PerfilService;
import com.atenea.unimarket.negocio.ResenaService;
import com.atenea.unimarket.negocio.ServicioService;
import com.atenea.unimarket.negocio.SolicitudCompraService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** INICIO-USR-H01: solicitudes en curso, servicios vigentes y reseñas nuevas en la pestaña de inicio. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/inicio-controller-test.db")
@AutoConfigureMockMvc
class InicioControllerTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    SolicitudCompraService solicitudes;

    @Autowired
    ResenaService resenas;

    @Autowired
    PerfilService perfiles;

    @Autowired
    ServicioService catalogo;

    @Autowired
    DenunciaService denuncias;

    @Autowired
    DenunciaRepository denunciaRepository;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ResenaRepository resenaRepository;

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
        denunciaRepository.deleteAll();
        resenaRepository.deleteAll();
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

    @Test
    void sinProcesosMuestraLosMensajesVacios() throws Exception {
        mvc.perform(get("/").with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No tienes solicitudes en curso.")))
                .andExpect(content().string(containsString("No tienes servicios disponibles ni activos.")))
                .andExpect(content().string(containsString("No tienes reseñas nuevas.")));
    }

    @Test
    void muestraLasSolicitudesEnCursoAAmbasPartesConElTurno() throws Exception {
        Integer negociando = solicitudes.crear(betoId, publicar("Cálculo I"), null).getId();
        Integer activa = solicitudes.crear(betoId, publicar("Álgebra lineal"), null).getId();
        solicitudes.aceptar(activa, anaId, vigente(activa));
        Integer cerrada = solicitudes.crear(betoId, publicar("Física I"), null).getId();
        solicitudes.aceptar(cerrada, anaId, vigente(cerrada));
        solicitudes.confirmarFinalizacion(cerrada, betoId);

        // Beto envió la última propuesta de "Cálculo I": le toca a Ana
        mvc.perform(get("/").with(ana()))
                .andExpect(content().string(containsString("/solicitudes/" + negociando)))
                .andExpect(content().string(containsString("/solicitudes/" + activa)))
                .andExpect(content().string(not(containsString("/solicitudes/" + cerrada + "\""))))
                .andExpect(content().string(containsString("Cliente: Beto")))
                .andExpect(content().string(containsString("Te toca responder.")));

        mvc.perform(get("/").with(beto()))
                .andExpect(content().string(containsString("/solicitudes/" + negociando)))
                .andExpect(content().string(containsString("/solicitudes/" + activa)))
                .andExpect(content().string(containsString("Ofertador: Ana")))
                .andExpect(content().string(containsString("Esperando respuesta de la contraparte.")))
                .andExpect(content().string(not(containsString("Te toca responder."))));
    }

    @Test
    void muestraLosServiciosPropiosDisponiblesOActivos() throws Exception {
        Integer disponible = publicar("Cálculo I");
        Integer activo = publicar("Álgebra lineal");
        Integer solicitudActiva = solicitudes.crear(betoId, activo, null).getId();
        solicitudes.aceptar(solicitudActiva, anaId, vigente(solicitudActiva));
        Integer cerrado = publicar("Física I");
        Integer solicitudCerrada = solicitudes.crear(betoId, cerrado, null).getId();
        solicitudes.aceptar(solicitudCerrada, anaId, vigente(solicitudCerrada));
        solicitudes.confirmarFinalizacion(solicitudCerrada, betoId);

        mvc.perform(get("/").with(ana()))
                .andExpect(content().string(containsString("/servicios/" + disponible)))
                .andExpect(content().string(containsString("/servicios/" + activo)))
                .andExpect(content().string(not(containsString("/servicios/" + cerrado + "\""))))
                .andExpect(content().string(containsString("Con acuerdo activo")));

        mvc.perform(get("/").with(beto()))
                .andExpect(content().string(containsString("No tienes servicios disponibles ni activos.")));
    }

    @Test
    void lasResenasNuevasAparecenUnaVezYQuedanMarcadasComoVistas() throws Exception {
        Integer solicitudId = solicitudes.crear(betoId, publicar("Cálculo I"), null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        resenas.publicar(solicitudId, betoId, 5, "Explica muy bien.");

        mvc.perform(get("/").with(ana()))
                .andExpect(content().string(containsString("Explica muy bien.")))
                .andExpect(content().string(not(containsString("No tienes reseñas nuevas."))));

        assertThat(resenaRepository.findAll()).allSatisfy(r -> assertThat(r.getFechaVista()).isNotNull());

        mvc.perform(get("/").with(ana()))
                .andExpect(content().string(not(containsString("Explica muy bien."))))
                .andExpect(content().string(containsString("No tienes reseñas nuevas.")));

        // Siguen disponibles en el perfil
        mvc.perform(get("/perfiles/" + anaId).with(ana()))
                .andExpect(content().string(containsString("Explica muy bien.")));
    }

    @Test
    void unHeadNoMarcaLasResenasComoVistas() throws Exception {
        Integer solicitudId = solicitudes.crear(betoId, publicar("Cálculo I"), null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        resenas.publicar(solicitudId, betoId, 5, "Explica muy bien.");

        mvc.perform(head("/").with(ana())).andExpect(status().isOk());
        assertThat(resenaRepository.findAll()).allSatisfy(r -> assertThat(r.getFechaVista()).isNull());

        mvc.perform(get("/").with(ana()))
                .andExpect(content().string(containsString("Explica muy bien.")));
    }

    @Test
    void lasResenasNuevasSoloLasVeElResenado() throws Exception {
        Integer solicitudId = solicitudes.crear(betoId, publicar("Cálculo I"), null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        resenas.publicar(solicitudId, betoId, 5, "Explica muy bien.");

        // Beto es el autor: su inicio no la muestra ni la marca como vista
        mvc.perform(get("/").with(beto()))
                .andExpect(content().string(not(containsString("Explica muy bien."))));
        assertThat(resenaRepository.findAll()).allSatisfy(r -> assertThat(r.getFechaVista()).isNull());
    }

    @Test
    void sinDenunciasActivasMuestraLosMensajesVacios() throws Exception {
        mvc.perform(get("/").with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Denuncias activas")))
                .andExpect(content().string(containsString("No tienes denuncias activas presentadas.")))
                .andExpect(content().string(containsString("No tienes denuncias activas en tu contra.")));
    }

    @Test
    void muestraLasDenunciasActivasPresentadasYRecibidas() throws Exception {
        Integer solicitudId = cerrada("Cálculo I");
        Integer denunciaId = denuncias.registrar(solicitudId, betoId, "No se presentó a la tutoría",
                "Evidencia privada de Beto", null, null).getId();

        // Beto la presentó: aparece en sus presentadas con servicio, motivo, estado y acceso al detalle
        mvc.perform(get("/").with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/denuncias/" + denunciaId + "\"")))
                .andExpect(content().string(containsString("Cálculo I")))
                .andExpect(content().string(containsString("No se presentó a la tutoría")))
                .andExpect(content().string(containsString("Activa")))
                .andExpect(content().string(not(containsString("No tienes denuncias activas presentadas."))))
                .andExpect(content().string(containsString("No tienes denuncias activas en tu contra.")))
                .andExpect(content().string(not(containsString("Evidencia privada de Beto"))));

        // Ana la recibió: aparece en las que están en su contra, sin la evidencia
        mvc.perform(get("/").with(ana()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/denuncias/" + denunciaId + "\"")))
                .andExpect(content().string(containsString("No se presentó a la tutoría")))
                .andExpect(content().string(containsString("No tienes denuncias activas presentadas.")))
                .andExpect(content().string(not(containsString("No tienes denuncias activas en tu contra."))))
                .andExpect(content().string(not(containsString("Evidencia privada de Beto"))))
                .andExpect(content().string(not(containsString("/denuncias/" + denunciaId + "/imagen"))));
    }

    @Test
    void lasDenunciasResueltasNoAparecenEnElInicio() throws Exception {
        Integer solicitudId = cerrada("Cálculo I");
        Integer denunciaId = denuncias.registrar(solicitudId, betoId, "No se presentó a la tutoría",
                "Capturas del chat", null, null).getId();
        jdbc.update("UPDATE denuncia SET estado = 'RESUELTA' WHERE id = ?", denunciaId);

        mvc.perform(get("/").with(beto()))
                .andExpect(content().string(not(containsString("href=\"/denuncias/" + denunciaId + "\""))))
                .andExpect(content().string(containsString("No tienes denuncias activas presentadas.")));
        mvc.perform(get("/").with(ana()))
                .andExpect(content().string(not(containsString("href=\"/denuncias/" + denunciaId + "\""))))
                .andExpect(content().string(containsString("No tienes denuncias activas en tu contra.")));
    }

    @Test
    void lasDenunciasNoAlteranSolicitudesTurnoNiNotificaciones() throws Exception {
        Integer negociando = solicitudes.crear(betoId, publicar("Álgebra lineal"), null).getId();
        Integer cerrada = cerrada("Cálculo I");
        denuncias.registrar(cerrada, betoId, "No se presentó a la tutoría", "Capturas del chat", null, null);
        long notificacionesDeAna = notificacionRepository.findByUsuarioIdOrderByFechaCreacionDescIdDesc(anaId).size();
        assertThat(notificacionesDeAna).isPositive();

        mvc.perform(get("/").with(ana()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/solicitudes/" + negociando)))
                .andExpect(content().string(containsString("Te toca responder.")))
                .andExpect(content().string(containsString("id=\"notificaciones-desktop\"")))
                .andExpect(content().string(containsString("data-api=\"/api/notificaciones\"")));

        // Abrir el inicio no lee, descarta ni crea notificaciones
        assertThat(notificacionRepository.findByUsuarioIdOrderByFechaCreacionDescIdDesc(anaId))
                .hasSize((int) notificacionesDeAna)
                .allSatisfy(n -> {
                    assertThat(n.isLeida()).isFalse();
                    assertThat(n.isDescartada()).isFalse();
                });
        mvc.perform(get("/api/notificaciones").with(ana()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinLeer").value((int) notificacionesDeAna));
    }

    /** Beto contrata un servicio de Ana, Ana acepta y Beto confirma la finalización. */
    private Integer cerrada(String titulo) {
        Integer solicitudId = solicitudes.crear(betoId, publicar(titulo), null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        return solicitudId;
    }

    private Integer publicar(String titulo) {
        return catalogo.publicar(anaId, new DatosServicio(tutorias, titulo,
                "Tutorías de " + titulo + ".", 25000, 4, null, null, List.of())).getId();
    }

    private Integer vigente(Integer solicitudId) {
        return propuestaRepository.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitudId).orElseThrow().getId();
    }

    private RequestPostProcessor ana() {
        return como("sub-ana");
    }

    private RequestPostProcessor beto() {
        return como("sub-beto");
    }

    private RequestPostProcessor como(String sub) {
        return oidcLogin().idToken(token -> token.subject(sub).claim("email", sub + "@unal.edu.co"));
    }
}
