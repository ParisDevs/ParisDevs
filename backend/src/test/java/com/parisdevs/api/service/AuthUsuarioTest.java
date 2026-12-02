
package com.parisdevs.api.service;

import com.parisdevs.api.entity.Usuario;
import com.parisdevs.api.exception.TokenAusenteException;
import com.parisdevs.api.exception.TokenExpiradoException;
import com.parisdevs.api.exception.TokenInvalidoException;
import com.parisdevs.api.exception.UsuarioNaoEncontradoException;
import com.parisdevs.api.repository.UsuarioRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthUsuarioTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private UsuarioRepository usuarios;

    @InjectMocks
    private AuthUsuario authUsuario;

    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(request)
        );
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void configurarAuthorization(String valor) {
        request.addHeader("Authorization", valor);
    }

    private Claims criarClaims(String subject) {
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn(subject);
        return claims;
    }

    @Test
    void deveLancarTokenAusenteQuandoNaoExisteContextoHttp() {
        RequestContextHolder.resetRequestAttributes();

        assertThrows(
                TokenAusenteException.class,
                () -> authUsuario.obrigatorio()
        );

        verifyNoInteractions(jwtService, usuarios);
    }

    @Test
    void deveLancarTokenAusenteQuandoAuthorizationNaoExiste() {
        assertThrows(
                TokenAusenteException.class,
                () -> authUsuario.obrigatorio()
        );

        verifyNoInteractions(jwtService, usuarios);
    }

    @Test
    void deveLancarTokenAusenteQuandoAuthorizationEstaVazio() {
        configurarAuthorization("");

        assertThrows(
                TokenAusenteException.class,
                () -> authUsuario.obrigatorio()
        );

        verifyNoInteractions(jwtService, usuarios);
    }

    @Test
    void deveLancarTokenAusenteQuandoAuthorizationContemApenasEspacos() {
        configurarAuthorization("   ");

        assertThrows(
                TokenAusenteException.class,
                () -> authUsuario.obrigatorio()
        );

        verifyNoInteractions(jwtService, usuarios);
    }

    @Test
    void deveLancarTokenInvalidoQuandoAuthorizationNaoComecaComBearer() {
        configurarAuthorization("Basic abc123");

        assertThrows(
                TokenInvalidoException.class,
                () -> authUsuario.obrigatorio()
        );

        verifyNoInteractions(jwtService, usuarios);
    }

    @Test
    void deveLancarTokenAusenteQuandoBearerNaoPossuiToken() {
        configurarAuthorization("Bearer    ");

        assertThrows(
                TokenAusenteException.class,
                () -> authUsuario.obrigatorio()
        );

        verifyNoInteractions(jwtService, usuarios);
    }

    @Test
    void deveRetornarUsuarioQuandoTokenEValido() {
        configurarAuthorization("Bearer token-valido");

        Claims claims = criarClaims("10");
        Usuario usuario = new Usuario();

        when(jwtService.validar("token-valido")).thenReturn(claims);
        when(usuarios.findById(10)).thenReturn(Optional.of(usuario));

        Usuario resultado = authUsuario.obrigatorio();

        assertSame(usuario, resultado);

        verify(jwtService).validar("token-valido");
        verify(usuarios).findById(10);
    }

    @Test
    void deveAceitarBearerComLetrasMinusculas() {
        configurarAuthorization("bearer token-valido");

        Claims claims = criarClaims("10");
        Usuario usuario = new Usuario();

        when(jwtService.validar("token-valido")).thenReturn(claims);
        when(usuarios.findById(10)).thenReturn(Optional.of(usuario));

        Usuario resultado = authUsuario.obrigatorio();

        assertSame(usuario, resultado);
    }

    @Test
    void deveLancarTokenInvalidoQuandoSubjectNaoENumerico() {
        configurarAuthorization("Bearer token-valido");

        Claims claims = criarClaims("usuario");

        when(jwtService.validar("token-valido")).thenReturn(claims);

        assertThrows(
                TokenInvalidoException.class,
                () -> authUsuario.obrigatorio()
        );

        verify(usuarios, never()).findById(anyInt());
    }

    @Test
    void deveLancarUsuarioNaoEncontradoQuandoUsuarioNaoExiste() {
        configurarAuthorization("Bearer token-valido");

        Claims claims = criarClaims("10");

        when(jwtService.validar("token-valido")).thenReturn(claims);
        when(usuarios.findById(10)).thenReturn(Optional.empty());

        assertThrows(
                UsuarioNaoEncontradoException.class,
                () -> authUsuario.obrigatorio()
        );

        verify(usuarios).findById(10);
    }

    @Test
    void devePropagarTokenExpiradoQuandoJwtServiceLancaExcecao() {
        configurarAuthorization("Bearer token-expirado");

        when(jwtService.validar("token-expirado"))
                .thenThrow(new TokenExpiradoException());

        assertThrows(
                TokenExpiradoException.class,
                () -> authUsuario.obrigatorio()
        );

        verifyNoInteractions(usuarios);
    }

    @Test
    void devePropagarTokenInvalidoQuandoJwtServiceLancaExcecao() {
        configurarAuthorization("Bearer token-invalido");

        when(jwtService.validar("token-invalido"))
                .thenThrow(new TokenInvalidoException());

        assertThrows(
                TokenInvalidoException.class,
                () -> authUsuario.obrigatorio()
        );

        verifyNoInteractions(usuarios);
    }
}
