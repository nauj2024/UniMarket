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

/** Un servicio guardado por un usuario para consultarlo después. */
@Entity
@Table(name = "servicio_guardado")
public class ServicioGuardado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    @ManyToOne(optional = false)
    @JoinColumn(name = "servicio_id", nullable = false, updatable = false)
    private Servicio servicio;

    @Column(name = "fecha_guardado", nullable = false, updatable = false)
    private Instant fechaGuardado;

    protected ServicioGuardado() {
    }

    public ServicioGuardado(Usuario usuario, Servicio servicio, Instant fechaGuardado) {
        this.usuario = usuario;
        this.servicio = servicio;
        this.fechaGuardado = fechaGuardado;
    }

    public Integer getId() {
        return id;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public Servicio getServicio() {
        return servicio;
    }

    public Instant getFechaGuardado() {
        return fechaGuardado;
    }
}
