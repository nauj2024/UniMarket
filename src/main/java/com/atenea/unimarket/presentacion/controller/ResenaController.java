package com.atenea.unimarket.presentacion.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.negocio.ResenaNoPermitidaException;
import com.atenea.unimarket.negocio.ResenaService;
import com.atenea.unimarket.negocio.SolicitudNoEncontradaException;
import com.atenea.unimarket.negocio.UsuarioService;
import com.atenea.unimarket.presentacion.formulario.ResenaFormulario;

/** RESEÑA-USR-H01 y H02: publicar o editar una reseña desde el detalle de una solicitud cerrada. */
@Controller
public class ResenaController {

    private final ResenaService resenas;
    private final UsuarioService usuarios;

    public ResenaController(ResenaService resenas, UsuarioService usuarios) {
        this.resenas = resenas;
        this.usuarios = usuarios;
    }

    @PostMapping("/solicitudes/{id}/resena")
    public String publicar(@AuthenticationPrincipal OidcUser oidc, @PathVariable Integer id,
            @Validated @ModelAttribute("resena") ResenaFormulario formulario, BindingResult errores,
            RedirectAttributes redireccion) {
        if (errores.hasErrors()) {
            redireccion.addFlashAttribute("aviso", errores.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/solicitudes/" + id;
        }
        Usuario usuario = usuarioActual(oidc);
        try {
            resenas.publicar(id, usuario.getId(), formulario.getCalificacion(), formulario.getComentario());
            redireccion.addFlashAttribute("mensaje", "Tu reseña fue publicada en el perfil de tu contraparte.");
        } catch (SolicitudNoEncontradaException noExiste) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (ResenaNoPermitidaException noPermitida) {
            redireccion.addFlashAttribute("aviso", noPermitida.getMessage());
            ofrecerEdicionSiYaReseno(redireccion, id, usuario);
        } catch (DataIntegrityViolationException duplicada) {
            // Dos envíos casi simultáneos: el UNIQUE (solicitud_id, autor_id) deja solo el primero.
            redireccion.addFlashAttribute("aviso", "Ya publicaste una reseña para este servicio. Puedes editarla abajo.");
            ofrecerEdicionSiYaReseno(redireccion, id, usuario);
        }
        return "redirect:/solicitudes/" + id;
    }

    @PostMapping("/solicitudes/{id}/resena/editar")
    public String editar(@AuthenticationPrincipal OidcUser oidc, @PathVariable Integer id,
            @Validated @ModelAttribute("resena") ResenaFormulario formulario, BindingResult errores,
            RedirectAttributes redireccion) {
        if (errores.hasErrors()) {
            redireccion.addFlashAttribute("aviso", errores.getAllErrors().get(0).getDefaultMessage());
            redireccion.addFlashAttribute("editandoResena", true);
            // Conserva lo escrito: el detalle usa este formulario en lugar de recargar la reseña guardada.
            redireccion.addFlashAttribute("resenaFormulario", formulario);
            return "redirect:/solicitudes/" + id;
        }
        Usuario usuario = usuarioActual(oidc);
        try {
            resenas.editar(id, usuario.getId(), formulario.getCalificacion(), formulario.getComentario());
            redireccion.addFlashAttribute("mensaje", "Tu reseña fue actualizada.");
        } catch (SolicitudNoEncontradaException noExiste) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (ResenaNoPermitidaException noPermitida) {
            redireccion.addFlashAttribute("aviso", noPermitida.getMessage());
        }
        return "redirect:/solicitudes/" + id;
    }

    /** Si el autor ya tiene reseña, la vista abre el panel de edición. */
    private void ofrecerEdicionSiYaReseno(RedirectAttributes redireccion, Integer solicitudId, Usuario usuario) {
        if (resenas.yaReseno(solicitudId, usuario.getId())) {
            redireccion.addFlashAttribute("editandoResena", true);
        }
    }

    private Usuario usuarioActual(OidcUser oidc) {
        return usuarios.buscarPorGoogleSub(oidc.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
