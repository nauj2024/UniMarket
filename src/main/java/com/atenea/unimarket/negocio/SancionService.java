package com.atenea.unimarket.negocio;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.atenea.unimarket.datos.modelo.Denuncia;
import com.atenea.unimarket.datos.modelo.Sancion;
import com.atenea.unimarket.datos.modelo.TipoNotificacion;
import com.atenea.unimarket.datos.modelo.TipoSancion;
import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.datos.repositorio.DenunciaRepository;
import com.atenea.unimarket.datos.repositorio.SancionRepository;

/** DENUNCIA-USR-H03: aplica la sanción predefinida cuando un usuario acumula denuncias válidas. */
@Service
public class SancionService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-CO"))
            .withZone(ZoneId.of("America/Bogota"));

    private final SancionRepository sanciones;
    private final DenunciaRepository denuncias;
    private final Notificador notificador;
    private final Clock reloj;
    private final int umbral;
    private final int diasSuspension;

    public SancionService(SancionRepository sanciones, DenunciaRepository denuncias, Notificador notificador,
            Clock reloj, @Value("${unimarket.sanciones.umbral-denuncias:3}") int umbral,
            @Value("${unimarket.sanciones.dias-suspension:30}") int diasSuspension) {
        this.sanciones = sanciones;
        this.denuncias = denuncias;
        this.notificador = notificador;
        this.reloj = reloj;
        this.umbral = umbral;
        this.diasSuspension = diasSuspension;
    }

    /**
     * Evalúa el umbral después de registrar una denuncia. Cuenta los servicios distintos con denuncias válidas
     * contra el denunciado desde su última sanción. Si no llega al umbral no hace nada: la denuncia queda en el
     * historial y cuenta para la próxima evaluación. Si lo alcanza, lo suspende y le avisa.
     */
    @Transactional
    public Optional<Sancion> evaluarSancion(Denuncia denuncia) {
        Usuario denunciado = denuncia.getDenunciado();
        Instant desde = sanciones.findTopByUsuarioIdOrderByFechaAplicacionDesc(denunciado.getId())
                .map(Sancion::getFechaAplicacion)
                .orElse(Instant.EPOCH);
        long contadas = denuncias.contarServiciosDenunciados(denunciado.getId(), desde);
        if (contadas < umbral) {
            return Optional.empty();
        }
        Instant ahora = Instant.now(reloj);
        Sancion sancion = sanciones.save(new Sancion(denunciado, TipoSancion.SUSPENSION_PUBLICACIONES, ahora,
                ahora.plus(Duration.ofDays(diasSuspension)), (int) contadas));
        notificador.notificar(denunciado, denuncia.getSolicitud(), TipoNotificacion.SANCION_APLICADA,
                "Tus publicaciones quedaron suspendidas hasta el " + FECHA.format(sancion.getFechaFin())
                        + " porque acumulaste denuncias válidas en " + contadas + " servicios distintos.");
        return Optional.of(sancion);
    }

    /** La suspensión de publicaciones que el usuario tiene vigente hoy, si la tiene. */
    @Transactional(readOnly = true)
    public Optional<Sancion> suspensionVigente(Integer usuarioId) {
        Instant ahora = Instant.now(reloj);
        return sanciones.findTopByUsuarioIdOrderByFechaAplicacionDesc(usuarioId)
                .filter(sancion -> sancion.getFechaFin().isAfter(ahora));
    }
}