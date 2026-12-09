package com.atenea.unimarket.negocio;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.atenea.unimarket.datos.modelo.Resena;
import com.atenea.unimarket.datos.repositorio.DenunciaRepository;
import com.atenea.unimarket.datos.repositorio.NotificacionRepository;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.PropuestaRepository;
import com.atenea.unimarket.datos.repositorio.ResenaRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** RESEÑA-USR-H01, H02 y H03: una prueba por criterio de aceptación. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/resena-service-test.db")
class ResenaServiceTests {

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
    Integer carlaId;
    Integer tutorias;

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
        carlaId = perfiles.registrar("sub-carla", "carla@unal.edu.co", "Carla", "3201112233", List.of()).getUsuario().getId();
        tutorias = catalogo.categorias().stream().filter(c -> c.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
    }

    // Criterio 1
    @Test
    void soloSePuedeResenarUnaSolicitudCerrada() {
        Integer solicitudId = solicitudes.crear(betoId, publicar("Cálculo I"), null).getId();

        assertThatThrownBy(() -> resenas.publicar(solicitudId, betoId, 5, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("cerrado");

        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        assertThatThrownBy(() -> resenas.publicar(solicitudId, betoId, 5, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("cerrado");

        assertThat(resenaRepository.count()).isZero();
    }

    // Criterio 1: solo las dos partes del servicio
    @Test
    void unTerceroNoPuedeResenar() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        assertThatThrownBy(() -> resenas.publicar(solicitudId, carlaId, 5, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("participantes");
        assertThat(resenaRepository.count()).isZero();
    }

    // Criterio 2
    @Test
    void laCalificacionEsObligatoriaYDebeEstarEntre1Y5() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        assertThatThrownBy(() -> resenas.publicar(solicitudId, betoId, null, "Solo comentario"))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("obligatoria");
        assertThatThrownBy(() -> resenas.publicar(solicitudId, betoId, 0, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("entre 1 y 5");
        assertThatThrownBy(() -> resenas.publicar(solicitudId, betoId, 6, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("entre 1 y 5");
        assertThat(resenaRepository.count()).isZero();

        Resena sinComentario = resenas.publicar(solicitudId, betoId, 4, "   ");
        assertThat(sinComentario.getComentario()).isNull();
    }

    // Criterio 3
    @Test
    void laResenaQuedaEnElPerfilDeLaContraparteYActualizaElPromedio() {
        Integer primera = cerrada(publicar("Cálculo I"));
        Integer segunda = cerrada(publicar("Álgebra lineal"));

        Resena delCliente = resenas.publicar(primera, betoId, 5, "Explica muy bien.");
        assertThat(delCliente.getAutor().getId()).isEqualTo(betoId);
        assertThat(delCliente.getResenado().getId()).isEqualTo(anaId);
        assertThat(delCliente.getSolicitud().getId()).isEqualTo(primera);
        assertThat(delCliente.getComentario()).isEqualTo("Explica muy bien.");
        assertThat(resenas.promedioDe(anaId)).isEqualTo(5.0);

        resenas.publicar(segunda, betoId, 2, null);
        assertThat(resenas.promedioDe(anaId)).isEqualTo(3.5);
        assertThat(resenas.resenasDe(anaId)).hasSize(2);

        Resena delOfertador = resenas.publicar(primera, anaId, 4, null);
        assertThat(delOfertador.getResenado().getId()).isEqualTo(betoId);
        assertThat(resenas.promedioDe(betoId)).isEqualTo(4.0);
        assertThat(resenas.promedioDe(carlaId)).isNull();
        assertThat(resenas.resenasDe(carlaId)).isEmpty();
    }

    // Criterio 4
    @Test
    void noSePublicaMasDeUnaResenaDelMismoAutorParaLaMismaSolicitud() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));
        resenas.publicar(solicitudId, betoId, 5, null);

        assertThatThrownBy(() -> resenas.publicar(solicitudId, betoId, 1, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("Ya publicaste");
        assertThat(resenaRepository.count()).isEqualTo(1);
        assertThat(resenas.yaReseno(solicitudId, betoId)).isTrue();
        assertThat(resenas.yaReseno(solicitudId, anaId)).isFalse();
        assertThat(resenas.promedioDe(anaId)).isEqualTo(5.0);
    }

    // RESEÑA-USR-H02 - Criterio 2: consultar y editar reseña existente sin duplicar
    @Test
    void elAutorPuedeConsultarYEditarSuResenaExistenteSinDuplicar() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));
        Resena original = resenas.publicar(solicitudId, betoId, 3, "Aceptable.");

        assertThat(resenas.buscarDeAutor(solicitudId, betoId)).isPresent();
        assertThat(resenas.buscarDeAutor(solicitudId, anaId)).isEmpty();
        assertThat(original.getFechaActualizacion()).isEqualTo(original.getFechaPublicacion());

        Resena editada = resenas.editar(solicitudId, betoId, 5, "  Excelente servicio.  ");

        assertThat(editada.getId()).isEqualTo(original.getId());
        assertThat(editada.getCalificacion()).isEqualTo(5);
        assertThat(editada.getComentario()).isEqualTo("Excelente servicio.");
        assertThat(editada.getFechaActualizacion()).isAfterOrEqualTo(original.getFechaPublicacion());
        assertThat(resenaRepository.count()).isEqualTo(1);
        assertThat(resenas.promedioDe(anaId)).isEqualTo(5.0);

        Resena sinComentario = resenas.editar(solicitudId, betoId, 4, "   ");
        assertThat(sinComentario.getComentario()).isNull();
        assertThat(resenas.promedioDe(anaId)).isEqualTo(4.0);
    }

    // RESEÑA-USR-H02: validaciones al intentar editar
    @Test
    void noSePuedeEditarUnaResenaInexistenteNiConCalificacionInvalida() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        assertThatThrownBy(() -> resenas.editar(solicitudId, betoId, 4, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("Aún no has publicado");

        resenas.publicar(solicitudId, betoId, 5, "Muy bien.");

        assertThatThrownBy(() -> resenas.editar(solicitudId, anaId, 4, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("Aún no has publicado");
        assertThatThrownBy(() -> resenas.editar(solicitudId, carlaId, 4, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("participantes");
        assertThatThrownBy(() -> resenas.editar(solicitudId, betoId, 0, null))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("entre 1 y 5");
        assertThat(resenas.promedioDe(anaId)).isEqualTo(5.0);
    }

    // RESEÑA-USR-H02: la edición también exige una solicitud cerrada
    @Test
    void noSePuedeEditarSiLaSolicitudNoEstaCerrada() {
        Integer solicitudId = solicitudes.crear(betoId, publicar("Cálculo I"), null).getId();

        assertThatThrownBy(() -> resenas.editar(solicitudId, betoId, 4, "Nuevo comentario."))
                .isInstanceOf(ResenaNoPermitidaException.class).hasMessageContaining("cerrado");
        assertThat(resenaRepository.count()).isZero();
    }

    // RESEÑA-USR-H03, criterio 1 y 2: la denuncia activa no impide publicar y la reseña queda "en revisión"
    @Test
    void conDenunciaActivaContraLaContraparteSePublicaEnRevision() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));
        denunciar(solicitudId, betoId);

        Resena resena = resenas.publicar(solicitudId, betoId, 2, "No llegó a dos sesiones.");

        assertThat(resena.getResenado().getId()).isEqualTo(anaId);
        assertThat(resena.getSolicitud().getId()).isEqualTo(solicitudId);
        assertThat(resena.getSolicitud().getServicio().getTitulo()).isEqualTo("Cálculo I");
        assertThat(resenas.resenasDe(anaId)).extracting(Resena::getId).containsExactly(resena.getId());
        assertThat(resenas.promedioDe(anaId)).isEqualTo(2.0);
        assertThat(resenas.enRevisionDe(anaId)).containsExactly(resena.getId());
        assertThat(resenas.enRevisionDe(betoId)).isEmpty();
    }

    // RESEÑA-USR-H03: sin denuncia no hay marca
    @Test
    void sinDenunciaLaResenaNoEstaEnRevision() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        Resena resena = resenas.publicar(solicitudId, betoId, 5, null);

        assertThat(resenas.resenasDe(anaId)).extracting(Resena::getId).containsExactly(resena.getId());
        assertThat(resenas.enRevisionDe(anaId)).isEmpty();
    }

    // RESEÑA-USR-H03: la denuncia contra quien reseña no marca su reseña, sí la que recibe
    @Test
    void laDenunciaContraElAutorNoMarcaLaResenaQueEscribio() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));
        denunciar(solicitudId, anaId);

        Resena deBeto = resenas.publicar(solicitudId, betoId, 4, null);
        Resena deAna = resenas.publicar(solicitudId, anaId, 1, null);

        assertThat(resenas.enRevisionDe(anaId)).doesNotContain(deBeto.getId()).isEmpty();
        assertThat(resenas.enRevisionDe(betoId)).containsExactly(deAna.getId());
        assertThat(resenas.promedioDe(anaId)).isEqualTo(4.0);
        assertThat(resenas.promedioDe(betoId)).isEqualTo(1.0);
    }

    // RESEÑA-USR-H03: una denuncia por otra solicitud del mismo servicio no marca la reseña
    @Test
    void laDenunciaPorOtraSolicitudDelMismoServicioNoMarcaLaResena() {
        Integer servicioId = publicar("Cálculo I");
        Integer deCarla = solicitudes.crear(carlaId, servicioId, null).getId();
        Integer deBeto = cerrada(servicioId);
        // Dato sintético: otra experiencia del mismo servicio, con Carla, que se pueda denunciar.
        jdbc.update("UPDATE solicitud_compra SET estado = 'CERRADA' WHERE id = ?", deCarla);
        denunciar(deCarla, carlaId);

        Resena resena = resenas.publicar(deBeto, betoId, 3, null);

        assertThat(denunciaRepository.count()).isEqualTo(1);
        assertThat(resenas.enRevisionDe(anaId)).doesNotContain(resena.getId()).isEmpty();
    }

    // RESEÑA-USR-H03: la marca se calcula al mostrar y desaparece cuando la denuncia queda RESUELTA
    @Test
    void alResolverseLaDenunciaLaMarcaDesapareceSinCambiarLaResena() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));
        Integer denunciaId = denunciar(solicitudId, betoId);
        Resena resena = resenas.publicar(solicitudId, betoId, 2, null);
        assertThat(resenas.enRevisionDe(anaId)).containsExactly(resena.getId());

