package com.atenea.unimarket.negocio;

import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.atenea.unimarket.datos.modelo.Categoria;
import com.atenea.unimarket.datos.modelo.DiaSemana;
import com.atenea.unimarket.datos.modelo.EstadoServicio;
import com.atenea.unimarket.datos.modelo.FranjaHorario;
import com.atenea.unimarket.datos.modelo.Servicio;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/servicio-service-test.db")
class ServicioServiceTests {

    @Autowired
    ServicioService servicio;

    @Autowired
    PerfilService perfiles;

    @Autowired
    ServicioRepository servicios;

    @Autowired
    PerfilRepository perfilRepository;

    @Autowired
    UsuarioRepository usuarios;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    Integer anaId;
    Categoria tutorias;

    @BeforeEach
    void preparar() {
        servicios.deleteAll();
        perfilRepository.deleteAll();
        usuarios.deleteAll();
        anaId = perfiles.registrar("sub-ana", "ana@unal.edu.co", "Ana", "3001234567", List.of()).getUsuario().getId();
        tutorias = servicio.categorias().stream().filter(c -> c.getNombre().equals("Tutorías")).findFirst().orElseThrow();
    }

    @Test
    void catalogoOrdenaPorFechaAscendentePorDefectoYPermiteMasRecientes() {
        Servicio reciente = servicio.publicar(anaId, datos(25000, 4));
        Servicio antiguo = servicio.publicar(anaId, datos(25000, 4));
        jdbc.update("UPDATE servicio SET fecha_publicacion = ? WHERE id = ?",
                "2026-02-01 10:00:00", reciente.getId());
        jdbc.update("UPDATE servicio SET fecha_publicacion = ? WHERE id = ?",
                "2026-01-01 10:00:00", antiguo.getId());

        for (String orden : new String[] {null, "", "desconocido", "ANTIGUOS"}) {
            assertThat(servicio.buscarDisponibles(List.of(), null, OrdenServicio.desde(orden), 0).getContent())
                    .extracting(Servicio::getId).containsExactly(antiguo.getId(), reciente.getId());
        }
        assertThat(servicio.buscarDisponibles(List.of(), null, OrdenServicio.desde("RECIENTES"), 0).getContent())
                .extracting(Servicio::getId).containsExactly(reciente.getId(), antiguo.getId());
    }

    @Test
    void buscaTextoCategoriasYExcluyeServiciosNoDisponibles() {
        Servicio primero = servicio.publicar(anaId, datos(25000, 4));
        Categoria otra = servicio.categorias().stream().filter(c -> !c.getId().equals(tutorias.getId())).findFirst().orElseThrow();
        Servicio segundo = servicio.publicar(anaId, new DatosServicio(otra.getId(), "Diseño", "Otro", 30000, 2, null, null, List.of()));
        assertThat(servicio.buscarDisponibles(List.of(tutorias.getId(), otra.getId()), "", OrdenServicio.ANTIGUOS, 0).getContent()).hasSize(2);
        assertThat(servicio.buscarDisponibles(List.of(tutorias.getId()), " ana ", OrdenServicio.ANTIGUOS, 0).getContent())
                .extracting(Servicio::getId).containsExactly(primero.getId());
        assertThat(servicio.buscarDisponibles(List.of(otra.getId()), "Título", OrdenServicio.ANTIGUOS, 0).getContent()).isEmpty();
        jdbc.update("UPDATE servicio SET estado = 'ACTIVO' WHERE id = ?", segundo.getId());
        assertThat(servicio.buscarDisponibles(List.of(), null, OrdenServicio.ANTIGUOS, 0).getContent())
                .extracting(Servicio::getId).containsExactly(primero.getId());
    }

    @Test
    void buscaCaracteresEspecialesLiteralmenteYConservaMayusculasConTilde() {
        Servicio publicado = servicio.publicar(anaId, new DatosServicio(tutorias.getId(), "ÁLGEBRA 100%_", "Otro", 25000, 4, null, null, List.of()));
        for (String texto : List.of("ÁLGEBRA", "%_")) {
            assertThat(servicio.buscarDisponibles(List.of(), texto, OrdenServicio.ANTIGUOS, 0).getContent())
                    .extracting(Servicio::getId).containsExactly(publicado.getId());
        }
        assertThat(servicio.buscarDisponibles(List.of(), "100_", OrdenServicio.ANTIGUOS, 0).getContent()).isEmpty();
    }

    @Test
    void lasCategoriasVienenDeLaMigracion() {
        assertThat(servicio.categorias()).extracting(Categoria::getNombre).containsExactly(
                "Asesoría de tesis y trabajos", "Clases particulares", "Diseño", "Escritura", "Tutorías");
    }

