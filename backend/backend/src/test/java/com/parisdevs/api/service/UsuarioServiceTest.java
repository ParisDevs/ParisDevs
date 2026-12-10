package com.parisdevs.api.service;

import com.parisdevs.api.entity.Usuario;
import com.parisdevs.api.repository.FilialRepository;
import com.parisdevs.api.repository.UsuarioRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.parisdevs.api.enums.Cargo;
import com.parisdevs.api.exception.UsuarioNaoEncontradoException;
import java.util.Optional;
import com.parisdevs.api.dto.UsuarioRequestDto;
import com.parisdevs.api.entity.Filial;
import com.parisdevs.api.exception.AcessoNegadoException;
import com.parisdevs.api.exception.EmailJaCadastradoException;
import com.parisdevs.api.exception.FilialObrigatoriaException;
import com.parisdevs.api.exception.FilialNaoEncontradaException;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import com.parisdevs.api.dto.LoginResponseDto;
import com.parisdevs.api.dto.UsuarioLoginDto;
import com.parisdevs.api.exception.CredenciaisInvalidasException;
import com.parisdevs.api.dto.ApiMensagemDto;
import com.parisdevs.api.dto.EmailRequestDto;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import com.parisdevs.api.exception.TokenAusenteException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;

import java.util.stream.Stream;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    private static Stream<Arguments> credenciaisInvalidas() {
        return Stream.of(
                Arguments.of((UsuarioLoginDto) null),
                Arguments.of(new UsuarioLoginDto(null, "Senha@123")),
                Arguments.of(new UsuarioLoginDto("", "Senha@123")),
                Arguments.of(new UsuarioLoginDto("   ", "Senha@123")),
                Arguments.of(new UsuarioLoginDto("carlos@email.com", null)),
                Arguments.of(new UsuarioLoginDto("carlos@email.com", ""))
        );
    }

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private FilialRepository filialRepository;

    @Mock
    private JwtService jwtService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private LoginRateLimiter loginRateLimiter;

    @Mock
    private AuditoriaSegurancaService auditoria;

    @Mock
    private AuthUsuario authUsuario;

    @InjectMocks
    private UsuarioService usuarioService;

    @Test
    void deveListarUsuariosQuandoExistiremRegistros() {

        // Arrange
        Usuario usuario1 = mock(Usuario.class);
        Usuario usuario2 = mock(Usuario.class);

        List<Usuario> usuarios = List.of(usuario1, usuario2);

        when(usuarioRepository.findAllWithFilial())
                .thenReturn(usuarios);

        // Act
        List<Usuario> resposta = usuarioService.listarUsuarios();

        // Assert
        assertNotNull(resposta);
        assertEquals(2, resposta.size());
        assertEquals(usuarios, resposta);
        assertSame(usuario1, resposta.get(0));
        assertSame(usuario2, resposta.get(1));

        verify(usuarioRepository, times(1))
                .findAllWithFilial();

        verifyNoMoreInteractions(usuarioRepository);

        verifyNoInteractions(
                filialRepository,
                jwtService,
                passwordEncoder,
                loginRateLimiter,
                auditoria,
                authUsuario
        );
    }

    @Test
    void deveRetornarListaVaziaQuandoNaoExistiremUsuarios() {

        // Arrange
        when(usuarioRepository.findAllWithFilial())
                .thenReturn(List.of());

        // Act
        List<Usuario> resposta = usuarioService.listarUsuarios();

        // Assert
        assertNotNull(resposta);
        assertTrue(resposta.isEmpty());

        verify(usuarioRepository, times(1))
                .findAllWithFilial();

        verifyNoMoreInteractions(usuarioRepository);

        verifyNoInteractions(
                filialRepository,
                jwtService,
                passwordEncoder,
                loginRateLimiter,
                auditoria,
                authUsuario
        );
    }

    @Test
    void deveBuscarUsuarioPorIdQuandoExistir() {

        // Arrange
        Integer id = 1;

        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setNome("Carlos Silva");
        usuario.setEmail("carlos@email.com");
        usuario.setCargo(Cargo.FINANCEIRO);

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.of(usuario));

        // Act
        Usuario resposta = usuarioService.buscarPorId(id);

        // Assert
        assertNotNull(resposta);
        assertSame(usuario, resposta);
        assertEquals(id, resposta.getId());
        assertEquals("Carlos Silva", resposta.getNome());
        assertEquals("carlos@email.com", resposta.getEmail());
        assertEquals(Cargo.FINANCEIRO, resposta.getCargo());

        verify(usuarioRepository, times(1)).findById(id);

        verifyNoMoreInteractions(usuarioRepository);

        verifyNoInteractions(
                filialRepository,
                jwtService,
                passwordEncoder,
                loginRateLimiter,
                auditoria,
                authUsuario
        );
    }

    @Test
    void deveLancarExcecaoQuandoUsuarioNaoForEncontrado() {

        // Arrange
        Integer id = 999;

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.empty());

        // Act
        assertThrows(
                UsuarioNaoEncontradoException.class,
                () -> usuarioService.buscarPorId(id)
        );

        // Assert
        verify(usuarioRepository, times(1)).findById(id);

        verifyNoMoreInteractions(usuarioRepository);

        verifyNoInteractions(
                filialRepository,
                jwtService,
                passwordEncoder,
                loginRateLimiter,
                auditoria,
                authUsuario
        );
    }

    @Test
    void deveCadastrarUsuarioComSucesso() {

        // Arrange
        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        Filial filial = mock(Filial.class);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                1,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                "Senha@123"
        );

        dto.setFoto("/avatars/carlos.jpg");

        String senhaCriptografada = "senha-criptografada";

        when(authUsuario.exigirAdministrador())
                .thenReturn(administrador);

        when(usuarioRepository.existsByEmail(dto.getEmail()))
                .thenReturn(false);

        when(filialRepository.findById(dto.getIdFilial()))
                .thenReturn(Optional.of(filial));

        when(passwordEncoder.encode(dto.getSenha()))
                .thenReturn(senhaCriptografada);

        when(usuarioRepository.save(any(Usuario.class)))
                .thenAnswer(invocacao -> {
                    Usuario usuario = invocacao.getArgument(0);
                    usuario.setId(2);
                    return usuario;
                });

        ArgumentCaptor<Usuario> captor =
                ArgumentCaptor.forClass(Usuario.class);

        // Act
        Usuario resposta = usuarioService.cadastrar(dto);

        // Assert
        assertNotNull(resposta);
        assertEquals(2, resposta.getId());
        assertEquals(dto.getNome(), resposta.getNome());
        assertEquals(dto.getEmail(), resposta.getEmail());
        assertEquals(dto.getCargo(), resposta.getCargo());
        assertEquals(dto.getFoto(), resposta.getFoto());
        assertEquals(senhaCriptografada, resposta.getSenha());
        assertNotEquals(dto.getSenha(), resposta.getSenha());
        assertSame(filial, resposta.getFilial());

        InOrder ordem = inOrder(
                authUsuario,
                usuarioRepository,
                filialRepository,
                passwordEncoder,
                auditoria
        );

        ordem.verify(authUsuario).exigirAdministrador();

        ordem.verify(usuarioRepository)
                .existsByEmail(dto.getEmail());

        ordem.verify(filialRepository)
                .findById(dto.getIdFilial());

        ordem.verify(passwordEncoder)
                .encode(dto.getSenha());

        ordem.verify(usuarioRepository)
                .save(captor.capture());

        ordem.verify(auditoria)
                .usuarioAlterado("criado", 2, 1);

        assertSame(resposta, captor.getValue());

        verifyNoInteractions(jwtService, loginRateLimiter);
    }

    @Test
    void deveImpedirCadastroQuandoUsuarioNaoForAdministrador() {

        // Arrange
        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                1,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                "Senha@123"
        );

        when(authUsuario.exigirAdministrador())
                .thenThrow(new AcessoNegadoException());

        // Act
        assertThrows(
                AcessoNegadoException.class,
                () -> usuarioService.cadastrar(dto)
        );

        // Assert
        verify(authUsuario).exigirAdministrador();

        verifyNoInteractions(
                usuarioRepository,
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveLancarExcecaoAoCadastrarEmailJaExistente() {

        // Arrange
        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                1,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                "Senha@123"
        );

        when(authUsuario.exigirAdministrador())
                .thenReturn(administrador);

        when(usuarioRepository.existsByEmail(dto.getEmail()))
                .thenReturn(true);

        // Act
        assertThrows(
                EmailJaCadastradoException.class,
                () -> usuarioService.cadastrar(dto)
        );

        // Assert
        verify(authUsuario).exigirAdministrador();

        verify(usuarioRepository)
                .existsByEmail(dto.getEmail());

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoMoreInteractions(usuarioRepository);

        verifyNoInteractions(
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveLancarExcecaoAoCadastrarUsuarioSemFilial() {

        // Arrange
        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                null,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                "Senha@123"
        );

        when(authUsuario.exigirAdministrador())
                .thenReturn(administrador);

        when(usuarioRepository.existsByEmail(dto.getEmail()))
                .thenReturn(false);

        // Act
        assertThrows(
                FilialObrigatoriaException.class,
                () -> usuarioService.cadastrar(dto)
        );

        // Assert
        verify(authUsuario).exigirAdministrador();

        verify(usuarioRepository)
                .existsByEmail(dto.getEmail());

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoInteractions(
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @ParameterizedTest
    @MethodSource("credenciaisInvalidas")
    void deveLancarExcecaoQuandoCredenciaisForemInvalidas(
            UsuarioLoginDto request
    ) {

        // Arrange
        // Credenciais fornecidas pelo MethodSource.

        // Act
        assertThrows(
                CredenciaisInvalidasException.class,
                () -> usuarioService.login(request)
        );

        // Assert
        verifyNoInteractions(
                usuarioRepository,
                filialRepository,
                jwtService,
                passwordEncoder,
                loginRateLimiter,
                auditoria,
                authUsuario
        );
    }

    @Test
    void deveLancarExcecaoAoRealizarLoginComUsuarioInexistente() {

        // Arrange
        String email = "carlos@email.com";

        UsuarioLoginDto request = new UsuarioLoginDto(
                email,
                "Senha@123"
        );

        when(usuarioRepository.findByEmail(email))
                .thenReturn(null);

        // Act
        assertThrows(
                CredenciaisInvalidasException.class,
                () -> usuarioService.login(request)
        );

        // Assert
        InOrder ordem = inOrder(
                loginRateLimiter,
                usuarioRepository,
                auditoria
        );

        ordem.verify(loginRateLimiter).verificar(email);
        ordem.verify(usuarioRepository).findByEmail(email);
        ordem.verify(loginRateLimiter).registrarFalha(email);
        ordem.verify(auditoria).loginFalhou(email);

        verify(loginRateLimiter, never()).limpar(anyString());

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoInteractions(
                passwordEncoder,
                jwtService,
                filialRepository,
                authUsuario
        );
    }

    @Test
    void deveLancarExcecaoQuandoUsuarioPossuirSenhaNula() {

        // Arrange
        String email = "carlos@email.com";

        UsuarioLoginDto request = new UsuarioLoginDto(
                email,
                "Senha@123"
        );

        Usuario usuario = new Usuario();
        usuario.setId(1);
        usuario.setEmail(email);
        usuario.setSenha(null);

        when(usuarioRepository.findByEmail(email))
                .thenReturn(usuario);

        // Act
        assertThrows(
                CredenciaisInvalidasException.class,
                () -> usuarioService.login(request)
        );

        // Assert
        verify(loginRateLimiter).verificar(email);
        verify(usuarioRepository).findByEmail(email);
        verify(loginRateLimiter).registrarFalha(email);
        verify(auditoria).loginFalhou(email);

        verify(loginRateLimiter, never()).limpar(anyString());

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoInteractions(
                passwordEncoder,
                jwtService,
                filialRepository,
                authUsuario
        );
    }

    @Test
    void deveLancarExcecaoQuandoSenhaBcryptEstiverIncorreta() {

        // Arrange
        String email = "carlos@email.com";
        String senhaInformada = "SenhaIncorreta@123";
        String senhaArmazenada = "$2a$" + "A".repeat(56);

        UsuarioLoginDto request = new UsuarioLoginDto(
                email,
                senhaInformada
        );

        Usuario usuario = new Usuario();
        usuario.setId(1);
        usuario.setEmail(email);
        usuario.setSenha(senhaArmazenada);
        usuario.setCargo(Cargo.FINANCEIRO);

        when(usuarioRepository.findByEmail(email))
                .thenReturn(usuario);

        when(passwordEncoder.matches(
                senhaInformada,
                senhaArmazenada
        )).thenReturn(false);

        // Act
        assertThrows(
                CredenciaisInvalidasException.class,
                () -> usuarioService.login(request)
        );

        // Assert
        verify(loginRateLimiter).verificar(email);
        verify(usuarioRepository).findByEmail(email);

        verify(passwordEncoder)
                .matches(senhaInformada, senhaArmazenada);

        verify(loginRateLimiter).registrarFalha(email);
        verify(auditoria).loginFalhou(email);

        verify(loginRateLimiter, never()).limpar(anyString());
        verify(passwordEncoder, never()).encode(anyString());

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoInteractions(
                jwtService,
                filialRepository,
                authUsuario
        );
    }

    @Test
    void deveLancarExcecaoQuandoSenhaEmTextoPuroEstiverIncorreta() {

        // Arrange
        String email = "carlos@email.com";

        UsuarioLoginDto request = new UsuarioLoginDto(
                email,
                "SenhaIncorreta@123"
        );

        Usuario usuario = new Usuario();
        usuario.setId(1);
        usuario.setEmail(email);
        usuario.setSenha("SenhaAntiga@123");
        usuario.setCargo(Cargo.FINANCEIRO);

        when(usuarioRepository.findByEmail(email))
                .thenReturn(usuario);

        // Act
        assertThrows(
                CredenciaisInvalidasException.class,
                () -> usuarioService.login(request)
        );

        // Assert
        verify(loginRateLimiter).verificar(email);
        verify(usuarioRepository).findByEmail(email);
        verify(loginRateLimiter).registrarFalha(email);
        verify(auditoria).loginFalhou(email);

        verify(loginRateLimiter, never()).limpar(anyString());

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoInteractions(
                passwordEncoder,
                jwtService,
                filialRepository,
                authUsuario
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"$2a$", "$2b$", "$2y$"})
    void deveRealizarLoginComSenhaBcryptValida(String prefixo) {

        // Arrange
        String email = "carlos@email.com";
        String senhaInformada = "Senha@123";
        String senhaArmazenada = prefixo + "A".repeat(56);
        String token = "token-jwt-valido";

        Filial filial = mock(Filial.class);

        when(filial.getIdFilial()).thenReturn(1);
        when(filial.getRazaoSocial()).thenReturn("Paris 6");

        Usuario usuario = new Usuario();
        usuario.setId(1);
        usuario.setNome("Carlos Silva");
        usuario.setEmail(email);
        usuario.setSenha(senhaArmazenada);
        usuario.setCargo(Cargo.FINANCEIRO);
        usuario.setFoto("/avatars/carlos.jpg");
        usuario.setFilial(filial);

        UsuarioLoginDto request = new UsuarioLoginDto(
                "  " + email + "  ",
                senhaInformada
        );

        when(usuarioRepository.findByEmail(email))
                .thenReturn(usuario);

        when(passwordEncoder.matches(
                senhaInformada,
                senhaArmazenada
        )).thenReturn(true);

        when(jwtService.gerar(usuario))
                .thenReturn(token);

        // Act
        LoginResponseDto resposta = usuarioService.login(request);

        // Assert
        assertNotNull(resposta);
        assertEquals(token, resposta.getToken());

        assertNotNull(resposta.getUsuario());
        assertEquals(1, resposta.getUsuario().getId());
        assertEquals("Carlos Silva", resposta.getUsuario().getNome());
        assertEquals(email, resposta.getUsuario().getEmail());
        assertEquals(Cargo.FINANCEIRO, resposta.getUsuario().getCargo());

        assertEquals(
                "/avatars/carlos.jpg",
                resposta.getUsuario().getFoto()
        );

        assertNotNull(resposta.getUsuario().getFilial());

        assertEquals(
                1,
                resposta.getUsuario().getFilial().getIdFilial()
        );

        assertEquals(
                "Paris 6",
                resposta.getUsuario().getFilial().getRazaoSocial()
        );

        assertEquals(senhaArmazenada, usuario.getSenha());

        InOrder ordem = inOrder(
                loginRateLimiter,
                usuarioRepository,
                passwordEncoder,
                auditoria,
                jwtService
        );

        ordem.verify(loginRateLimiter).verificar(email);
        ordem.verify(usuarioRepository).findByEmail(email);

        ordem.verify(passwordEncoder)
                .matches(senhaInformada, senhaArmazenada);

        ordem.verify(loginRateLimiter).limpar(email);
        ordem.verify(auditoria).loginOk(1, "FINANCEIRO");
        ordem.verify(jwtService).gerar(usuario);

        verify(passwordEncoder, never()).encode(anyString());

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verify(loginRateLimiter, never())
                .registrarFalha(anyString());

        verify(auditoria, never()).loginFalhou(anyString());

        verifyNoInteractions(filialRepository, authUsuario);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SenhaAntiga@123",
            "$2a$senha-curta",
            "$2b$senha-curta",
            "$2y$senha-curta"
    })
    void deveMigrarSenhaAntigaParaBcryptAoRealizarLogin(
            String senhaAntiga
    ) {

        // Arrange
        String email = "carlos@email.com";
        String senhaCriptografada = "$2a$" + "B".repeat(56);
        String token = "token-jwt-valido";

        Usuario usuario = new Usuario();
        usuario.setId(1);
        usuario.setNome("Carlos Silva");
        usuario.setEmail(email);
        usuario.setCargo(Cargo.FINANCEIRO);
        usuario.setSenha(senhaAntiga);

        UsuarioLoginDto request = new UsuarioLoginDto(
                email,
                senhaAntiga
        );

        when(usuarioRepository.findByEmail(email))
                .thenReturn(usuario);

        when(passwordEncoder.encode(senhaAntiga))
                .thenReturn(senhaCriptografada);

        when(jwtService.gerar(usuario))
                .thenReturn(token);

        // Act
        LoginResponseDto resposta = usuarioService.login(request);

        // Assert
        assertNotNull(resposta);
        assertEquals(token, resposta.getToken());
        assertEquals(1, resposta.getUsuario().getId());
        assertEquals(email, resposta.getUsuario().getEmail());

        assertEquals(senhaCriptografada, usuario.getSenha());
        assertNotEquals(senhaAntiga, usuario.getSenha());

        InOrder ordem = inOrder(
                loginRateLimiter,
                usuarioRepository,
                passwordEncoder,
                auditoria,
                jwtService
        );

        ordem.verify(loginRateLimiter).verificar(email);
        ordem.verify(usuarioRepository).findByEmail(email);
        ordem.verify(passwordEncoder).encode(senhaAntiga);
        ordem.verify(usuarioRepository).save(usuario);
        ordem.verify(loginRateLimiter).limpar(email);
        ordem.verify(auditoria).loginOk(1, "FINANCEIRO");
        ordem.verify(jwtService).gerar(usuario);

        verify(passwordEncoder, never())
                .matches(anyString(), anyString());

        verify(loginRateLimiter, never())
                .registrarFalha(anyString());

        verify(auditoria, never()).loginFalhou(anyString());

        verifyNoInteractions(filialRepository, authUsuario);
    }

    @Test
    void deveRealizarLoginQuandoUsuarioNaoPossuirCargo() {

        // Arrange
        String email = "carlos@email.com";
        String senhaInformada = "Senha@123";
        String senhaArmazenada = "$2a$" + "A".repeat(56);
        String token = "token-jwt-valido";

        Usuario usuario = new Usuario();
        usuario.setId(1);
        usuario.setNome("Carlos Silva");
        usuario.setEmail(email);
        usuario.setSenha(senhaArmazenada);
        usuario.setCargo(null);
        usuario.setFilial(null);

        UsuarioLoginDto request = new UsuarioLoginDto(
                email,
                senhaInformada
        );

        when(usuarioRepository.findByEmail(email))
                .thenReturn(usuario);

        when(passwordEncoder.matches(
                senhaInformada,
                senhaArmazenada
        )).thenReturn(true);

        when(jwtService.gerar(usuario))
                .thenReturn(token);

        // Act
        LoginResponseDto resposta = usuarioService.login(request);

        // Assert
        assertNotNull(resposta);
        assertEquals(token, resposta.getToken());
        assertNotNull(resposta.getUsuario());
        assertEquals(1, resposta.getUsuario().getId());
        assertNull(resposta.getUsuario().getCargo());
        assertNull(resposta.getUsuario().getFilial());

        verify(loginRateLimiter).verificar(email);
        verify(usuarioRepository).findByEmail(email);

        verify(passwordEncoder)
                .matches(senhaInformada, senhaArmazenada);

        verify(loginRateLimiter).limpar(email);
        verify(auditoria).loginOk(1, null);
        verify(jwtService).gerar(usuario);

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verify(passwordEncoder, never()).encode(anyString());

        verifyNoInteractions(filialRepository, authUsuario);
    }

    @Test
    void deveImpedirLoginQuandoLimiteDeTentativasForAtingido() {

        // Arrange
        String email = "carlos@email.com";

        UsuarioLoginDto request = new UsuarioLoginDto(
                email,
                "Senha@123"
        );

        doThrow(new CredenciaisInvalidasException())
                .when(loginRateLimiter)
                .verificar(email);

        // Act
        assertThrows(
                CredenciaisInvalidasException.class,
                () -> usuarioService.login(request)
        );

        // Assert
        verify(loginRateLimiter).verificar(email);

        verifyNoMoreInteractions(loginRateLimiter);

        verifyNoInteractions(
                usuarioRepository,
                filialRepository,
                passwordEncoder,
                jwtService,
                auditoria,
                authUsuario
        );
    }

    @Test
    void deveSolicitarRecuperacaoSenhaComEmailValido() {

        // Arrange
        String email = "carlos@email.com";

        EmailRequestDto request = new EmailRequestDto(email);

        String mensagemEsperada =
                "Se o e-mail existir, um administrador poderá redefinir a senha. Neste ambiente não enviamos e-mail.";

        // Act
        ApiMensagemDto resposta =
                usuarioService.pedirRecuperacaoSenha(request);

        // Assert
        assertNotNull(resposta);
        assertEquals(mensagemEsperada, resposta.message());

        verify(auditoria, times(1))
                .recuperacaoSolicitada(email);

        verifyNoMoreInteractions(auditoria);

        verifyNoInteractions(
                usuarioRepository,
                filialRepository,
                jwtService,
                passwordEncoder,
                loginRateLimiter,
                authUsuario
        );
    }

    private static Stream<Arguments> emailsRecuperacaoInvalidos() {
        return Stream.of(
                Arguments.of((EmailRequestDto) null),
                Arguments.of(new EmailRequestDto(null)),
                Arguments.of(new EmailRequestDto("")),
                Arguments.of(new EmailRequestDto(" ")),
                Arguments.of(new EmailRequestDto("   "))
        );
    }

    @ParameterizedTest
    @MethodSource("emailsRecuperacaoInvalidos")
    void deveRetornarMensagemPadraoQuandoEmailNaoForInformado(
            EmailRequestDto request
    ) {

        // Arrange
        String mensagemEsperada =
                "Se o e-mail existir, um administrador poderá redefinir a senha. Neste ambiente não enviamos e-mail.";

        // Act
        ApiMensagemDto resposta =
                usuarioService.pedirRecuperacaoSenha(request);

        // Assert
        assertNotNull(resposta);
        assertEquals(mensagemEsperada, resposta.message());

        verifyNoInteractions(
                usuarioRepository,
                filialRepository,
                jwtService,
                passwordEncoder,
                loginRateLimiter,
                auditoria,
                authUsuario
        );
    }

    @Test
    void deveAtualizarUsuarioComSucessoQuandoAtorForAdministrador() {

        // Arrange
        Integer id = 2;

        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        Filial filialAntiga = mock(Filial.class);
        Filial filialNova = mock(Filial.class);

        Usuario persistido = new Usuario();
        persistido.setId(id);
        persistido.setNome("Carlos Silva");
        persistido.setEmail("carlos@email.com");
        persistido.setCargo(Cargo.FINANCEIRO);
        persistido.setSenha("senha-antiga-criptografada");
        persistido.setFoto("/avatars/antiga.jpg");
        persistido.setFilial(filialAntiga);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Oliveira",
                3,
                Cargo.GERENTE,
                "carlos.oliveira@email.com",
                "NovaSenha@123"
        );

        dto.setFoto("/avatars/nova.jpg");

        String senhaCriptografada = "nova-senha-criptografada";

        when(authUsuario.obrigatorio())
                .thenReturn(administrador);

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.of(persistido));

        when(usuarioRepository.existsByEmailAndIdNot(dto.getEmail(), id))
                .thenReturn(false);

        when(filialRepository.findById(dto.getIdFilial()))
                .thenReturn(Optional.of(filialNova));

        when(passwordEncoder.encode(dto.getSenha()))
                .thenReturn(senhaCriptografada);

        when(usuarioRepository.save(any(Usuario.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        ArgumentCaptor<Usuario> captor =
                ArgumentCaptor.forClass(Usuario.class);

        // Act
        Usuario resposta = usuarioService.atualizar(id, dto);

        // Assert
        assertNotNull(resposta);
        assertEquals(id, resposta.getId());
        assertEquals(dto.getNome(), resposta.getNome());
        assertEquals(dto.getEmail(), resposta.getEmail());
        assertEquals(Cargo.GERENTE, resposta.getCargo());
        assertEquals(senhaCriptografada, resposta.getSenha());
        assertEquals(dto.getFoto(), resposta.getFoto());
        assertSame(filialNova, resposta.getFilial());

        InOrder ordem = inOrder(
                authUsuario,
                usuarioRepository,
                filialRepository,
                passwordEncoder,
                auditoria
        );

        ordem.verify(authUsuario).obrigatorio();
        ordem.verify(usuarioRepository).findById(id);

        ordem.verify(usuarioRepository)
                .existsByEmailAndIdNot(dto.getEmail(), id);

        ordem.verify(filialRepository)
                .findById(dto.getIdFilial());

        ordem.verify(passwordEncoder)
                .encode(dto.getSenha());

        ordem.verify(usuarioRepository)
                .save(captor.capture());

        ordem.verify(auditoria)
                .usuarioAlterado("atualizado", id, 1);

        assertSame(resposta, captor.getValue());

        verifyNoInteractions(jwtService, loginRateLimiter);
    }

    @Test
    void deveAtualizarProprioPerfilPreservandoCargoEFilial() {

        // Arrange
        Integer id = 2;

        Filial filialOriginal = mock(Filial.class);

        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setNome("Carlos Silva");
        usuario.setEmail("carlos@email.com");
        usuario.setCargo(Cargo.FINANCEIRO);
        usuario.setSenha("senha-original-criptografada");
        usuario.setFoto("/avatars/original.jpg");
        usuario.setFilial(filialOriginal);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Oliveira",
                999,
                Cargo.ADMINISTRADOR,
                "carlos.novo@email.com",
                null
        );

        dto.setFoto(null);

        when(authUsuario.obrigatorio())
                .thenReturn(usuario);

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.of(usuario));

        when(usuarioRepository.existsByEmailAndIdNot(dto.getEmail(), id))
                .thenReturn(false);

        when(usuarioRepository.save(any(Usuario.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Usuario resposta = usuarioService.atualizar(id, dto);

        // Assert
        assertNotNull(resposta);
        assertEquals(id, resposta.getId());
        assertEquals(dto.getNome(), resposta.getNome());
        assertEquals(dto.getEmail(), resposta.getEmail());

        assertEquals(Cargo.FINANCEIRO, resposta.getCargo());
        assertNotEquals(Cargo.ADMINISTRADOR, resposta.getCargo());

        assertSame(filialOriginal, resposta.getFilial());

        assertEquals(
                "senha-original-criptografada",
                resposta.getSenha()
        );

        assertEquals(
                "/avatars/original.jpg",
                resposta.getFoto()
        );

        verify(authUsuario).obrigatorio();
        verify(usuarioRepository).findById(id);

        verify(usuarioRepository)
                .existsByEmailAndIdNot(dto.getEmail(), id);

        verify(usuarioRepository).save(same(resposta));

        verify(auditoria)
                .usuarioAlterado("atualizado", id, id);

        verifyNoInteractions(
                filialRepository,
                passwordEncoder,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveLancarExcecaoAoAtualizarUsuarioInexistente() {

        // Arrange
        Integer id = 999;

        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                1,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                "NovaSenha@123"
        );

        when(authUsuario.obrigatorio())
                .thenReturn(administrador);

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.empty());

        // Act
        assertThrows(
                UsuarioNaoEncontradoException.class,
                () -> usuarioService.atualizar(id, dto)
        );

        // Assert
        verify(authUsuario).obrigatorio();
        verify(usuarioRepository).findById(id);

        verifyNoMoreInteractions(usuarioRepository);

        verifyNoInteractions(
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveLancarExcecaoAoAtualizarUsuarioComEmailJaCadastrado() {

        // Arrange
        Integer id = 2;

        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        Usuario persistido = new Usuario();
        persistido.setId(id);
        persistido.setEmail("carlos@email.com");

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                1,
                Cargo.FINANCEIRO,
                "email.duplicado@email.com",
                "NovaSenha@123"
        );

        when(authUsuario.obrigatorio())
                .thenReturn(administrador);

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.of(persistido));

        when(usuarioRepository.existsByEmailAndIdNot(dto.getEmail(), id))
                .thenReturn(true);

        // Act
        assertThrows(
                EmailJaCadastradoException.class,
                () -> usuarioService.atualizar(id, dto)
        );

        // Assert
        verify(authUsuario).obrigatorio();
        verify(usuarioRepository).findById(id);

        verify(usuarioRepository)
                .existsByEmailAndIdNot(dto.getEmail(), id);

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoInteractions(
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }


    @Test
    void deveLancarExcecaoAoAtualizarUsuarioSemFilial() {

        // Arrange
        Integer id = 2;

        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        Usuario persistido = new Usuario();
        persistido.setId(id);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                null,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                "NovaSenha@123"
        );

        when(authUsuario.obrigatorio())
                .thenReturn(administrador);

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.of(persistido));

        when(usuarioRepository.existsByEmailAndIdNot(dto.getEmail(), id))
                .thenReturn(false);

        // Act
        assertThrows(
                FilialObrigatoriaException.class,
                () -> usuarioService.atualizar(id, dto)
        );

        // Assert
        verify(authUsuario).obrigatorio();
        verify(usuarioRepository).findById(id);

        verify(usuarioRepository)
                .existsByEmailAndIdNot(dto.getEmail(), id);

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoInteractions(
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveLancarExcecaoAoAtualizarUsuarioComFilialInexistente() {

        // Arrange
        Integer id = 2;

        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        Usuario persistido = new Usuario();
        persistido.setId(id);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                999,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                "NovaSenha@123"
        );

        when(authUsuario.obrigatorio())
                .thenReturn(administrador);

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.of(persistido));

        when(usuarioRepository.existsByEmailAndIdNot(dto.getEmail(), id))
                .thenReturn(false);

        when(filialRepository.findById(dto.getIdFilial()))
                .thenReturn(Optional.empty());

        // Act
        assertThrows(
                FilialNaoEncontradaException.class,
                () -> usuarioService.atualizar(id, dto)
        );

        // Assert
        verify(authUsuario).obrigatorio();
        verify(usuarioRepository).findById(id);

        verify(usuarioRepository)
                .existsByEmailAndIdNot(dto.getEmail(), id);

        verify(filialRepository)
                .findById(dto.getIdFilial());

        verify(usuarioRepository, never())
                .save(any(Usuario.class));

        verifyNoInteractions(
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void devePreservarSenhaOriginalQuandoNovaSenhaForInvalida(
            String novaSenha
    ) {

        // Arrange
        Integer id = 2;
        String senhaOriginal = "senha-original-criptografada";

        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        Filial filial = mock(Filial.class);

        Usuario persistido = new Usuario();
        persistido.setId(id);
        persistido.setSenha(senhaOriginal);
        persistido.setFoto("/avatars/original.jpg");
        persistido.setCargo(Cargo.FINANCEIRO);
        persistido.setFilial(filial);

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                1,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                novaSenha
        );

        dto.setFoto(null);

        when(authUsuario.obrigatorio())
                .thenReturn(administrador);

        when(usuarioRepository.findById(id))
                .thenReturn(Optional.of(persistido));

        when(usuarioRepository.existsByEmailAndIdNot(dto.getEmail(), id))
                .thenReturn(false);

        when(filialRepository.findById(dto.getIdFilial()))
                .thenReturn(Optional.of(filial));

        when(usuarioRepository.save(any(Usuario.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Usuario resposta = usuarioService.atualizar(id, dto);

        // Assert
        assertNotNull(resposta);
        assertEquals(id, resposta.getId());
        assertEquals(senhaOriginal, resposta.getSenha());

        assertEquals(
                "/avatars/original.jpg",
                resposta.getFoto()
        );

        assertSame(filial, resposta.getFilial());

        verify(authUsuario).obrigatorio();
        verify(usuarioRepository).findById(id);

        verify(usuarioRepository)
                .existsByEmailAndIdNot(dto.getEmail(), id);

        verify(filialRepository)
                .findById(dto.getIdFilial());

        verify(usuarioRepository).save(same(resposta));

        verify(auditoria)
                .usuarioAlterado("atualizado", id, 1);

        verifyNoInteractions(
                passwordEncoder,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveImpedirAtualizacaoQuandoUsuarioNaoEstiverAutenticado() {

        // Arrange
        Integer id = 2;

        UsuarioRequestDto dto = new UsuarioRequestDto(
                "Carlos Silva",
                1,
                Cargo.FINANCEIRO,
                "carlos@email.com",
                "NovaSenha@123"
        );

        when(authUsuario.obrigatorio())
                .thenThrow(new TokenAusenteException());

        // Act
        assertThrows(
                TokenAusenteException.class,
                () -> usuarioService.atualizar(id, dto)
        );

        // Assert
        verify(authUsuario).obrigatorio();

        verifyNoInteractions(
                usuarioRepository,
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveDeletarUsuarioComSucesso() {

        // Arrange
        Integer id = 2;

        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        when(authUsuario.exigirAdministrador())
                .thenReturn(administrador);

        when(usuarioRepository.existsById(id))
                .thenReturn(true);

        // Act
        usuarioService.deletarPorid(id);

        // Assert
        InOrder ordem = inOrder(
                authUsuario,
                usuarioRepository,
                auditoria
        );

        ordem.verify(authUsuario).exigirAdministrador();
        ordem.verify(usuarioRepository).existsById(id);
        ordem.verify(usuarioRepository).deleteById(id);
        ordem.verify(auditoria).usuarioAlterado("excluido", id, 1);

        verifyNoMoreInteractions(
                authUsuario,
                usuarioRepository,
                auditoria
        );

        verifyNoInteractions(
                filialRepository,
                passwordEncoder,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveLancarExcecaoAoDeletarUsuarioInexistente() {

        // Arrange
        Integer id = 999;

        Usuario administrador = new Usuario();
        administrador.setId(1);
        administrador.setCargo(Cargo.ADMINISTRADOR);

        when(authUsuario.exigirAdministrador())
                .thenReturn(administrador);

        when(usuarioRepository.existsById(id))
                .thenReturn(false);

        // Act
        assertThrows(
                UsuarioNaoEncontradoException.class,
                () -> usuarioService.deletarPorid(id)
        );

        // Assert
        verify(authUsuario).exigirAdministrador();
        verify(usuarioRepository).existsById(id);

        verify(usuarioRepository, never())
                .deleteById(anyInt());

        verifyNoMoreInteractions(usuarioRepository);

        verifyNoInteractions(
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveImpedirExclusaoQuandoUsuarioNaoForAdministrador() {

        // Arrange
        Integer id = 2;

        when(authUsuario.exigirAdministrador())
                .thenThrow(new AcessoNegadoException());

        // Act
        assertThrows(
                AcessoNegadoException.class,
                () -> usuarioService.deletarPorid(id)
        );

        // Assert
        verify(authUsuario).exigirAdministrador();

        verifyNoMoreInteractions(authUsuario);

        verifyNoInteractions(
                usuarioRepository,
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }

    @Test
    void deveImpedirExclusaoQuandoUsuarioNaoEstiverAutenticado() {

        // Arrange
        Integer id = 2;

        when(authUsuario.exigirAdministrador())
                .thenThrow(new TokenAusenteException());

        // Act
        assertThrows(
                TokenAusenteException.class,
                () -> usuarioService.deletarPorid(id)
        );

        // Assert
        verify(authUsuario).exigirAdministrador();

        verifyNoMoreInteractions(authUsuario);

        verifyNoInteractions(
                usuarioRepository,
                filialRepository,
                passwordEncoder,
                auditoria,
                jwtService,
                loginRateLimiter
        );
    }


}