        // No hay moderación todavía: se simula la resolución directamente en la base de datos.
        jdbc.update("UPDATE denuncia SET estado = 'RESUELTA' WHERE id = ?", denunciaId);

        assertThat(resenas.enRevisionDe(anaId)).isEmpty();
        assertThat(resenas.resenasDe(anaId)).extracting(Resena::getId).containsExactly(resena.getId());
        assertThat(resenas.promedioDe(anaId)).isEqualTo(2.0);
    }

    private Integer denunciar(Integer solicitudId, Integer denuncianteId) {
        return denuncias.registrar(solicitudId, denuncianteId, "Incumplió lo acordado.",
                "No se presentó a las sesiones.", null, null).getId();
    }

    private Integer publicar(String titulo) {
        return catalogo.publicar(anaId, new DatosServicio(tutorias, titulo,
                "Tutorías de " + titulo + ".", 25000, 4, null, null, List.of())).getId();
    }

    /** Beto contrata el servicio, Ana acepta y Beto confirma la finalización. */
    private Integer cerrada(Integer servicioId) {
        Integer solicitudId = solicitudes.crear(betoId, servicioId, null).getId();
        solicitudes.aceptar(solicitudId, anaId, vigente(solicitudId));
        solicitudes.confirmarFinalizacion(solicitudId, betoId);
        return solicitudId;
    }

    private Integer vigente(Integer solicitudId) {
        return propuestaRepository.findFirstBySolicitudIdOrderByNumeroRondaDesc(solicitudId).orElseThrow().getId();
    }
}