    @Test
    void publicarCreaElServicioDisponibleYAsociado() {
        List<FranjaHorario> horarios = List.of(new FranjaHorario(DiaSemana.SABADO, LocalTime.of(9, 0), LocalTime.of(12, 0)));

        Servicio publicado = servicio.publicar(anaId, new DatosServicio(tutorias.getId(), "  Cálculo I  ",
                "Tutorías de cálculo diferencial.", 25000, 4, " ", "Matemáticas", horarios));

        Servicio guardado = servicios.findById(publicado.getId()).orElseThrow();
        assertThat(guardado.getEstado()).isEqualTo(EstadoServicio.DISPONIBLE);
        assertThat(guardado.getOfertador().getId()).isEqualTo(anaId);
        assertThat(guardado.getCategoria().getId()).isEqualTo(tutorias.getId());
        assertThat(guardado.getTitulo()).isEqualTo("Cálculo I");
        assertThat(guardado.getTarifaPorHora()).isEqualTo(25000);
        assertThat(guardado.getIntensidadHoraria()).isEqualTo(4);
        assertThat(guardado.getExperiencia()).isNull();
        assertThat(guardado.getEspecialidad()).isEqualTo("Matemáticas");
        assertThat(guardado.getHorariosDisponibilidad()).isEqualTo(horarios);
        assertThat(guardado.getFechaPublicacion()).isNotNull();

        assertThat(servicio.disponiblesEnCategoria(tutorias.getId())).extracting(Servicio::getId).containsExactly(publicado.getId());
        assertThat(servicio.disponiblesDeOfertador(anaId)).extracting(Servicio::getId).containsExactly(publicado.getId());
    }

    @Test
    void repetirElMismoEnvioDevuelveLaPublicacionOriginal() {
        UUID clave = UUID.randomUUID();

        Servicio primero = servicio.publicar(anaId, datos(25000, 4), clave);
        Servicio repetido = servicio.publicar(anaId, datos(25000, 4), clave);

        assertThat(repetido.getId()).isEqualTo(primero.getId());
        assertThat(servicios.count()).isEqualTo(1);
    }

    @Test
    void formulariosDistintosPuedenPublicarServiciosIdenticos() {
        Servicio primero = servicio.publicar(anaId, datos(25000, 4), UUID.randomUUID());
        Servicio segundo = servicio.publicar(anaId, datos(25000, 4), UUID.randomUUID());
        Servicio sinClave = servicio.publicar(anaId, datos(25000, 4));
        Servicio otroSinClave = servicio.publicar(anaId, datos(25000, 4));

        assertThat(List.of(primero.getId(), segundo.getId(), sinClave.getId(), otroSinClave.getId())).doesNotHaveDuplicates();
        assertThat(servicios.count()).isEqualTo(4);
    }

    @Test
    void laClaveDeEnvioEsPropiaDeCadaOfertador() {
        Integer betoId = perfiles.registrar("sub-beto", "beto@unal.edu.co", "Beto", "3109876543", List.of())
                .getUsuario().getId();
        UUID clave = UUID.randomUUID();

        Servicio deAna = servicio.publicar(anaId, datos(25000, 4), clave);
        Servicio deBeto = servicio.publicar(betoId, datos(25000, 4), clave);

        assertThat(deBeto.getId()).isNotEqualTo(deAna.getId());
        assertThat(servicios.findById(deBeto.getId()).orElseThrow().getOfertador().getId()).isEqualTo(betoId);
    }

    @Test
    void unEnvioFallidoNoGuardaNadaYSuReintentoPublica() {
        UUID clave = UUID.randomUUID();
        assertThatThrownBy(() -> servicio.publicar(anaId,
                new DatosServicio(9999, "T", "D", 25000, 4, null, null, List.of()), clave))
                .isInstanceOf(CategoriaNoEncontradaException.class);
        assertThatThrownBy(() -> servicio.publicar(anaId, datos(0, 4), clave))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(servicios.count()).isZero();

        Servicio publicado = servicio.publicar(anaId, datos(25000, 4), clave);

        assertThat(servicio.publicar(anaId, datos(25000, 4), clave).getId()).isEqualTo(publicado.getId());
        assertThat(servicios.count()).isEqualTo(1);
    }

