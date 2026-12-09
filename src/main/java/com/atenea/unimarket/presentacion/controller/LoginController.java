package com.atenea.unimarket.presentacion.controller;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import jakarta.servlet.http.HttpServletRequest;

import com.atenea.unimarket.datos.modelo.Usuario;
import com.atenea.unimarket.negocio.DenunciaService;
import com.atenea.unimarket.negocio.ResenaService;
import com.atenea.unimarket.negocio.ServicioService;
import com.atenea.unimarket.negocio.SolicitudCompraService;
import com.atenea.unimarket.negocio.UsuarioService;

@Controller
public class LoginController {

    private final ObjectProvider<ClientRegistrationRepository> registrations;
    private final UsuarioService usuarios;
    private final SolicitudCompraService solicitudes;
    private final ServicioService servicios;
    private final ResenaService resenas;
    private final DenunciaService denuncias;

    public LoginController(ObjectProvider<ClientRegistrationRepository> registrations, UsuarioService usuarios,
            SolicitudCompraService solicitudes, ServicioService servicios, ResenaService resenas,
            DenunciaService denuncias) {
        this.registrations = registrations;
        this.usuarios = usuarios;
        this.solicitudes = solicitudes;
        this.servicios = servicios;
        this.resenas = resenas;
        this.denuncias = denuncias;
    }

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("googleConfigured", registrations.getIfAvailable() != null);
        return "login";
    }

    @GetMapping("/")
    public String inicio(@AuthenticationPrincipal OidcUser user, HttpServletRequest request, Model model) {
        // PerfilObligatorioInterceptor guarantees a registered user here.
        Usuario usuario = usuarios.buscarPorGoogleSub(user.getSubject()).orElseThrow();
        model.addAttribute("usuario", usuario);
        // INICIO-USR-H01: procesos en curso del usuario
        model.addAttribute("solicitudesEnCurso", solicitudes.enCursoDe(usuario.getId()));
        model.addAttribute("serviciosVigentes", servicios.vigentesDeOfertador(usuario.getId()));
        // Spring atiende HEAD con este mismo método, pero no envía la página: no se marcan como vistas.
        boolean sinCuerpo = HttpMethod.HEAD.matches(request.getMethod());
        model.addAttribute("resenasNuevas", sinCuerpo
                ? resenas.pendientesDe(usuario.getId())
                : resenas.nuevasPara(usuario.getId()));
        model.addAttribute("denunciasPresentadas", denuncias.activasPresentadasPor(usuario.getId()));
        model.addAttribute("denunciasRecibidas", denuncias.activasRecibidasPor(usuario.getId()));
        model.addAttribute("formato", new ServicioController.FormatoPesos());
        model.addAttribute("fecha", new SolicitudCompraController.FormatoFecha());
        return "inicio";
    }
}
