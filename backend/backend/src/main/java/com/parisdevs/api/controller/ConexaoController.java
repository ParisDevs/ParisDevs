package com.parisdevs.api.controller;

import com.parisdevs.api.dto.ConexaoRequestDto;
import com.parisdevs.api.dto.ConexaoResponseDto;
import com.parisdevs.api.dto.ConnectTokenResponseDto;
import com.parisdevs.api.dto.CredencialProvedorRequestDto;
import com.parisdevs.api.dto.PluggyItemRequestDto;
import com.parisdevs.api.dto.SincronizacaoResponseDto;
import com.parisdevs.api.dto.SincronizarRequestDto;
import com.parisdevs.api.entity.Usuario;
import com.parisdevs.api.service.PermissaoCargo;
import com.parisdevs.api.enums.ProvedorBancario;
import com.parisdevs.api.service.AuditoriaSegurancaService;
import com.parisdevs.api.service.AuthUsuario;
import com.parisdevs.api.service.ConexaoService;
import com.parisdevs.api.service.ProvedorCredencialService;
import com.parisdevs.api.service.SincronizacaoService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/conexoes")
public class ConexaoController {

    private final ConexaoService conexaoService;
    private final SincronizacaoService sincronizacaoService;
    private final ProvedorCredencialService credenciais;
    private final AuthUsuario authUsuario;
    private final AuditoriaSegurancaService auditoria;

    public ConexaoController(
            ConexaoService conexaoService,
            SincronizacaoService sincronizacaoService,
            ProvedorCredencialService credenciais,
            AuthUsuario authUsuario,
            AuditoriaSegurancaService auditoria
    ) {
        this.conexaoService = conexaoService;
        this.sincronizacaoService = sincronizacaoService;
        this.credenciais = credenciais;
        this.authUsuario = authUsuario;
        this.auditoria = auditoria;
    }

    @GetMapping
    public List<ConexaoResponseDto> listar() {
        authUsuario.obrigatorio();
        return conexaoService.listar();
    }

    @PostMapping
    public ConexaoResponseDto criar(@RequestBody ConexaoRequestDto dto) {
        authUsuario.exigirRecurso(PermissaoCargo.Recurso.CONEXAO_WRITE);
        return conexaoService.criar(dto);
    }

    @DeleteMapping("/{id}")
    public void remover(@PathVariable Long id) {
        authUsuario.exigirRecurso(PermissaoCargo.Recurso.CONEXAO_WRITE);
        conexaoService.remover(id);
    }

    @PutMapping("/credencial")
    public Map<String, Object> credencial(@RequestBody CredencialProvedorRequestDto dto) {
        Usuario ator = authUsuario.exigirRecurso(PermissaoCargo.Recurso.CONEXAO_WRITE);
        ProvedorBancario provedor = provedor(dto == null ? null : dto.provedor());
        credenciais.definir(provedor, dto.clientId(), dto.clientSecret(), dto.extra());
        auditoria.credencialProvedor(provedor.name(), ator.getId());
        return Map.of("provedor", provedor.name(), "configurado", credenciais.configurado(provedor));
    }

    @PostMapping("/{id}/sincronizar")
    public SincronizacaoResponseDto sincronizar(@PathVariable Long id, @RequestBody(required = false) SincronizarRequestDto dto) {
        Usuario ator = exigirOperacaoBancaria();
        LocalDate inicio = dto == null ? null : dto.inicio();
        LocalDate fim = dto == null ? null : dto.fim();
        SincronizacaoResponseDto resposta = sincronizacaoService.sincronizar(id, inicio, fim);
        auditoria.syncBancario(id, ator.getId());
        return resposta;
    }

    @PostMapping("/sincronizar")
    public List<SincronizacaoResponseDto> sincronizarAtivas(@RequestBody(required = false) SincronizarRequestDto dto) {
        Usuario ator = exigirOperacaoBancaria();
        List<SincronizacaoResponseDto> respostas = sincronizacaoService.sincronizarAtivas(
                dto == null ? null : dto.idFilial(),
                dto == null ? null : dto.inicio(),
                dto == null ? null : dto.fim()
        );
        auditoria.syncBancario(null, ator.getId());
        return respostas;
    }

    @PostMapping("/{id}/pluggy")
    public ConexaoResponseDto pluggy(@PathVariable Long id, @RequestBody PluggyItemRequestDto dto) {
        authUsuario.exigirRecurso(PermissaoCargo.Recurso.CONEXAO_WRITE);
        return conexaoService.resposta(sincronizacaoService.conectarPluggy(id, dto));
    }

    @PostMapping("/{id}/pluggy/token")
    public ConnectTokenResponseDto token(@PathVariable Long id) {
        authUsuario.exigirRecurso(PermissaoCargo.Recurso.CONEXAO_WRITE);
        return new ConnectTokenResponseDto(sincronizacaoService.connectToken(id));
    }

    private Usuario exigirOperacaoBancaria() {
        return authUsuario.exigirRecurso(PermissaoCargo.Recurso.SYNC);
    }

    private static ProvedorBancario provedor(String valor) {
        try {
            return ProvedorBancario.de(valor);
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provedor deve ser ITAU, XP ou PLUGGY.");
        }
    }
}
