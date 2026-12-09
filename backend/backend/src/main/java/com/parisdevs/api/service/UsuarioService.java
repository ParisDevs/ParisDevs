package com.parisdevs.api.service;

import com.parisdevs.api.dto.ApiMensagemDto;
import com.parisdevs.api.dto.EmailRequestDto;
import com.parisdevs.api.dto.LoginResponseDto;
import com.parisdevs.api.dto.UsuarioLoginDto;
import com.parisdevs.api.dto.UsuarioRequestDto;
import com.parisdevs.api.entity.Filial;
import com.parisdevs.api.entity.Usuario;
import com.parisdevs.api.enums.Cargo;
import com.parisdevs.api.exception.AcessoNegadoException;
import com.parisdevs.api.exception.CredenciaisInvalidasException;
import com.parisdevs.api.exception.EmailJaCadastradoException;
import com.parisdevs.api.exception.FilialNaoEncontradaException;
import com.parisdevs.api.exception.FilialObrigatoriaException;
import com.parisdevs.api.exception.UsuarioNaoEncontradoException;
import com.parisdevs.api.mapper.UsuarioMapper;
import com.parisdevs.api.repository.FilialRepository;
import com.parisdevs.api.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final FilialRepository filialRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter loginRateLimiter;
    private final AuditoriaSegurancaService auditoria;
    private final AuthUsuario authUsuario;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            FilialRepository filialRepository,
            JwtService jwtService,
            PasswordEncoder passwordEncoder,
            LoginRateLimiter loginRateLimiter,
            AuditoriaSegurancaService auditoria,
            AuthUsuario authUsuario) {
        this.usuarioRepository = usuarioRepository;
        this.filialRepository = filialRepository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.loginRateLimiter = loginRateLimiter;
        this.auditoria = auditoria;
        this.authUsuario = authUsuario;
    }

    public List<Usuario> listarUsuarios() {
        return usuarioRepository.findAllWithFilial();
    }

    public Usuario buscarPorId(Integer id) {
        return usuarioRepository.findById(id).orElseThrow(UsuarioNaoEncontradoException::new);
    }

    @Transactional
    public Usuario cadastrar(UsuarioRequestDto dto) {
        Usuario ator = authUsuario.exigirAdministrador();
        if (usuarioRepository.existsByEmail(dto.getEmail())) {
            throw new EmailJaCadastradoException();
        }
        Usuario usuario = UsuarioMapper.toEntity(dto);
        usuario.setFilial(buscarFilial(dto.getIdFilial()));
        usuario.setSenha(passwordEncoder.encode(dto.getSenha()));
        Usuario salvo = usuarioRepository.save(usuario);
        auditoria.usuarioAlterado("criado", salvo.getId(), ator.getId());
        return salvo;
    }

    public LoginResponseDto login(UsuarioLoginDto request) {
        if (request == null
                || request.getEmail() == null
                || request.getEmail().isBlank()
                || request.getSenha() == null
                || request.getSenha().isEmpty()) {
            throw new CredenciaisInvalidasException();
        }

        String email = request.getEmail().trim();
        loginRateLimiter.verificar(email);

        Usuario usuario = usuarioRepository.findByEmail(email);
        if (usuario == null || usuario.getSenha() == null || !senhaCorreta(usuario, request.getSenha())) {
            loginRateLimiter.registrarFalha(email);
            auditoria.loginFalhou(email);
            throw new CredenciaisInvalidasException();
        }

        if (!pareceBcrypt(usuario.getSenha())) {
            usuario.setSenha(passwordEncoder.encode(request.getSenha()));
            usuarioRepository.save(usuario);
        }

        loginRateLimiter.limpar(email);
        Cargo cargo = usuario.getCargo();
        auditoria.loginOk(usuario.getId(), cargo == null ? null : cargo.name());
        return new LoginResponseDto(jwtService.gerar(usuario), UsuarioMapper.toResponseDto(usuario));
    }

    public ApiMensagemDto pedirRecuperacaoSenha(EmailRequestDto request) {
        String email = request == null || request.getEmail() == null ? "" : request.getEmail().trim();
        if (!email.isBlank()) {
            auditoria.recuperacaoSolicitada(email);
        }
        return new ApiMensagemDto(
                "Se o e-mail existir, um administrador poderá redefinir a senha. Neste ambiente não enviamos e-mail.");
    }

    @Transactional
    public Usuario atualizar(Integer id, UsuarioRequestDto dto) {
        Usuario ator = authUsuario.obrigatorio();
        boolean admin = ator.getCargo() == Cargo.ADMINISTRADOR;
        if (!admin && !ator.getId().equals(id)) {
            throw new AcessoNegadoException();
        }
        Usuario persistido = buscarPorId(id);
        if (usuarioRepository.existsByEmailAndIdNot(dto.getEmail(), id)) {
            throw new EmailJaCadastradoException();
        }
        Usuario usuario = UsuarioMapper.toEntity(dto);
        usuario.setId(id);
        if (admin) {
            usuario.setFilial(buscarFilial(dto.getIdFilial()));
            usuario.setCargo(dto.getCargo());
        } else {
            usuario.setFilial(persistido.getFilial());
            usuario.setCargo(persistido.getCargo());
        }
        if (dto.getSenha() == null || dto.getSenha().isBlank()) {
            usuario.setSenha(persistido.getSenha());
        } else {
            usuario.setSenha(passwordEncoder.encode(dto.getSenha()));
        }
        if (dto.getFoto() == null) {
            usuario.setFoto(persistido.getFoto());
        }
        Usuario salvo = usuarioRepository.save(usuario);
        auditoria.usuarioAlterado("atualizado", salvo.getId(), ator.getId());
        return salvo;
    }

    @Transactional
    public void deletarPorid(Integer id) {
        Usuario ator = authUsuario.exigirAdministrador();
        if (!usuarioRepository.existsById(id)) {
            throw new UsuarioNaoEncontradoException();
        }
        usuarioRepository.deleteById(id);
        auditoria.usuarioAlterado("excluido", id, ator.getId());
    }

    private boolean senhaCorreta(Usuario usuario, String senhaInformada) {
        String armazenada = usuario.getSenha();
        if (pareceBcrypt(armazenada)) {
            return passwordEncoder.matches(senhaInformada, armazenada);
        }
        return armazenada.equals(senhaInformada);
    }

    private static boolean pareceBcrypt(String valor) {
        return valor != null
                && (valor.startsWith("$2a$") || valor.startsWith("$2b$") || valor.startsWith("$2y$"))
                && valor.length() >= 59;
    }

    private Filial buscarFilial(Integer idFilial) {
        if (idFilial == null) {
            throw new FilialObrigatoriaException();
        }
        return filialRepository.findById(idFilial).orElseThrow(FilialNaoEncontradaException::new);
    }
}
