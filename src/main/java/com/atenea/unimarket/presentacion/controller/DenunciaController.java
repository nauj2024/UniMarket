package com.atenea.unimarket.presentacion.controller;

import java.io.IOException;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;

import com.atenea.unimarket.datos.modelo.SolicitudCompra;
import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.negocio.DenunciaNoPermitidaException;
import com.atenea.unimarket.negocio.DenunciaService;
import com.atenea.unimarket.negocio.UsuarioService;
import com.atenea.unimarket.presentacion.formulario.DenunciaFormulario;
import com.atenea.unimarket.datos.modelo.Denuncia;
import com.atenea.unimarket.datos.repositorio.DenunciaResumen;

/**
 * DENUNCIA-USR-H01: denunciar un incumplimiento de la contraparte con evidencia.
 * DENUNCIA-USR-H02: avisar en el formulario cuando la denuncia es ajena, duplicada o sobre un servicio inexistente.
 */
@Controller
public class DenunciaController {

    private final DenunciaService denuncias;
    private final UsuarioService usuarios;

    public DenunciaController(DenunciaService denuncias, UsuarioService usuarios) {
        this.denuncias = denuncias;
        this.usuarios = usuarios;
    }

    @GetMapping("/denuncias")
    public String lista(@AuthenticationPrincipal OidcUser oidc, Model model) {
        Usuario usuario = usuarioActual(oidc);
        model.addAttribute("denuncias", denuncias.denunciasDe(usuario.getId()));
        model.addAttribute("fecha", new SolicitudCompraController.FormatoFecha());
        return "denuncia/lista";
    }

    @GetMapping("/denuncias/nueva")
    public String nueva(@AuthenticationPrincipal OidcUser oidc,
            @RequestParam(required = false) Integer solicitud, Model model) {
        Usuario usuario = usuarioActual(oidc);
        DenunciaFormulario formulario = new DenunciaFormulario();
        String aviso = null;
        if (solicitud != null) {
            // DENUNCIA-USR-H02: un servicio ajeno, ya denunciado o inexistente no se preselecciona; se avisa de una vez.
            aviso = denuncias.motivoDeRechazo(solicitud, usuario.getId()).orElse(null);
            if (aviso == null) {
                formulario.setSolicitudId(solicitud);
            }
        }
        return mostrarFormulario(model, usuario, formulario, aviso);
    }

    /**
     * INICIO-USR-H01: detalle mínimo para el denunciante y el denunciado. No muestra la evidencia; quien
     * denunció la sigue viendo en "Mis denuncias".
     */
    @GetMapping("/denuncias/{id}")
    public String detalle(@AuthenticationPrincipal OidcUser oidc, @PathVariable Integer id, Model model) {
        Usuario usuario = usuarioActual(oidc);
        DenunciaResumen denuncia = denuncias.resumenParaParte(id, usuario.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("denuncia", denuncia);
        model.addAttribute("presentada", denuncia.presentadaPor(usuario.getId()));
        model.addAttribute("fecha", new SolicitudCompraController.FormatoFecha());
        return "denuncia/detalle";
    }

    /** La imagen de evidencia solo la ve quien presentó la denuncia. */
    @GetMapping("/denuncias/{id}/imagen")
    public ResponseEntity<byte[]> imagen(@AuthenticationPrincipal OidcUser oidc, @PathVariable Integer id) {
        Denuncia denuncia = denuncias.deDenunciante(id, usuarioActual(oidc).getId())
                .filter(d -> d.getEvidenciaImagen() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(denuncia.getEvidenciaImagenTipo()))
                .header("X-Content-Type-Options", "nosniff")
                .body(denuncia.getEvidenciaImagen());
    }

    @PostMapping("/denuncias")
    public String registrar(@AuthenticationPrincipal OidcUser oidc,
            @ModelAttribute("denuncia") DenunciaFormulario formulario, Model model,
            RedirectAttributes redireccion) {
        Usuario usuario = usuarioActual(oidc);
        try {
            if (formulario.getSolicitudId() == null) {
                throw new DenunciaNoPermitidaException("Selecciona el servicio que quieres denunciar.");
            }
            MultipartFile imagen = formulario.getImagen();
            boolean hayImagen = imagen != null && !imagen.isEmpty();
            denuncias.registrar(formulario.getSolicitudId(), usuario.getId(), formulario.getMotivo(),
                    formulario.getEvidenciaTexto(), hayImagen ? imagen.getBytes() : null,
                    hayImagen ? imagen.getContentType() : null);
            redireccion.addFlashAttribute("mensaje",
                    "Tu denuncia quedó registrada. Quedó asociada al servicio y al perfil denunciado.");
            return "redirect:/denuncias";
        } catch (DenunciaNoPermitidaException noPermitida) {
            return mostrarFormulario(model, usuario, formulario, noPermitida.getMessage());
        } catch (DataIntegrityViolationException duplicada) {
            // Dos envíos casi simultáneos: el UNIQUE (solicitud_id, denunciante_id) deja solo el primero.
            return mostrarFormulario(model, usuario, formulario, "Ya denunciaste este servicio.");
        } catch (IOException ilegible) {
            return mostrarFormulario(model, usuario, formulario, "No se pudo leer la imagen. Intenta con otra.");
        }
    }

    private String mostrarFormulario(Model model, Usuario usuario, DenunciaFormulario formulario, String aviso) {
        List<SolicitudCompra> opciones = denuncias.historialDenunciable(usuario.getId()).stream()
                .filter(s -> !denuncias.yaDenuncio(s.getId(), usuario.getId()))
                .toList();
        model.addAttribute("denuncia", formulario);
        model.addAttribute("opciones", opciones);
        model.addAttribute("usuarioId", usuario.getId());
        if (aviso != null) {
            model.addAttribute("aviso", aviso);
        }
        return "denuncia/nueva";
    }

    private Usuario usuarioActual(OidcUser oidc) {
        return usuarios.buscarPorGoogleSub(oidc.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}