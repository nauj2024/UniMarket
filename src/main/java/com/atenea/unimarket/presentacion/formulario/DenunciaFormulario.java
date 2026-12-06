package com.atenea.unimarket.presentacion.formulario;

import org.springframework.web.multipart.MultipartFile;

/** Lo que envía quien denuncia: servicio, motivo y evidencia en texto y/o imagen. */
public class DenunciaFormulario {

    private Integer solicitudId;
    private String motivo;
    private String evidenciaTexto;
    private MultipartFile imagen;

    public DenunciaFormulario() {
    }

    public Integer getSolicitudId() { return solicitudId; }
    public void setSolicitudId(Integer solicitudId) { this.solicitudId = solicitudId; }

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }

    public String getEvidenciaTexto() { return evidenciaTexto; }
    public void setEvidenciaTexto(String evidenciaTexto) { this.evidenciaTexto = evidenciaTexto; }

    public MultipartFile getImagen() { return imagen; }
    public void setImagen(MultipartFile imagen) { this.imagen = imagen; }
}
