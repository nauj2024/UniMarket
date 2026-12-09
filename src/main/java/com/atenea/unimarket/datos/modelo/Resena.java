package com.atenea.unimarket.datos.modelo;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** RESEÑA-USR-H01: calificación que un participante deja a su contraparte sobre una solicitud cerrada. */
@Entity
@Table(name = "resena")
public class Resena {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "solicitud_id", nullable = false, updatable = false)
    private SolicitudCompra solicitud;

    @ManyToOne(optional = false)
    @JoinColumn(name = "autor_id", nullable = false, updatable = false)
    private Usuario autor;

    @ManyToOne(optional = false)
    @JoinColumn(name = "resenado_id", nullable = false, updatable = false)
    private Usuario resenado;

    /** De 1 a 5. */
    @Column(nullable = false)
    private Integer calificacion;

    @Column(length = 1000)
    private String comentario;

    @Column(name = "fecha_publicacion", nullable = false, updatable = false)
    private Instant fechaPublicacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private Instant fechaActualizacion;

    /** Cuándo el reseñado la vio en su inicio; {@code null} mientras sea nueva para él. */
    @Column(name = "fecha_vista")
    private Instant fechaVista;

    protected Resena() {
    }

    public Resena(SolicitudCompra solicitud, Usuario autor, Usuario resenado, Integer calificacion,
            String comentario, Instant ahora) {
        this.solicitud = solicitud;
        this.autor = autor;
        this.resenado = resenado;
        this.calificacion = calificacion;
        this.comentario = comentario;
        this.fechaPublicacion = ahora;
        this.fechaActualizacion = ahora;
    }

    public Integer getId() {
        return id;
    }

    public SolicitudCompra getSolicitud() {
        return solicitud;
    }

    public Usuario getAutor() {
        return autor;
    }

    public Usuario getResenado() {
        return resenado;
    }

    public Integer getCalificacion() {
        return calificacion;
    }

    public String getComentario() {
        return comentario;
    }

    public Instant getFechaPublicacion() {
        return fechaPublicacion;
    }

    public Instant getFechaActualizacion() {
        return fechaActualizacion;
    }

    public void actualizar(Integer calificacion, String comentario, Instant ahora) {
        this.calificacion = calificacion;
        this.comentario = comentario;
        this.fechaActualizacion = ahora;
    }

    public Instant getFechaVista() {
        return fechaVista;
    }

    /** INICIO-USR-H01: el reseñado ya la vio; deja de ser nueva. */
    public void marcarVista(Instant ahora) {
        if (this.fechaVista == null) {
            this.fechaVista = ahora;
        }
    }
}
