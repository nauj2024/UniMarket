package com.atenea.unimarket.presentacion;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.atenea.unimarket.datos.modelo.Servicio;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.ServicioGuardadoRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;
import com.atenea.unimarket.negocio.DatosServicio;
import com.atenea.unimarket.negocio.PerfilService;
import com.atenea.unimarket.negocio.ServicioGuardadoService;
import com.atenea.unimarket.negocio.ServicioService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/servicio-guardado-controller-test.db")
@AutoConfigureMockMvc
class ServicioGuardadoControllerTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    PerfilService perfiles;

    @Autowired
    ServicioService catalogo;

    @Autowired
    ServicioGuardadoService servicioGuardado;

    @Autowired
    ServicioGuardadoRepository guardados;

    @Autowired
    ServicioRepository servicios;

    @Autowired
    PerfilRepository perfilRepository;

    @Autowired
    UsuarioRepository usuarios;

    Integer anaId;
    Integer betoId;
    Integer carlaId;
    Integer servicioId;

    @BeforeEach
    void preparar() {
        guardados.deleteAll();
        servicios.deleteAll();
        perfilRepository.deleteAll();
        usuarios.deleteAll();
        anaId = perfiles.registrar("sub-ana", "ana@unal.edu.co", "Ana", "3001234567", List.of())
                .getUsuario().getId();
        betoId = perfiles.registrar("sub-beto", "beto@unal.edu.co", "Beto", "3109876543", List.of())
                .getUsuario().getId();
        carlaId = perfiles.registrar("sub-carla", "carla@unal.edu.co", "Carla", "3201112233", List.of())
                .getUsuario().getId();
        servicioId = publicar("Cálculo I");
    }

    @Test
    void guardarConCsrfConfirmaYRedirigeAlServicio() throws Exception {
        mvc.perform(post("/servicios/" + servicioId + "/guardar").with(beto()).with(csrf()))
                .andExpect(redirectedUrl("/servicios/" + servicioId))
                .andExpect(flash().attribute("mensaje", "Servicio guardado en tu colección"));

        assertThat(servicioGuardado.estaGuardado(betoId, servicioId)).isTrue();
    }

    @Test
    void guardarSinTokenCsrfSeRechaza() throws Exception {
        mvc.perform(post("/servicios/" + servicioId + "/guardar").with(beto()))
                .andExpect(status().isForbidden());

        assertThat(guardados.count()).isZero();
    }

    @Test
    void elOfertadorNoVeLaAccionDeGuardar() throws Exception {
        mvc.perform(get("/servicios/" + servicioId).with(ana()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/servicios/" + servicioId + "/guardar"))))
                .andExpect(content().string(not(containsString("Guardado ✓"))));
    }

    @Test
    void elClienteVeElBotonConFormularioCsrfYElEnlaceAMisGuardados() throws Exception {
        mvc.perform(get("/servicios/" + servicioId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/servicios/" + servicioId + "/guardar")))
                .andExpect(content().string(containsString(">Guardar</button>")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("href=\"/guardados\"")))
                .andExpect(content().string(containsString("Mis guardados")));
    }

    @Test
    void elDetalleMuestraQueElServicioYaEstaGuardado() throws Exception {
        servicioGuardado.guardar(betoId, servicioId);

        mvc.perform(get("/servicios/" + servicioId).with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Guardado ✓")))
                .andExpect(content().string(not(containsString("/servicios/" + servicioId + "/guardar"))));
    }

    @Test
    void unErrorDeDominioSeMuestraComoMensajeFlash() throws Exception {
        mvc.perform(post("/servicios/" + servicioId + "/guardar").with(ana()).with(csrf()))
                .andExpect(redirectedUrl("/servicios/" + servicioId))
                .andExpect(flash().attribute("error", "No puedes guardar tu propio servicio."));

        mvc.perform(get("/servicios/" + servicioId).with(ana())
                        .flashAttr("error", "No puedes guardar tu propio servicio."))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No puedes guardar tu propio servicio.")));
    }

    @Test
    void unServicioInexistenteMuestraElErrorEnElCatalogo() throws Exception {
        mvc.perform(post("/servicios/999999/guardar").with(beto()).with(csrf()))
                .andExpect(redirectedUrl("/servicios"))
                .andExpect(flash().attribute("error", "El servicio no existe."));

        mvc.perform(get("/servicios").with(beto()).flashAttr("error", "El servicio no existe."))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("El servicio no existe.")));
    }

    @Test
    void guardarUnServicioNoDisponibleMuestraErrorEnElCatalogo() throws Exception {
        Servicio servicio = servicios.findById(servicioId).orElseThrow();
        servicio.activar();
        servicios.saveAndFlush(servicio);

        mvc.perform(post("/servicios/" + servicioId + "/guardar").with(beto()).with(csrf()))
                .andExpect(redirectedUrl("/servicios"))
                .andExpect(flash().attribute("error",
                        "Este servicio ya no está disponible y no se puede guardar."));

        mvc.perform(get("/servicios").with(beto())
                        .flashAttr("error", "Este servicio ya no está disponible y no se puede guardar."))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Este servicio ya no está disponible y no se puede guardar.")));
    }

    @Test
    void guardadosListaSoloLosServiciosDelUsuarioActual() throws Exception {
        Integer otroServicioId = publicar("Cálculo II");
        servicioGuardado.guardar(betoId, servicioId);
        servicioGuardado.guardar(carlaId, otroServicioId);

        mvc.perform(get("/guardados").with(beto()))
                .andExpect(status().isOk())
                .andExpect(view().name("servicio/guardados"))
                .andExpect(content().string(containsString("Cálculo I")))
                .andExpect(content().string(containsString("Tutorías")))
                .andExpect(content().string(containsString("$25.000 COP")))
                .andExpect(content().string(containsString("/servicios/" + servicioId)))
                .andExpect(content().string(not(containsString("Cálculo II"))));
    }

    @Test
    void guardadosMuestraUnMensajeAmableCuandoLaListaEstaVacia() throws Exception {
        mvc.perform(get("/guardados").with(carla()))
                .andExpect(status().isOk())
                .andExpect(view().name("servicio/guardados"))
                .andExpect(content().string(containsString("Todavía no has guardado servicios.")))
                .andExpect(content().string(containsString("/servicios")));
    }

    @Test
    void guardadosMuestraNoDisponibleSinEnlaceAlDetalle() throws Exception {
        servicioGuardado.guardar(betoId, servicioId);
        Servicio servicio = servicios.findById(servicioId).orElseThrow();
        servicio.activar();
        servicios.saveAndFlush(servicio);

        mvc.perform(get("/guardados").with(beto()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No disponible")))
                .andExpect(content().string(not(containsString("href=\"/servicios/" + servicioId + "\""))));

        assertThat(guardados.count()).isEqualTo(1);
    }

    private Integer publicar(String titulo) {
        Integer tutoriasId = catalogo.categorias().stream()
                .filter(categoria -> categoria.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
        return catalogo.publicar(anaId, new DatosServicio(tutoriasId, titulo,
                "Tutorías de cálculo diferencial.", 25000, 4, null, null, List.of()))
                .getId();
    }

    private RequestPostProcessor ana() {
        return como("sub-ana");
    }

    private RequestPostProcessor beto() {
        return como("sub-beto");
    }

    private RequestPostProcessor carla() {
        return como("sub-carla");
    }

    private RequestPostProcessor como(String sub) {
        return oidcLogin().idToken(token -> token.subject(sub).claim("email", sub + "@unal.edu.co"));
    }
}
