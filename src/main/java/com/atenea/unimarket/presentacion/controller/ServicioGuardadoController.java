package com.atenea.unimarket.presentacion.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.negocio.ServicioGuardadoNoPermitidoException;
import com.atenea.unimarket.negocio.ServicioGuardadoService;
import com.atenea.unimarket.negocio.ServicioNoDisponibleException;
import com.atenea.unimarket.negocio.ServicioNoEncontradoException;
import com.atenea.unimarket.negocio.UsuarioService;

@Controller
public class ServicioGuardadoController {

    private final ServicioGuardadoService guardados;
    private final UsuarioService usuarios;

    public ServicioGuardadoController(ServicioGuardadoService guardados, UsuarioService usuarios) {
        this.guardados = guardados;
        this.usuarios = usuarios;
    }

    @PostMapping("/servicios/{id}/guardar")
    public String guardar(@AuthenticationPrincipal OidcUser oidc, @PathVariable Integer id,
            RedirectAttributes redireccion) {
        Usuario usuario = usuarioActual(oidc);
        try {
            guardados.guardar(usuario.getId(), id);
            redireccion.addFlashAttribute("mensaje", "Servicio guardado en tu colección");
            return "redirect:/servicios/" + id;
        } catch (ServicioGuardadoNoPermitidoException noPermitido) {
            redireccion.addFlashAttribute("error", noPermitido.getMessage());
            return "redirect:/servicios/" + id;
        } catch (ServicioNoEncontradoException noExiste) {
            redireccion.addFlashAttribute("error", noExiste.getMessage());
            return "redirect:/servicios";
        } catch (ServicioNoDisponibleException noDisponible) {
            redireccion.addFlashAttribute("error", noDisponible.getMessage());
            return "redirect:/servicios";
        }
    }

    @GetMapping("/guardados")
    public String listar(@AuthenticationPrincipal OidcUser oidc, Model model) {
        Usuario usuario = usuarioActual(oidc);
        model.addAttribute("guardados", guardados.listar(usuario.getId()));
        model.addAttribute("formato", new ServicioController.FormatoPesos());
        return "servicio/guardados";
    }

    private Usuario usuarioActual(OidcUser oidc) {
        return usuarios.buscarPorGoogleSub(oidc.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
