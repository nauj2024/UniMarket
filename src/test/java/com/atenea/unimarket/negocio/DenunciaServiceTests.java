package com.atenea.unimarket.negocio;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.atenea.unimarket.datos.modelo.Denuncia;
import com.atenea.unimarket.datos.modelo.EstadoDenuncia;
import com.atenea.unimarket.datos.modelo.SolicitudCompra;
import com.atenea.unimarket.datos.repositorio.DenunciaRepository;
import com.atenea.unimarket.datos.repositorio.NotificacionRepository;
import com.atenea.unimarket.datos.repositorio.PerfilRepository;
import com.atenea.unimarket.datos.repositorio.PropuestaRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.SolicitudCompraRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** DENUNCIA-USR-H01: una prueba por criterio de aceptación. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/denuncia-service-test.db")
class DenunciaServiceTests {

    @Autowired
    DenunciaService denuncias;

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

    Integer anaId;
    Integer betoId;
    Integer carlaId;
    Integer tutorias;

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
        carlaId = perfiles.registrar("sub-carla", "carla@unal.edu.co", "Carla", "3201112233", List.of()).getUsuario().getId();
        tutorias = catalogo.categorias().stream().filter(c -> c.getNombre().equals("Tutorías"))
                .findFirst().orElseThrow().getId();
    }

    // Criterio 1: elegir entre servicios activos o cerrados de su historial
    @Test
    void elHistorialIncluyeSoloServiciosActivosOCerradosDondeParticipa() {
        Integer activa = activa(publicar("Cálculo I"));
        Integer cerrada = cerrada(publicar("Física"));
        solicitudes.crear(betoId, publicar("Álgebra"), null); // en negociación: no aparece

        assertThat(ids(denuncias.historialDenunciable(betoId))).containsExactlyInAnyOrder(activa, cerrada);
        assertThat(ids(denuncias.historialDenunciable(anaId))).contains(activa, cerrada).hasSize(2);
        assertThat(denuncias.historialDenunciable(carlaId)).isEmpty();
    }

    // Criterio 1: indicar el motivo
    @Test
    void elMotivoEsObligatorio() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        assertThatThrownBy(() -> denuncias.registrar(solicitudId, betoId, "   ", "Capturas", null, null))
                .isInstanceOf(DenunciaNoPermitidaException.class).hasMessageContaining("motivo");
        assertThat(denunciaRepository.count()).isZero();
    }

    // Criterio 2: sin evidencia no se confirma el envío
    @Test
    void sinEvidenciaNoSeRegistra() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        assertThatThrownBy(() -> denuncias.registrar(solicitudId, betoId, "No se presentó", null, null, null))
                .isInstanceOf(DenunciaNoPermitidaException.class).hasMessageContaining("evidencia");
        assertThatThrownBy(() -> denuncias.registrar(solicitudId, betoId, "No se presentó", "   ", new byte[0], null))
                .isInstanceOf(DenunciaNoPermitidaException.class).hasMessageContaining("evidencia");
        assertThat(denunciaRepository.count()).isZero();
    }

    // Criterio 2: basta una evidencia, en texto o en imagen
    @Test
    void bastaUnaEvidenciaEnTextoOEnImagen() {
        Integer primera = cerrada(publicar("Cálculo I"));
        Integer segunda = cerrada(publicar("Física"));

        Denuncia conTexto = denuncias.registrar(primera, betoId, "No se presentó", "Capturas del chat", null, null);
        Denuncia conImagen = denuncias.registrar(segunda, betoId, "No se presentó", null,
                new byte[] { 1, 2, 3 }, "image/png");

        assertThat(conTexto.getEvidenciaImagen()).isNull();
        assertThat(conImagen.getEvidenciaTexto()).isNull();
        assertThat(conImagen.getEvidenciaImagenTipo()).isEqualTo("image/png");
        assertThat(denunciaRepository.count()).isEqualTo(2);
    }

    @Test
    void laImagenDebeSerDeUnTipoPermitidoYNoPasarDe2MB() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        assertThatThrownBy(() -> denuncias.registrar(solicitudId, betoId, "No se presentó", null,
                new byte[] { 1 }, "application/pdf"))
                .isInstanceOf(DenunciaNoPermitidaException.class).hasMessageContaining("PNG");
        assertThatThrownBy(() -> denuncias.registrar(solicitudId, betoId, "No se presentó", null,
                new byte[DenunciaService.IMAGEN_MAXIMA_BYTES + 1], "image/png"))
                .isInstanceOf(DenunciaNoPermitidaException.class).hasMessageContaining("2 MB");
        assertThat(denunciaRepository.count()).isZero();
    }

    // Criterio 3: queda asociada al servicio y al perfil denunciado
    @Test
    void laDenunciaQuedaAsociadaAlServicioYAlPerfilDenunciado() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        Denuncia delCliente = denuncias.registrar(solicitudId, betoId, "No se presentó", "Capturas", null, null);
        assertThat(delCliente.getSolicitud().getId()).isEqualTo(solicitudId);
        assertThat(delCliente.getDenunciante().getId()).isEqualTo(betoId);
        assertThat(delCliente.getDenunciado().getId()).isEqualTo(anaId);
        assertThat(delCliente.getEstado()).isEqualTo(EstadoDenuncia.ACTIVA);

        Denuncia delOfertador = denuncias.registrar(solicitudId, anaId, "No pagó", "Mensajes", null, null);
        assertThat(delOfertador.getDenunciado().getId()).isEqualTo(betoId);
        assertThat(denunciaRepository.count()).isEqualTo(2);
    }

    // Criterio 3: el servicio debe existir entre ambas partes
    @Test
    void soloLosParticipantesPuedenDenunciar() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));

        assertThatThrownBy(() -> denuncias.registrar(solicitudId, carlaId, "Incumplió", "Texto", null, null))
                .isInstanceOf(DenunciaNoPermitidaException.class).hasMessageContaining("participantes");
        assertThat(denunciaRepository.count()).isZero();
    }

    @Test
    void soloSePuedeDenunciarUnServicioActivoOCerrado() {
        Integer enNegociacion = solicitudes.crear(betoId, publicar("Cálculo I"), null).getId();

        assertThatThrownBy(() -> denuncias.registrar(enNegociacion, betoId, "Incumplió", "Texto", null, null))
                .isInstanceOf(DenunciaNoPermitidaException.class).hasMessageContaining("activo o cerrado");
        assertThat(denunciaRepository.count()).isZero();
    }

    // Criterio 3: no ha sido denunciado antes por ese denunciante
    @Test
    void noSePuedeDenunciarDosVecesElMismoServicio() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));
        denuncias.registrar(solicitudId, betoId, "No se presentó", "Capturas", null, null);

        assertThatThrownBy(() -> denuncias.registrar(solicitudId, betoId, "Otra vez", "Más capturas", null, null))
                .isInstanceOf(DenunciaNoPermitidaException.class).hasMessageContaining("Ya denunciaste");
        assertThat(denunciaRepository.count()).isEqualTo(1);
        assertThat(denuncias.yaDenuncio(solicitudId, betoId)).isTrue();
        assertThat(denuncias.yaDenuncio(solicitudId, anaId)).isFalse();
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

    private SolicitudCompra solicitud(Integer id) {
        return solicitudRepository.findById(id).orElseThrow();
    }

    private List<Integer> ids(List<SolicitudCompra> lista) {
        return lista.stream().map(SolicitudCompra::getId).toList();
    }

        @Test
    void puedeDenunciarSoloUnServicioActivoOCerradoSinDenunciaPrevia() {
        Integer activa = activa(publicar("Cálculo I"));
        Integer enNegociacion = solicitudes.crear(betoId, publicar("Álgebra"), null).getId();

        assertThat(denuncias.puedeDenunciar(solicitud(enNegociacion), betoId)).isFalse();
        assertThat(denuncias.puedeDenunciar(solicitud(activa), betoId)).isTrue();

        denuncias.registrar(activa, betoId, "No se presentó", "Capturas", null, null);

        assertThat(denuncias.puedeDenunciar(solicitud(activa), betoId)).isFalse();
        assertThat(denuncias.puedeDenunciar(solicitud(activa), anaId)).isTrue();
    }

    @Test
    void soloElDenuncianteConsultaSuDenuncia() {
        Integer solicitudId = cerrada(publicar("Cálculo I"));
        Denuncia denuncia = denuncias.registrar(solicitudId, betoId, "No se presentó", "Capturas", null, null);

        assertThat(denuncias.deDenunciante(denuncia.getId(), betoId)).isPresent();
        assertThat(denuncias.deDenunciante(denuncia.getId(), anaId)).isEmpty();
    }
}
