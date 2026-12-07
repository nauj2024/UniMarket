package com.atenea.unimarket.datos.modelo;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Sanción aplicada automáticamente a un usuario al acumular denuncias válidas (DENUNCIA-USR-H03). */
@Entity
@Table(name = "sancion")
public class Sancion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 30)
    private TipoSancion tipo;

    @Column(name = "fecha_aplicacion", nullable = false, updatable = false)
    private Instant fechaAplicacion;

    @Column(name = "fecha_fin", nullable = false, updatable = false)
    private Instant fechaFin;

    @Column(name = "denuncias_contadas", nullable = false, updatable = false)
    private int denunciasContadas;

    protected Sancion() {
    }

    public Sancion(Usuario usuario, TipoSancion tipo, Instant fechaAplicacion, Instant fechaFin,
            int denunciasContadas) {
        this.usuario = usuario;
        this.tipo = tipo;
        this.fechaAplicacion = fechaAplicacion;
        this.fechaFin = fechaFin;
        this.denunciasContadas = denunciasContadas;
    }

    public Integer getId() {
        return id;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public TipoSancion getTipo() {
        return tipo;
    }

    public Instant getFechaAplicacion() {
        return fechaAplicacion;
    }

    public Instant getFechaFin() {
        return fechaFin;
    }

    public int getDenunciasContadas() {
        return denunciasContadas;
    }
}