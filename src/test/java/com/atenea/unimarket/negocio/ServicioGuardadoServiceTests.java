package com.atenea.unimarket.negocio;

import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.atenea.unimarket.datos.modelo.Servicio;
import com.atenea.unimarket.datos.modelo.ServicioGuardado;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.ServicioGuardadoRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/servicio-guardado-service-test.db")
class ServicioGuardadoServiceTests {

    @Autowired
    ServicioGuardadoService servicioGuardado;

    @Autowired
    PerfilService perfiles;

    @Autowired
    ServicioService catalogo;

    @Autowired
    ServicioGuardadoRepository guardados;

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
        guardados.deleteAll();
        servicios.deleteAll();
        perfilRepository.deleteAll();
        usuarios.deleteAll();
        anaId = perfiles.registrar("sub-ana", "ana@unal.edu.co", "Ana", "3001234567", List.of())
                .getUsuario().getId();
        betoId = perfiles.registrar("sub-beto", "beto@unal.edu.co", "Beto", "3109876543", List.of())
                .getUsuario().getId();
        Integer tutoriasId = catalogo.categorias().stream()
                .filter(categoria -> categoria.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
        servicioId = catalogo.publicar(anaId,
                new DatosServicio(tutoriasId, "Cálculo I", "Tutorías de cálculo.", 25000, 4,
                        null, null, List.of()))
                .getId();
    }

    @Test
    void guardarAsociaElServicioAlUsuarioYRegistraLaFecha() {
        ServicioGuardado guardado = servicioGuardado.guardar(betoId, servicioId);

        assertThat(guardado.getId()).isNotNull();
        assertThat(guardado.getUsuario().getId()).isEqualTo(betoId);
        assertThat(guardado.getServicio().getId()).isEqualTo(servicioId);
        assertThat(guardado.getFechaGuardado()).isNotNull();
        assertThat(servicioGuardado.estaGuardado(betoId, servicioId)).isTrue();
    }

    @Test
    void guardarDosVecesNoDuplicaNiCambiaElRegistroExistente() {
        ServicioGuardado primero = servicioGuardado.guardar(betoId, servicioId);

        ServicioGuardado segundo = servicioGuardado.guardar(betoId, servicioId);

        assertThat(segundo.getId()).isEqualTo(primero.getId());
        assertThat(segundo.getFechaGuardado())
                .isEqualTo(primero.getFechaGuardado().truncatedTo(ChronoUnit.MILLIS));
        assertThat(guardados.count()).isEqualTo(1);
    }

    @Test
    void guardarNoFallaSiOtroIntentoYaInsertoElRegistro() {
        jdbc.update("INSERT INTO servicio_guardado (usuario_id, servicio_id, fecha_guardado) VALUES (?, ?, ?)",
                betoId, servicioId, "2026-03-01 10:00:00");
        ServicioGuardado existente = guardados.findByUsuarioIdAndServicioId(betoId, servicioId).orElseThrow();

        ServicioGuardado resultado = servicioGuardado.guardar(betoId, servicioId);

        assertThat(resultado.getId()).isEqualTo(existente.getId());
        assertThat(resultado.getFechaGuardado()).isEqualTo(existente.getFechaGuardado());
        assertThat(guardados.count()).isEqualTo(1);
    }

    @Test
    void guardarRechazaUnServicioQueYaNoEstaDisponible() {
        Servicio servicio = servicios.findById(servicioId).orElseThrow();
        servicio.activar();
        servicios.saveAndFlush(servicio);

        assertThatThrownBy(() -> servicioGuardado.guardar(betoId, servicioId))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasMessage("Este servicio ya no está disponible y no se puede guardar.");

        assertThat(guardados.count()).isZero();
    }

    @Test
    void guardarUnServicioInexistenteLanzaLaExcepcionExistente() {
        assertThatThrownBy(() -> servicioGuardado.guardar(betoId, 999999))
                .isInstanceOf(ServicioNoEncontradoException.class);

        assertThat(guardados.count()).isZero();
    }

    @Test
    void elOfertadorNoPuedeGuardarSuPropioServicio() {
        assertThatThrownBy(() -> servicioGuardado.guardar(anaId, servicioId))
                .isInstanceOf(ServicioGuardadoNoPermitidoException.class)
                .hasMessage("No puedes guardar tu propio servicio.");

        assertThat(guardados.count()).isZero();
    }

    @Test
    void losGuardadosDeUnUsuarioNoAparecenEnLaListaDeOtro() {
        servicioGuardado.guardar(betoId, servicioId);

        assertThat(servicioGuardado.listar(betoId))
                .extracting(guardado -> guardado.getServicio().getId())
                .containsExactly(servicioId);
        assertThat(servicioGuardado.listar(anaId)).isEmpty();
        assertThat(servicioGuardado.estaGuardado(anaId, servicioId)).isFalse();
    }

    @Test
    void listarOrdenaLosGuardadosDelMasRecienteAlMasAntiguo() {
        Integer tutoriasId = catalogo.categorias().stream()
                .filter(categoria -> categoria.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
        Servicio otroServicio = catalogo.publicar(anaId,
                new DatosServicio(tutoriasId, "Cálculo II", "Tutorías de cálculo.", 25000, 4,
                        null, null, List.of()));
        ServicioGuardado antiguo = servicioGuardado.guardar(betoId, servicioId);
        ServicioGuardado reciente = servicioGuardado.guardar(betoId, otroServicio.getId());
        jdbc.update("UPDATE servicio_guardado SET fecha_guardado = ? WHERE id = ?",
                "2026-01-01 10:00:00", antiguo.getId());
        jdbc.update("UPDATE servicio_guardado SET fecha_guardado = ? WHERE id = ?",
                "2026-02-01 10:00:00", reciente.getId());

        assertThat(servicioGuardado.listar(betoId))
                .extracting(guardado -> guardado.getServicio().getId())
                .containsExactly(otroServicio.getId(), servicioId);
    }
}
