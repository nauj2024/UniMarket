package com.atenea.unimarket.presentacion;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.atenea.unimarket.datos.modelo.Denuncia;
import com.atenea.unimarket.datos.repositorio.DenunciaRepository;
import com.atenea.unimarket.datos.repositorio.NotificacionRepository;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.PropuestaRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;
import com.atenea.unimarket.negocio.DatosServicio;
import com.atenea.unimarket.negocio.DenunciaService;
import com.atenea.unimarket.negocio.PerfilService;
import com.atenea.unimarket.negocio.ServicioService;
import com.atenea.unimarket.negocio.SolicitudCompraService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** DENUNCIA-USR-H01: elegir el servicio, adjuntar evidencia y recibir la confirmación. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/denuncia-controller-test.db")
@AutoConfigureMockMvc
class DenunciaControllerTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    SolicitudCompraService solicitudes;

    @Autowired
    PerfilService perfiles;

    @Autowired
    ServicioService catalogo;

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

    /** El menú marca "Mis denuncias" como la página actual. */
    static final String MIS_DENUNCIAS_ACTUAL = "href=\"/denuncias\" aria-current=\"page\"";

    Integer anaId;
    Integer betoId;
    Integer servicioId;

    @BeforeEach
    void preparar() {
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
    void elFormularioOfreceLosServiciosActivosOCerradosDelHistorial() throws Exception {
        cerrada();

        mvc.perform(get("/denuncias/nueva").with(beto()))
                .andExpect(status().isOk())
                .andExpect(view().name("denuncia/nueva"))
                .andExpect(content().string(containsString("Cálculo I · con Ana · cerrado")))
                .andExpect(content().string(containsString("Enviar denuncia")));
        mvc.perform(get("/denuncias/nueva").with(ana()))
                .andExpect(content().string(containsString("Cálculo I · con Beto · cerrado")));
    }

    @Test
    void sinServiciosEnElHistorialNoHayFormulario() throws Exception {
        perfiles.registrar("sub-carla", "carla@unal.edu.co", "Carla", "3201112233", List.of());

        mvc.perform(get("/denuncias/nueva").with(como("sub-carla")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No tienes servicios activos o cerrados")))
                .andExpect(content().string(not(containsString("Enviar denuncia"))));
    }

    @Test
    void registraUnaDenunciaConTextoYLaConfirma() throws Exception {
        Integer solicitudId = cerrada();

        mvc.perform(multipart("/denuncias")
                .param("solicitudId", solicitudId.toString())
                .param("motivo", "No se presentó")
                .param("evidenciaTexto", "Capturas del chat")
                .with(beto()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/denuncias"))
                .andExpect(flash().attributeExists("mensaje"));

        assertThat(denunciaRepository.count()).isEqualTo(1);
        mvc.perform(get("/denuncias").with(beto()))
                .andExpect(content().string(containsString("No se presentó")))
                .andExpect(content().string(containsString("Capturas del chat")));
    }

    @Test
    void guardaLaImagenComoEvidencia() throws Exception {
        Integer solicitudId = cerrada();
        MockMultipartFile imagen = new MockMultipartFile("imagen", "evidencia.png", "image/png",
                new byte[] { 1, 2, 3 });

        mvc.perform(multipart("/denuncias").file(imagen)
                .param("solicitudId", solicitudId.toString())
                .param("motivo", "No se presentó")
                .with(beto()).with(csrf()))
                .andExpect(redirectedUrl("/denuncias"));

        Denuncia guardada = denunciaRepository.findAll().getFirst();
        assertThat(guardada.getEvidenciaImagen()).containsExactly(1, 2, 3);
        assertThat(guardada.getEvidenciaImagenTipo()).isEqualTo("image/png");
    }

    @Test
    void sinEvidenciaMuestraElAvisoYNoRegistra() throws Exception {
        Integer solicitudId = cerrada();

        mvc.perform(multipart("/denuncias")
                .param("solicitudId", solicitudId.toString())
                .param("motivo", "No se presentó")
                .with(beto()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("denuncia/nueva"))
                .andExpect(content().string(containsString("Adjunta al menos una evidencia")));

        assertThat(denunciaRepository.count()).isZero();
    }

    @Test
    void unTerceroNoPuedeDenunciar() throws Exception {
        Integer solicitudId = cerrada();
        perfiles.registrar("sub-carla", "carla@unal.edu.co", "Carla", "3201112233", List.of());

        mvc.perform(multipart("/denuncias")
                .param("solicitudId", solicitudId.toString())
                .param("motivo", "Incumplió")
                .param("evidenciaTexto", "Texto")
                .with(como("sub-carla")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("participantes")));

        assertThat(denunciaRepository.count()).isZero();
    }

    @Test
    void laSolicitudOfreceDenunciarSoloCuandoEstaActivaOCerrada() throws Exception {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Denunciar un incumplimiento"))));

        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()))
                .andExpect(content().string(containsString(
                        "href=\"/denuncias/nueva?solicitud=" + solicitudId + "\"")));
        mvc.perform(get("/solicitudes/" + solicitudId).with(ana()))
                .andExpect(content().string(containsString("Denunciar un incumplimiento")));

        enviar(solicitudId).andExpect(redirectedUrl("/denuncias"));
        mvc.perform(get("/solicitudes/" + solicitudId).with(beto()))
                .andExpect(content().string(containsString("Ya denunciaste este servicio")))
                .andExpect(content().string(not(containsString("Denunciar un incumplimiento"))));
        mvc.perform(get("/solicitudes/" + solicitudId).with(ana()))
                .andExpect(content().string(containsString("Denunciar un incumplimiento")));
    }

    @Test
    void soloElDenuncianteVeLaImagenDeSuEvidencia() throws Exception {
        Integer solicitudId = cerrada();
        MockMultipartFile imagen = new MockMultipartFile("imagen", "evidencia.png", "image/png",
                new byte[] { 1, 2, 3 });
        mvc.perform(multipart("/denuncias").file(imagen)
                .param("solicitudId", solicitudId.toString())
                .param("motivo", "No se presentó")
                .with(beto()).with(csrf()))
                .andExpect(redirectedUrl("/denuncias"));
        Integer denunciaId = denunciaRepository.findAll().getFirst().getId();

        mvc.perform(get("/denuncias/" + denunciaId + "/imagen").with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(new byte[] { 1, 2, 3 }));
        mvc.perform(get("/denuncias/" + denunciaId + "/imagen").with(ana()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/denuncias").with(beto()))
                .andExpect(content().string(containsString("/denuncias/" + denunciaId + "/imagen")));
    }

    @Test
    void unaDenunciaSinImagenNoTieneImagenQueMostrar() throws Exception {
        Integer solicitudId = cerrada();
        enviar(solicitudId).andExpect(redirectedUrl("/denuncias"));
        Integer denunciaId = denunciaRepository.findAll().getFirst().getId();

        mvc.perform(get("/denuncias/" + denunciaId + "/imagen").with(beto()))
                .andExpect(status().isNotFound());
    }

    @Test
    void noSePuedeDenunciarDosVecesElMismoServicio() throws Exception {
        Integer solicitudId = cerrada();
        enviar(solicitudId).andExpect(redirectedUrl("/denuncias"));

        enviar(solicitudId)
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ya denunciaste")));

        assertThat(denunciaRepository.count()).isEqualTo(1);
    }

    // DENUNCIA-USR-H02 criterio 1: un servicio inexistente se rechaza con aviso en el formulario, no con error
    @Test
    void h02UnServicioInexistenteMuestraElAvisoYNoRegistra() throws Exception {
        cerrada();

        enviar(999_999)
                .andExpect(status().isOk())
                .andExpect(view().name("denuncia/nueva"))
                .andExpect(content().string(containsString(DenunciaService.SERVICIO_INEXISTENTE)));

        assertThat(denunciaRepository.count()).isZero();
    }

    // DENUNCIA-USR-H02 criterio 1: el enlace a un servicio ajeno avisa de una vez y no lo preselecciona
    @Test
    void h02ElEnlaceAUnServicioAjenoAvisaAlAbrirElFormulario() throws Exception {
        Integer solicitudId = cerrada();
        perfiles.registrar("sub-carla", "carla@unal.edu.co", "Carla", "3201112233", List.of());

        mvc.perform(get("/denuncias/nueva").param("solicitud", solicitudId.toString()).with(como("sub-carla")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("participantes")))
                .andExpect(content().string(not(containsString("Enviar denuncia"))));
    }

    // DENUNCIA-USR-H02 criterio 2: el enlace a un servicio ya denunciado avisa y ya no lo ofrece
    @Test
    void h02ElEnlaceAUnServicioYaDenunciadoAvisaAlAbrirElFormulario() throws Exception {
        Integer solicitudId = cerrada();
        enviar(solicitudId).andExpect(redirectedUrl("/denuncias"));

        mvc.perform(get("/denuncias/nueva").param("solicitud", solicitudId.toString()).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ya denunciaste este servicio")))
                .andExpect(content().string(not(containsString("value=\"" + solicitudId + "\""))));
    }

    @Test
    void h02ElEnlaceAUnServicioDenunciablePreseleccionaElServicio() throws Exception {
        Integer solicitudId = cerrada();

        mvc.perform(get("/denuncias/nueva").param("solicitud", solicitudId.toString()).with(beto()))
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("aviso"))
                .andExpect(model().attribute("denuncia", hasProperty("solicitudId", is(solicitudId))));
    }

    @Test
    void elDenuncianteYElDenunciadoVenElDetalleSinLaEvidencia() throws Exception {
        Integer solicitudId = cerrada();
        MockMultipartFile imagen = new MockMultipartFile("imagen", "evidencia.png", "image/png",
                new byte[] { 1, 2, 3 });
        mvc.perform(multipart("/denuncias").file(imagen)
                .param("solicitudId", solicitudId.toString())
                .param("motivo", "No se presentó")
                .param("evidenciaTexto", "Capturas del chat")
                .with(beto()).with(csrf()))
                .andExpect(redirectedUrl("/denuncias"));
        Integer denunciaId = denunciaRepository.findAll().getFirst().getId();

        mvc.perform(get("/denuncias/" + denunciaId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(view().name("denuncia/detalle"))
                .andExpect(content().string(containsString("Cálculo I")))
                .andExpect(content().string(containsString("No se presentó")))
                .andExpect(content().string(containsString("Activa")))
                .andExpect(content().string(containsString("Presentada por ti sobre")))
                .andExpect(content().string(containsString("Ver mi evidencia")))
                .andExpect(content().string(containsString(MIS_DENUNCIAS_ACTUAL)))
                .andExpect(content().string(containsString("href=\"/solicitudes/" + solicitudId + "\"")))
                .andExpect(content().string(not(containsString("Capturas del chat"))))
                .andExpect(content().string(not(containsString("/imagen"))));

        mvc.perform(get("/denuncias/" + denunciaId).with(ana()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cálculo I")))
                .andExpect(content().string(containsString("No se presentó")))
                .andExpect(content().string(containsString("Presentada en tu contra sobre")))
                .andExpect(content().string(not(containsString("Capturas del chat"))))
                .andExpect(content().string(not(containsString("/imagen"))))
                .andExpect(content().string(not(containsString("Ver mi evidencia"))))
                .andExpect(content().string(not(containsString(MIS_DENUNCIAS_ACTUAL))))
                .andExpect(content().string(not(containsString("beto@unal.edu.co"))))
                .andExpect(content().string(not(containsString("3109876543"))));
    }

    @Test
    void unTerceroNoPuedeVerElDetalle() throws Exception {
        Integer solicitudId = cerrada();
        enviar(solicitudId).andExpect(redirectedUrl("/denuncias"));
        Integer denunciaId = denunciaRepository.findAll().getFirst().getId();
        perfiles.registrar("sub-carla", "carla@unal.edu.co", "Carla", "3201112233", List.of());

        mvc.perform(get("/denuncias/" + denunciaId).with(como("sub-carla")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/denuncias/" + (denunciaId + 1000)).with(beto()))
                .andExpect(status().isNotFound());
    }

    @Test
    void elDenuncianteConservaSuEvidenciaYElDenunciadoNo() throws Exception {
        Integer solicitudId = cerrada();
        MockMultipartFile imagen = new MockMultipartFile("imagen", "evidencia.png", "image/png",
                new byte[] { 1, 2, 3 });
        mvc.perform(multipart("/denuncias").file(imagen)
                .param("solicitudId", solicitudId.toString())
                .param("motivo", "No se presentó")
                .param("evidenciaTexto", "Capturas del chat")
                .with(beto()).with(csrf()))
                .andExpect(redirectedUrl("/denuncias"));
        Integer denunciaId = denunciaRepository.findAll().getFirst().getId();

        mvc.perform(get("/denuncias").with(beto()))
                .andExpect(content().string(containsString("Capturas del chat")))
                .andExpect(content().string(containsString("/denuncias/" + denunciaId + "/imagen")));
        mvc.perform(get("/denuncias/" + denunciaId + "/imagen").with(beto()))
                .andExpect(status().isOk());

        mvc.perform(get("/denuncias").with(ana()))
                .andExpect(content().string(not(containsString("Capturas del chat"))));
        mvc.perform(get("/denuncias/" + denunciaId + "/imagen").with(ana()))
                .andExpect(status().isNotFound());
    }

    private org.springframework.test.web.servlet.ResultActions enviar(Integer solicitudId) throws Exception {
        return mvc.perform(multipart("/denuncias")
                .param("solicitudId", solicitudId.toString())
                .param("motivo", "No se presentó")
                .param("evidenciaTexto", "Capturas del chat")
                .with(beto()).with(csrf()));
    }

    /** Beto contrata, Ana acepta y Beto confirma la finalización. */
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
