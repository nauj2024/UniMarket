package com.atenea.unimarket.presentacion.formulario;

import com.atenea.unimarket.datos.modelo.Resena;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Lo que envía quien reseña: calificación obligatoria y comentario opcional. */
public class ResenaFormulario {

    @NotNull(message = "Selecciona una calificación.")
    @Min(value = 1, message = "La calificación debe estar entre 1 y 5.")
    @Max(value = 5, message = "La calificación debe estar entre 1 y 5.")
    private Integer calificacion;

    @Size(max = 1000, message = "El comentario no puede superar los 1000 caracteres.")
    private String comentario;

    public static ResenaFormulario desde(Resena resena) {
        ResenaFormulario formulario = new ResenaFormulario();
        formulario.setCalificacion(resena.getCalificacion());
        formulario.setComentario(resena.getComentario());
        return formulario;
    }

    public Integer getCalificacion() {
        return calificacion;
    }

    public void setCalificacion(Integer calificacion) {
        this.calificacion = calificacion;
    }

    public String getComentario() {
        return comentario;
    }

    public void setComentario(String comentario) {
        this.comentario = comentario;
    }
}
