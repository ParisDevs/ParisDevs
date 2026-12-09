package com.parisdevs.api.controller;

import com.parisdevs.api.dto.AssistenteChatRequestDto;
import com.parisdevs.api.dto.AssistenteChatResponseDto;
import com.parisdevs.api.dto.AssistenteCredencialRequestDto;
import com.parisdevs.api.dto.AssistenteStatusDto;
import com.parisdevs.api.entity.Usuario;
import com.parisdevs.api.service.AuditoriaSegurancaService;
import com.parisdevs.api.service.AssistenteService;
import com.parisdevs.api.service.AuthUsuario;
import com.parisdevs.api.service.PermissaoCargo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Assistente")
@RestController
@RequestMapping("/assistente")
public class AssistenteController {

    private final AssistenteService assistenteService;
    private final AuthUsuario authUsuario;
    private final AuditoriaSegurancaService auditoria;

    public AssistenteController(
            AssistenteService assistenteService,
            AuthUsuario authUsuario,
            AuditoriaSegurancaService auditoria) {
        this.assistenteService = assistenteService;
        this.authUsuario = authUsuario;
        this.auditoria = auditoria;
    }

    @Operation(summary = "Saber se há chave utilizável, sem revelá-la")
    @GetMapping("/status")
    public ResponseEntity<AssistenteStatusDto> status(@RequestParam(required = false) String provedor) {
        authUsuario.obrigatorio();
        return ResponseEntity.ok(assistenteService.status(provedor));
    }

    @Operation(summary = "Guardar a chave só na memória deste processo")
    @PutMapping("/credencial")
    public ResponseEntity<AssistenteStatusDto> credencial(@RequestBody AssistenteCredencialRequestDto pedido) {
        Usuario ator = authUsuario.exigirRecurso(PermissaoCargo.Recurso.ASSISTENTE_CREDENCIAL);
        String chave = pedido == null ? "" : pedido.chave();
        String provedor = pedido == null ? null : pedido.provedor();
        AssistenteStatusDto status = assistenteService.definirChave(provedor, chave);
        auditoria.credencialAssistente(status.provedor(), ator.getId());
        return ResponseEntity.ok(status);
    }

    @Operation(summary = "Perguntar ao modelo com o prompt do agente")
    @PostMapping("/chat")
    public ResponseEntity<AssistenteChatResponseDto> chat(@RequestBody AssistenteChatRequestDto pedido) {
        Usuario ator = authUsuario.obrigatorio();
        return ResponseEntity.ok(assistenteService.conversar(pedido, ator.getId()));
    }
}
