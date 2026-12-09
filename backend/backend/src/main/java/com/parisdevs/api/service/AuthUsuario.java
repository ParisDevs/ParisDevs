package com.parisdevs.api.service;

import com.parisdevs.api.entity.Usuario;
import com.parisdevs.api.enums.Cargo;
import com.parisdevs.api.exception.AcessoNegadoException;
import com.parisdevs.api.exception.TokenAusenteException;
import com.parisdevs.api.exception.TokenInvalidoException;
import com.parisdevs.api.exception.UsuarioNaoEncontradoException;
import com.parisdevs.api.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.EnumSet;
import java.util.Set;

@Service
public class AuthUsuario {

    private static final String BEARER = "Bearer ";

    private final JwtService jwtService;
    private final UsuarioRepository usuarios;

    public AuthUsuario(JwtService jwtService, UsuarioRepository usuarios) {
        this.jwtService = jwtService;
        this.usuarios = usuarios;
    }

    public Usuario obrigatorio() {
        String header = authorization();
        if (header == null || header.isBlank()) {
            throw new TokenAusenteException();
        }
        if (!header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            throw new TokenInvalidoException();
        }
        String token = header.substring(BEARER.length()).trim();
        if (token.isEmpty()) {
            throw new TokenAusenteException();
        }
        String subject = jwtService.validar(token).getSubject();
        Integer id;
        try {
            id = Integer.valueOf(subject);
        } catch (NumberFormatException ex) {
            throw new TokenInvalidoException();
        }
        return usuarios.findById(id).orElseThrow(UsuarioNaoEncontradoException::new);
    }

    public Usuario exigirAdministrador() {
        return exigirCargos(Cargo.ADMINISTRADOR);
    }

    public Usuario exigirRecurso(PermissaoCargo.Recurso recurso) {
        Usuario usuario = obrigatorio();
        if (!PermissaoCargo.pode(usuario.getCargo(), recurso)) {
            throw new AcessoNegadoException();
        }
        return usuario;
    }

    public Usuario exigirCargos(Cargo... cargos) {
        Usuario usuario = obrigatorio();
        Set<Cargo> permitidos = EnumSet.noneOf(Cargo.class);
        if (cargos != null) {
            for (Cargo cargo : cargos) {
                if (cargo != null) {
                    permitidos.add(cargo);
                }
            }
        }
        if (usuario.getCargo() == null || !permitidos.contains(usuario.getCargo())) {
            throw new AcessoNegadoException();
        }
        return usuario;
    }

    private String authorization() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            throw new TokenAusenteException();
        }
        HttpServletRequest request = attrs.getRequest();
        return request.getHeader("Authorization");
    }
}