    @Test
    void reintentosSimultaneosDelMismoEnvioPublicanUnaSolaVez() throws Exception {
        UUID clave = UUID.randomUUID();
        int intentos = 4;
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(intentos);
        try {
            List<Future<Integer>> resultados = new java.util.ArrayList<>();
            for (int i = 0; i < intentos; i++) {
                resultados.add(hilos.submit(() -> {
                    salida.await();
                    return servicio.publicar(anaId, datos(25000, 4), clave).getId();
                }));
            }
            salida.countDown();
            Set<Integer> ids = new java.util.HashSet<>();
            for (Future<Integer> resultado : resultados) {
                ids.add(resultado.get(30, TimeUnit.SECONDS));
            }
            assertThat(ids).hasSize(1);
            assertThat(servicios.count()).isEqualTo(1);
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    void rechazaTarifaMenorOIgualACeroEIntensidadFueraDeRango() {
        for (int tarifa : new int[] {0, -1000}) {
            assertThatThrownBy(() -> servicio.publicar(anaId, datos(tarifa, 4)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        for (int intensidad : new int[] {0, 169}) {
            assertThatThrownBy(() -> servicio.publicar(anaId, datos(25000, intensidad)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(servicios.count()).isZero();
    }

    @Test
    void rechazaCategoriaInexistenteYCamposObligatoriosVacios() {
        assertThatThrownBy(() -> servicio.publicar(anaId,
                new DatosServicio(9999, "T", "D", 25000, 4, null, null, List.of())))
                .isInstanceOf(CategoriaNoEncontradaException.class);
        assertThatThrownBy(() -> servicio.publicar(anaId,
                new DatosServicio(tutorias.getId(), " ", "D", 25000, 4, null, null, List.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.publicar(anaId,
                new DatosServicio(tutorias.getId(), "T", "D", null, 4, null, null, List.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(servicios.count()).isZero();
    }

    @Test
    void rechazaTextosMasLargosQueElLimite() {
        String largo = "x".repeat(101);
        assertThatThrownBy(() -> servicio.publicar(anaId,
                new DatosServicio(tutorias.getId(), largo, "D", 25000, 4, null, null, List.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.publicar(anaId,
                new DatosServicio(tutorias.getId(), "T", "D", 25000, 4, null, largo, List.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.publicar(anaId,
                new DatosServicio(tutorias.getId(), "T", "x".repeat(5001), 25000, 4, null, null, List.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(servicios.count()).isZero();
    }

    @Test
    void laBaseDeDatosTambienLimitaLosTextos() {
        Integer categoria = tutorias.getId();
        String sql = "INSERT INTO servicio (ofertador_id, categoria_id, titulo, descripcion, tarifa_por_hora,"
                + " intensidad_horaria, especialidad, fecha_publicacion, estado) VALUES (?, ?, ?, 'D', 25000, 4, ?, 0, 'DISPONIBLE')";
        assertThatThrownBy(() -> jdbc.update(sql, anaId, categoria, "x".repeat(101), null))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(sql, anaId, categoria, "T", "x".repeat(101)))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThat(jdbc.update(sql, anaId, categoria, "x".repeat(100), "x".repeat(100))).isEqualTo(1);
    }

        // ---- Busqueda en el catalogo: casos que completan los tests existentes ----

    @Test
    void elCatalogoNoIncluyeServiciosActivosCerradosNiCancelados() {
        Integer disponible = publicar(anaId, "Clases de piano", "Descripcion general", tutorias, 20000, null, null);
        for (String estado : List.of("ACTIVO", "CERRADO", "CANCELADO")) {
            marcar(publicar(anaId, "Clases de " + estado, "Descripcion general", tutorias, 20000, null, null), estado);
        }

        assertThat(buscar(null, null, OrdenServicio.ANTIGUOS)).containsExactly(disponible);
    }

    @Test
    void buscaElTextoEnTituloDescripcionEspecialidadExperienciaYNombreDelOfertador() {
        Integer betoId = perfiles.registrar("sub-beto", "beto@unal.edu.co", "Beto", "3109876543", List.of())
                .getUsuario().getId();
        Integer porTitulo = publicar(anaId, "Zafiro avanzado", "Descripcion general", tutorias, 20000, null, null);
        Integer porDescripcion = publicar(anaId, "Segundo", "Incluye quimera semanal", tutorias, 20000, null, null);
        Integer porEspecialidad = publicar(anaId, "Tercero", "Descripcion general", tutorias, 20000, null, "Topologia");
        Integer porExperiencia = publicar(anaId, "Cuarto", "Descripcion general", tutorias, 20000, "Cinco anos en Lisboa", null);
        Integer deBeto = publicar(betoId, "Quinto", "Descripcion general", tutorias, 20000, null, null);

        assertThat(buscar(null, "zafiro", OrdenServicio.ANTIGUOS)).containsExactly(porTitulo);
        assertThat(buscar(null, "QUIMERA", OrdenServicio.ANTIGUOS)).containsExactly(porDescripcion);
        assertThat(buscar(null, "topologia", OrdenServicio.ANTIGUOS)).containsExactly(porEspecialidad);
        assertThat(buscar(null, "lisboa", OrdenServicio.ANTIGUOS)).containsExactly(porExperiencia);
        assertThat(buscar(null, "Beto", OrdenServicio.ANTIGUOS)).containsExactly(deBeto);
    }

    @Test
    void ordenaPorTarifaAscendenteYDescendente() {
        Integer primero = publicar(anaId, "Uno", "Descripcion general", tutorias, 20000, null, null);
        Integer segundo = publicar(anaId, "Dos", "Descripcion general", tutorias, 30000, null, null);
        Integer tercero = publicar(anaId, "Tres", "Descripcion general", tutorias, 10000, null, null);

        assertThat(buscar(null, null, OrdenServicio.ANTIGUOS)).containsExactly(primero, segundo, tercero);
        assertThat(buscar(null, null, OrdenServicio.TARIFA_ASC)).containsExactly(tercero, primero, segundo);
        assertThat(buscar(null, null, OrdenServicio.TARIFA_DESC)).containsExactly(segundo, primero, tercero);
    }

    // ---- Deteccion de posibles duplicados (OFERTA-OFE-H03) ----

    @Test
    void detectaServicioSimilarDelMismoOfertadorSinImportarTildesMayusculasNiConectores() {
        Integer existenteId = publicar(anaId, "Tutorías de cálculo diferencial", "Descripción", tutorias, 25000, null, null);

        assertThat(servicio.buscarSimilar(anaId, new DatosServicio(
                tutorias.getId(), "  tutoria calculo diferencial  ", "Otra descripción",
                30000, 2, null, null, List.of())))
                .map(Servicio::getId)
                .contains(existenteId);
    }

    @Test
    void noDetectaDuplicadoEnOtraCategoriaOtroOfertadorNiTitulosDistintos() {
        publicar(anaId, "Cálculo I", "Descripción", tutorias, 25000, null, null);
        Categoria otra = servicio.categorias().stream().filter(c -> !c.getId().equals(tutorias.getId())).findFirst().orElseThrow();
        Integer betoId = perfiles.registrar("sub-beto", "beto@unal.edu.co", "Beto", "3109876543", List.of())
                .getUsuario().getId();

        assertThat(servicio.buscarSimilar(anaId, new DatosServicio(
                otra.getId(), "Cálculo I", "Descripción", 25000, 4, null, null, List.of()))).isEmpty();
        assertThat(servicio.buscarSimilar(betoId, new DatosServicio(
                tutorias.getId(), "Cálculo I", "Descripción", 25000, 4, null, null, List.of()))).isEmpty();
        assertThat(servicio.buscarSimilar(anaId, new DatosServicio(
                tutorias.getId(), "Cálculo II", "Descripción", 25000, 4, null, null, List.of()))).isEmpty();
        assertThat(servicio.buscarSimilar(anaId, new DatosServicio(
                tutorias.getId(), "Tutoría de álgebra lineal", "Descripción", 25000, 4, null, null, List.of()))).isEmpty();
    }

    @Test
    void consideraServiciosActivosEIgnoraCerradosOCancelados() {
        Integer cerradoId = publicar(anaId, "Física mecánica", "Descripción", tutorias, 25000, null, null);
        Integer canceladoId = publicar(anaId, "Química general", "Descripción", tutorias, 25000, null, null);
        Integer activoId = publicar(anaId, "Álgebra lineal", "Descripción", tutorias, 25000, null, null);
        marcar(cerradoId, "CERRADO");
        marcar(canceladoId, "CANCELADO");
        marcar(activoId, "ACTIVO");

        assertThat(servicio.buscarSimilar(anaId, new DatosServicio(
                tutorias.getId(), "Física mecánica", "D", 25000, 4, null, null, List.of()))).isEmpty();
        assertThat(servicio.buscarSimilar(anaId, new DatosServicio(
                tutorias.getId(), "Química general", "D", 25000, 4, null, null, List.of()))).isEmpty();
        assertThat(servicio.buscarSimilar(anaId, new DatosServicio(
                tutorias.getId(), "Álgebra lineal", "D", 25000, 4, null, null, List.of()))
                .map(Servicio::getId)).contains(activoId);
    }

    private Integer publicar(Integer ofertadorId, String titulo, String descripcion, Categoria categoria,
            int tarifa, String experiencia, String especialidad) {
        return servicio.publicar(ofertadorId, new DatosServicio(categoria.getId(), titulo, descripcion, tarifa, 4,
                experiencia, especialidad, List.of())).getId();
    }

    private List<Integer> buscar(List<Integer> categorias, String texto, OrdenServicio orden) {
        return servicio.buscarDisponibles(categorias, texto, orden, 0).getContent().stream().map(Servicio::getId).toList();
    }

    private void marcar(Integer servicioId, String estado) {
        jdbc.update("UPDATE servicio SET estado = ? WHERE id = ?", estado, servicioId);
    }

    private DatosServicio datos(int tarifa, int intensidad) {
        return new DatosServicio(tutorias.getId(), "Título", "Descripción", tarifa, intensidad, null, null, List.of());
    }
}
