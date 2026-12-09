package com.atenea.unimarket.presentacion;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** RESEÑA-USR-H01 y H03: publicar desde el detalle de la solicitud y ver la reputación en el perfil. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/resena-controller-test.db")
@AutoConfigureMockMvc
class ResenaControllerTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    ResenaService resenas;

    @Autowired
    SolicitudCompraService solicitudes;

    @Autowired
    PerfilService perfiles;

    @Autowired
    ServicioService catalogo;

    @Autowired
    DenunciaService denuncias;

    @Autowired
    ResenaRepository resenaRepository;

    @Autowired
    DenunciaRepository denunciaRepository;

    @Autowired
    JdbcTemplate jdbc;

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
    Integer servicioId;

    @BeforeEach
    void preparar() {
        resenaRepository.deleteAll();
        denunciaRepository.deleteAll();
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
    void elFormularioSoloApareceEnUnaSolicitudCerradaSinResenaPropia() throws Exception {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));

        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Publicar reseña"))));

        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()))
                .andExpect(content().string(containsString("Publicar reseña")));
        mvc.perform(get("/solicitudes/" + solicitudId).with(ana()))
                .andExpect(content().string(containsString("Publicar reseña")));

        resenas.publicar(solicitudId, betoId, 5, null);
        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()))
                .andExpect(content().string(not(containsString("Publicar reseña"))))
                .andExpect(content().string(containsString("Ya calificaste este servicio")))
                .andExpect(content().string(containsString("Editar mi reseña")));
    }

    @Test
    void publicarConCsrfConfirmaYRedirigeALaSolicitud() throws Exception {
        Integer solicitudId = cerrada();

        mvc.perform(post("/solicitudes/" + solicitudId + "/resena").with(beto()).with(csrf())
                        .param("calificacion", "4").param("comentario", "Muy puntual."))
                .andExpect(redirectedUrl("/solicitudes/" + solicitudId))
                .andExpect(flash().attribute("mensaje", "Tu reseña fue publicada en el perfil de tu contraparte."));

        assertThat(resenaRepository.count()).isEqualTo(1);
        assertThat(resenas.promedioDe(anaId)).isEqualTo(4.0);
    }

    @Test
    void sinCalificacionNoSePublicaAunqueHayaComentario() throws Exception {
        Integer solicitudId = cerrada();

        mvc.perform(post("/solicitudes/" + solicitudId + "/resena").with(beto()).with(csrf())
                        .param("comentario", "Solo comentario"))
                .andExpect(redirectedUrl("/solicitudes/" + solicitudId))
                .andExpect(flash().attribute("aviso", "Selecciona una calificación."));

        assertThat(resenaRepository.count()).isZero();
    }

    @Test
    void unaSegundaResenaSeRechazaConAviso() throws Exception {
        Integer solicitudId = cerrada();
        resenas.publicar(solicitudId, betoId, 5, null);

        mvc.perform(post("/solicitudes/" + solicitudId + "/resena").with(beto()).with(csrf())
                        .param("calificacion", "1"))
                .andExpect(redirectedUrl("/solicitudes/" + solicitudId))
                .andExpect(flash().attribute("aviso", "Ya publicaste una reseña para este servicio. Puedes editarla abajo."))
                .andExpect(flash().attribute("editandoResena", true));

        assertThat(resenaRepository.count()).isEqualTo(1);
    }

    @Test
    void publicarSinTokenCsrfSeRechaza() throws Exception {
        Integer solicitudId = cerrada();

        mvc.perform(post("/solicitudes/" + solicitudId + "/resena").with(beto()).param("calificacion", "5"))
                .andExpect(status().isForbidden());

        assertThat(resenaRepository.count()).isZero();
    }

    @Test
    void elPerfilMuestraElPromedioYLasResenasRecibidas() throws Exception {
        mvc.perform(get("/perfiles/" + anaId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sin reseñas.")));

        Integer solicitudId = cerrada();
        resenas.publicar(solicitudId, betoId, 5, "Explica muy bien.");

        mvc.perform(get("/perfiles/" + anaId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("de 5 · 1 reseña<")))
                .andExpect(content().string(containsString("Explica muy bien.")))
                .andExpect(content().string(containsString("Beto")))
                .andExpect(content().string(not(containsString("Sin reseñas."))));
    }

    @Test
    void editarConCsrfActualizaLaResenaSinDuplicarYRecalculaPromedio() throws Exception {
        Integer solicitudId = cerrada();
        resenas.publicar(solicitudId, betoId, 3, "Regular.");

        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Última edición:"))));

        Thread.sleep(5); // la edición debe quedar en un instante posterior a la publicación

        mvc.perform(post("/solicitudes/" + solicitudId + "/resena/editar").with(beto()).with(csrf())
                        .param("calificacion", "5").param("comentario", "Excelente servicio."))
                .andExpect(redirectedUrl("/solicitudes/" + solicitudId))
                .andExpect(flash().attribute("mensaje", "Tu reseña fue actualizada."));

        assertThat(resenaRepository.count()).isEqualTo(1);
        assertThat(resenas.promedioDe(anaId)).isEqualTo(5.0);

        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Excelente servicio.")))
                .andExpect(content().string(containsString("Última edición:")));
    }

    @Test
    void editarSinCalificacionMantieneFormularioAbiertoConAviso() throws Exception {
        Integer solicitudId = cerrada();
        resenas.publicar(solicitudId, betoId, 4, "Buena.");

        MvcResult rechazada = mvc.perform(post("/solicitudes/" + solicitudId + "/resena/editar").with(beto()).with(csrf())
                        .param("comentario", "Sin estrellas"))
                .andExpect(redirectedUrl("/solicitudes/" + solicitudId))
                .andExpect(flash().attribute("aviso", "Selecciona una calificación."))
                .andExpect(flash().attribute("editandoResena", true))
                .andReturn();

        assertThat(resenas.promedioDe(anaId)).isEqualTo(4.0);

        // Al volver al detalle, el formulario conserva lo que se escribió en lugar de la reseña guardada.
        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()).flashAttrs(rechazada.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">Sin estrellas</textarea>")))
                .andExpect(content().string(not(containsString(">Buena.</textarea>"))));
    }

    @Test
    void conDenunciaActivaSePublicaYElPerfilLaMuestraEnRevisionHastaResolverse() throws Exception {
        Integer solicitudId = cerrada();
        Integer denunciaId = denuncias.registrar(solicitudId, betoId, "Incumplió lo acordado.",
                "No se presentó a las sesiones.", null, null).getId();

        mvc.perform(post("/solicitudes/" + solicitudId + "/resena").with(beto()).with(csrf())
                        .param("calificacion", "2").param("comentario", "Faltó a dos sesiones."))
                .andExpect(redirectedUrl("/solicitudes/" + solicitudId))
                .andExpect(flash().attribute("mensaje", "Tu reseña fue publicada en el perfil de tu contraparte."));

        mvc.perform(get("/perfiles/" + anaId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Faltó a dos sesiones.")))
                .andExpect(content().string(containsString("Cálculo I")))
                .andExpect(content().string(containsString("aria-label=\"2 de 5\"")))
                .andExpect(content().string(containsString("En revisión")));
        assertThat(resenas.promedioDe(anaId)).isEqualTo(2.0);
        // La denuncia es contra Ana: el perfil de quien reseña no muestra la marca.
        resenas.publicar(solicitudId, anaId, 5, "Buen estudiante.");
        mvc.perform(get("/perfiles/" + betoId).with(ana()))
                .andExpect(content().string(containsString("Buen estudiante.")))
                .andExpect(content().string(not(containsString("En revisión"))));

        jdbc.update("UPDATE denuncia SET estado = 'RESUELTA' WHERE id = ?", denunciaId);

        mvc.perform(get("/perfiles/" + anaId).with(beto()))
                .andExpect(content().string(containsString("Faltó a dos sesiones.")))
                .andExpect(content().string(containsString("aria-label=\"2 de 5\"")))
                .andExpect(content().string(not(containsString("En revisión"))));
        assertThat(resenas.promedioDe(anaId)).isEqualTo(2.0);
    }

    private Integer cerrada() {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        return solicitudId;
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
