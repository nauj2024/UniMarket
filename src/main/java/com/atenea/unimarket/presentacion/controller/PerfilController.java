package com.atenea.unimarket.presentacion.controller;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.atenea.unimarket.datos.modelo.DiaSemana;
import com.atenea.unimarket.datos.modelo.Perfil;
import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.negocio.CambioDisponibilidadRequiereConfirmacionException;
import com.atenea.unimarket.negocio.PerfilService;
import com.atenea.unimarket.negocio.PerfilYaExisteException;
import com.atenea.unimarket.negocio.ResenaService;
import com.atenea.unimarket.negocio.ServicioService;
import com.atenea.unimarket.negocio.UsuarioService;
import com.atenea.unimarket.presentacion.formulario.FranjaFormulario;
import com.atenea.unimarket.presentacion.formulario.PerfilFormulario;

@Controller
public class PerfilController {

    static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy, HH:mm", Locale.forLanguageTag("es-CO"));

    private final UsuarioService usuarios;
    private final PerfilService perfiles;
    private final ServicioService servicios;
    private final ResenaService resenas;

    public PerfilController(UsuarioService usuarios, PerfilService perfiles, ServicioService servicios,
            ResenaService resenas) {
        this.usuarios = usuarios;
        this.perfiles = perfiles;
        this.servicios = servicios;
        this.resenas = resenas;
    }

    @ModelAttribute("dias")
    DiaSemana[] dias() {
        return DiaSemana.values();
    }

    @GetMapping("/perfil")
    public String miPerfil(@AuthenticationPrincipal OidcUser oidc) {
        return "redirect:/perfiles/" + usuarioActual(oidc).getId();
    }

    @GetMapping("/perfil/nuevo")
    public String formularioNuevo(@AuthenticationPrincipal OidcUser oidc, Model model) {
        if (usuarios.estaRegistrado(oidc.getSubject())) {
            return "redirect:/perfil";
        }
        PerfilFormulario formulario = new PerfilFormulario();
        formulario.setNombre(oidc.getFullName());
        model.addAttribute("perfil", formulario);
        model.addAttribute("correo", oidc.getEmail());
        return "perfil/formulario";
    }

    /** Adds or removes a slot row without JavaScript; the form is re-rendered without validating. */
    @PostMapping(path = "/perfil/nuevo", params = {"accion"})
    public String editarFranjas(@AuthenticationPrincipal OidcUser oidc,
            @ModelAttribute("perfil") PerfilFormulario formulario, BindingResult erroresDeConversion,
            @RequestParam String accion, Model model) {
        if (usuarios.estaRegistrado(oidc.getSubject())) {
            return "redirect:/perfil";
        }
        model.addAttribute("correo", oidc.getEmail());
        FranjaFormulario.aplicarAccion(formulario.getFranjas(), accion);
        return "perfil/formulario";
    }

    @PostMapping("/perfil/nuevo")
    public String registrar(@AuthenticationPrincipal OidcUser oidc,
            @Validated(PerfilFormulario.Registro.class) @ModelAttribute("perfil") PerfilFormulario formulario,
            BindingResult errores, RedirectAttributes redireccion, Model model) {
        if (usuarios.estaRegistrado(oidc.getSubject())) {
            return "redirect:/perfil";
        }
        if (errores.hasErrors()) {
            model.addAttribute("correo", oidc.getEmail());
            return "perfil/formulario";
        }
        Perfil perfil;
        try {
            perfil = perfiles.registrar(oidc.getSubject(), oidc.getEmail(), formulario.getNombre(),
                    formulario.getTelefonoContacto(), formulario.horarios());
        } catch (PerfilYaExisteException yaExiste) {
            return "redirect:/perfil";
        }
        redireccion.addFlashAttribute("mensaje", "Tu perfil fue creado.");
        return "redirect:/perfiles/" + perfil.getUsuario().getId();
    }

    @GetMapping("/perfil/editar")
    public String formularioEditar(@AuthenticationPrincipal OidcUser oidc, Model model) {
        Usuario usuario = usuarioActual(oidc);
        Perfil perfil = perfiles.buscarPorUsuarioId(usuario.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("perfil", PerfilFormulario.desde(perfil));
        prepararModeloEdicion(model, usuario);
        return "perfil/formulario";
    }

    @PostMapping(path = "/perfil/editar", params = {"accion"})
    public String editarFranjasAlEditar(@AuthenticationPrincipal OidcUser oidc,
            @ModelAttribute("perfil") PerfilFormulario formulario, BindingResult erroresDeConversion,
            @RequestParam String accion, Model model) {
        Usuario usuario = usuarioActual(oidc);
        FranjaFormulario.aplicarAccion(formulario.getFranjas(), accion);
        prepararModeloEdicion(model, usuario);
        return "perfil/formulario";
    }

    @PostMapping("/perfil/editar")
    public String actualizar(@AuthenticationPrincipal OidcUser oidc,
            @Validated @ModelAttribute("perfil") PerfilFormulario formulario, BindingResult errores,
            @RequestParam(defaultValue = "false") boolean confirmarCambioDisponibilidad,
            RedirectAttributes redireccion, Model model) {
        Usuario usuario = usuarioActual(oidc);
        if (errores.hasErrors()) {
            prepararModeloEdicion(model, usuario);
            return "perfil/formulario";
        }
        try {
            perfiles.actualizar(usuario.getId(), formulario.getNombre(), formulario.getTelefonoContacto(),
                    formulario.horarios(), confirmarCambioDisponibilidad);
        } catch (CambioDisponibilidadRequiereConfirmacionException alerta) {
            prepararModeloEdicion(model, usuario);
            model.addAttribute("requiereConfirmacionDisponibilidad", true);
            return "perfil/formulario";
        }
        redireccion.addFlashAttribute("mensaje", "Tu perfil fue actualizado.");
        return "redirect:/perfiles/" + usuario.getId();
    }

    private void prepararModeloEdicion(Model model, Usuario usuario) {
        model.addAttribute("editando", true);
        model.addAttribute("correo", usuario.getCorreoInstitucional());
        model.addAttribute("tieneServiciosActivos", perfiles.tieneServiciosActivos(usuario.getId()));
    }

    @GetMapping("/perfiles/{usuarioId}")
    public String ver(@PathVariable Integer usuarioId, @AuthenticationPrincipal OidcUser oidc, Model model) {
        Perfil perfil = perfiles.buscarPorUsuarioId(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("perfil", perfil);
        model.addAttribute("servicios", servicios.disponiblesDeOfertador(usuarioId));
        model.addAttribute("formato", new ServicioController.FormatoPesos());
        model.addAttribute("propio", perfil.getUsuario().getId().equals(usuarioActual(oidc).getId()));
        ZonedDateTime actualizacion = perfil.getFechaActualizacion().atZone(ZONA);
        model.addAttribute("fechaActualizacionIso", actualizacion.toOffsetDateTime().toString());
        model.addAttribute("fechaActualizacionTexto", FECHA.format(actualizacion));
        // RESEÑA-USR-H01: reputación del perfil
        model.addAttribute("promedioCalificacion", resenas.promedioDe(usuarioId));
        model.addAttribute("resenas", resenas.resenasDe(usuarioId));
        // RESEÑA-USR-H03: marca "En revisión" por denuncia activa sobre la misma solicitud
        model.addAttribute("resenasEnRevision", resenas.enRevisionDe(usuarioId));
        model.addAttribute("fecha", new SolicitudCompraController.FormatoFecha());
        return "perfil/ver";
    }

    private Usuario usuarioActual(OidcUser oidc) {
        return usuarios.buscarPorGoogleSub(oidc.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
