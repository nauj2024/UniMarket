package com.atenea.unimarket.negocio;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataAccessException;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import jakarta.persistence.criteria.Join;

import com.atenea.unimarket.datos.modelo.Categoria;
import com.atenea.unimarket.datos.modelo.EstadoServicio;
import com.atenea.unimarket.datos.modelo.FranjaHorario;
import com.atenea.unimarket.datos.modelo.Servicio;
import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.datos.repositorio.CategoriaRepository;
import com.atenea.unimarket.datos.repositorio.ServicioRepository;
import com.atenea.unimarket.datos.repositorio.UsuarioRepository;

@Service
public class ServicioService {

    private final ServicioRepository servicios;
    private final UsuarioRepository usuarios;
    private final CategoriaRepository categorias;
    private final NegociacionesEnCurso negociaciones;
    private final Clock reloj;
    private final TransactionTemplate transaccion;

    public ServicioService(ServicioRepository servicios, UsuarioRepository usuarios,
            CategoriaRepository categorias, NegociacionesEnCurso negociaciones, Clock reloj,
            PlatformTransactionManager transacciones) {
        this.servicios = servicios;
        this.usuarios = usuarios;
        this.categorias = categorias;
        this.negociaciones = negociaciones;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /** Publishes a service with no submission key, so it never matches an earlier publication. */
    public Servicio publicar(Integer ofertadorId, DatosServicio datos) {
        return publicar(ofertadorId, datos, null);
    }

    /**
     * Publishes a service for the offerer, available right away. Every registered user can
     * publish: Google login is the institutional verification (CU-03) and registration always
     * creates the profile.
     * <p>
     * {@code clave} identifies one opened publish form. Replaying its submission, including an
     * overlapping retry, returns the service it already created instead of publishing a copy.
     * A failed attempt saves nothing, so retrying it publishes normally. Separately opened forms
     * have different keys and may publish identical services (CU-02).
     * <p>
     * As in {@link PerfilService#registrar}, the transaction writes before it reads anything, so
     * on SQLite a concurrent replay waits for the lock and then fails on the unique key instead of
     * failing with SQLITE_BUSY. Any failed insert is explained by fresh reads outside the
     * rolled-back transaction: the earlier publication, a missing category or a missing offerer.
     */
    public Servicio publicar(Integer ofertadorId, DatosServicio datos, UUID clave) {
        if (datos.categoriaId() == null) {
            throw new CategoriaNoEncontradaException();
        }
        String titulo = obligatorio(datos.titulo(), "título");
        String descripcion = obligatorio(datos.descripcion(), "descripción");
        int tarifa = requerirNumero(datos.tarifaPorHora(), "tarifa por hora");
        int intensidad = requerirNumero(datos.intensidadHoraria(), "intensidad horaria");
        List<FranjaHorario> horarios = datos.horarios() == null ? List.of() : datos.horarios();
        Instant ahora = Instant.now(reloj);
        try {
            return transaccion.execute(estado -> servicios.saveAndFlush(new Servicio(
                    usuarios.getReferenceById(ofertadorId), categorias.getReferenceById(datos.categoriaId()),
                    titulo, descripcion, tarifa, intensidad,
                    opcional(datos.experiencia()), opcional(datos.especialidad()), horarios, ahora, clave)));
        } catch (DataAccessException fallo) {
            if (clave != null) {
                Optional<Servicio> publicado = servicios.findByOfertadorIdAndClavePublicacion(ofertadorId, clave.toString());
                if (publicado.isPresent()) {
                    return publicado.get();
                }
            }
            if (!categorias.existsById(datos.categoriaId())) {
                throw new CategoriaNoEncontradaException();
            }
            if (!usuarios.existsById(ofertadorId)) {
                throw new IllegalArgumentException("El ofertador no existe.");
            }
            throw fallo;
        }
    }

    /**
     * Edits a service of the offerer. Only its owner may edit it. While the service has
     * negotiations in progress the rate and weekly hours stay fixed; everything else can change.
     * {@code versionVista} is the version the offerer's form was loaded with; if the service was
     * saved since, or another save commits first, nothing is written.
     */
    @Transactional
    public Servicio editar(Integer servicioId, Integer ofertadorId, Integer versionVista, DatosServicio datos) {
        Servicio servicio = servicios.findById(servicioId).orElseThrow(ServicioNoEncontradoException::new);
        if (!servicio.getOfertador().getId().equals(ofertadorId)) {
            throw new EdicionNoPermitidaException();
        }
        if (!servicio.getVersion().equals(versionVista)) {
            throw new ServicioDesactualizadoException();
        }
        Categoria categoria = Optional.ofNullable(datos.categoriaId())
                .flatMap(categorias::findById)
                .orElseThrow(CategoriaNoEncontradaException::new);
        int tarifa = requerirNumero(datos.tarifaPorHora(), "tarifa por hora");
        int intensidad = requerirNumero(datos.intensidadHoraria(), "intensidad horaria");
        if (servicio.cambiaCondiciones(tarifa, intensidad) && negociaciones.hayParaServicio(servicioId)) {
            throw new CondicionesBloqueadasException();
        }
        servicio.actualizar(categoria,
                obligatorio(datos.titulo(), "título"),
                obligatorio(datos.descripcion(), "descripción"),
                tarifa, intensidad,
                opcional(datos.experiencia()),
                opcional(datos.especialidad()),
                datos.horarios() == null ? List.of() : datos.horarios());
        try {
            return servicios.saveAndFlush(servicio);
        } catch (OptimisticLockingFailureException otroGuardado) {
            // Another save of this service committed between loading and writing it.
            throw new ServicioDesactualizadoException();
        }
    }

    /** Whether the rate and weekly hours of the service are locked by negotiations in progress. */
    @Transactional(readOnly = true)
    public boolean condicionesBloqueadas(Integer servicioId) {
        return negociaciones.hayParaServicio(servicioId);
    }

    @Transactional(readOnly = true)
    public Optional<Servicio> buscarPorId(Integer id) {
        return servicios.findById(id);
    }

    @Transactional(readOnly = true)
    public List<Servicio> disponiblesEnCategoria(Integer categoriaId) {
        return servicios.findByCategoriaIdAndEstadoOrderByFechaPublicacionAsc(categoriaId, EstadoServicio.DISPONIBLE);
    }

    @Transactional(readOnly = true)
    public List<Servicio> disponiblesDeOfertador(Integer ofertadorId) {
        return servicios.findByOfertadorIdAndEstadoOrderByFechaPublicacionAsc(ofertadorId, EstadoServicio.DISPONIBLE);
    }

    @Transactional(readOnly = true)
    public List<Categoria> categorias() {
        return categorias.findAllByOrderByNombreAsc();
    }

    @Transactional(readOnly = true)
    public Optional<Categoria> buscarCategoria(Integer id) {
        return categorias.findById(id);
    }
    @Transactional(readOnly = true)
    public Page<Servicio> buscarDisponibles(List<Integer> categoriaIds, String texto, OrdenServicio orden, int pagina) {
        return servicios.findAll(criteriosDisponibles(categoriaIds, texto),
                PageRequest.of(pagina, 20, orden.getSort().and(Sort.by("id"))));
    }

    private Specification<Servicio> criteriosDisponibles(List<Integer> categoriaIds, String texto) {
        Specification<Servicio> criterios = (servicio, consulta, cb) ->
                cb.equal(servicio.get("estado"), EstadoServicio.DISPONIBLE);
        if (categoriaIds != null && !categoriaIds.isEmpty()) {
            criterios = criterios.and((servicio, consulta, cb) ->
                    servicio.get("categoria").get("id").in(categoriaIds));
        }
        String limpio = opcional(texto);
        if (limpio != null) {
            String patron = "%" + escaparLike(limpio) + "%";
            criterios = criterios.and((servicio, consulta, cb) -> {
                Join<Servicio, Usuario> ofertador = servicio.join("ofertador");
                return cb.or(
                        cb.like(cb.lower(servicio.<String>get("titulo")), cb.lower(cb.literal(patron)), '\\'),
                        cb.like(cb.lower(servicio.<String>get("descripcion")), cb.lower(cb.literal(patron)), '\\'),
                        cb.like(cb.lower(servicio.<String>get("especialidad")), cb.lower(cb.literal(patron)), '\\'),
                        cb.like(cb.lower(servicio.<String>get("experiencia")), cb.lower(cb.literal(patron)), '\\'),
                        cb.like(cb.lower(ofertador.<String>get("nombre")), cb.lower(cb.literal(patron)), '\\'));
            });
        }
        return criterios;
    }

    /** Los caracteres comodín del usuario se buscan literalmente. */
    private static String escaparLike(String valor) {
        return valor.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String obligatorio(String valor, String campo) {
        String limpio = opcional(valor);
        if (limpio == null) {
            throw new IllegalArgumentException("Falta " + campo + ".");
        }
        return limpio;
    }

    private static int requerirNumero(Integer valor, String campo) {
        if (valor == null) {
            throw new IllegalArgumentException("Falta " + campo + ".");
        }
        return valor;
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }
}
