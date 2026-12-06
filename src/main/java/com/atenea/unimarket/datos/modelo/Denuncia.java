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

/** DENUNCIA-USR-H01: denuncia de un incumplimiento de la contraparte sobre una solicitud activa o cerrada. */
@Entity
@Table(name = "denuncia")
public class Denuncia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "solicitud_id", nullable = false, updatable = false)
    private SolicitudCompra solicitud;

    @ManyToOne(optional = false)
    @JoinColumn(name = "denunciante_id", nullable = false, updatable = false)
    private Usuario denunciante;

    @ManyToOne(optional = false)
    @JoinColumn(name = "denunciado_id", nullable = false, updatable = false)
    private Usuario denunciado;

    @Column(nullable = false, length = 500)
    private String motivo;

    @Column(name = "evidencia_texto", length = 2000)
    private String evidenciaTexto;

    @Column(name = "evidencia_imagen")
    private byte[] evidenciaImagen;

    @Column(name = "evidencia_imagen_tipo", length = 50)
    private String evidenciaImagenTipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoDenuncia estado;

    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private Instant fechaRegistro;

    protected Denuncia() {
    }

    public Denuncia(SolicitudCompra solicitud, Usuario denunciante, Usuario denunciado, String motivo,
            String evidenciaTexto, byte[] evidenciaImagen, String evidenciaImagenTipo, Instant ahora) {
        this.solicitud = solicitud;
        this.denunciante = denunciante;
        this.denunciado = denunciado;
        this.motivo = motivo;
        this.evidenciaTexto = evidenciaTexto;
        this.evidenciaImagen = evidenciaImagen;
        this.evidenciaImagenTipo = evidenciaImagenTipo;
        this.estado = EstadoDenuncia.ACTIVA;
        this.fechaRegistro = ahora;
    }

    public Integer getId() { return id; }
    public SolicitudCompra getSolicitud() { return solicitud; }
    public Usuario getDenunciante() { return denunciante; }
    public Usuario getDenunciado() { return denunciado; }
    public String getMotivo() { return motivo; }
    public String getEvidenciaTexto() { return evidenciaTexto; }
    public byte[] getEvidenciaImagen() { return evidenciaImagen; }
    public String getEvidenciaImagenTipo() { return evidenciaImagenTipo; }
    public EstadoDenuncia getEstado() { return estado; }
    public Instant getFechaRegistro() { return fechaRegistro; }
}
