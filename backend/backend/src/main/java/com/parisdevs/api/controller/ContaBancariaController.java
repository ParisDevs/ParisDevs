package com.parisdevs.api.controller;

import com.parisdevs.api.dto.ContaBancariaRequestDto;
import com.parisdevs.api.dto.ContaBancariaResponseDto;
import com.parisdevs.api.entity.ContaBancaria;
import com.parisdevs.api.service.PermissaoCargo;
import com.parisdevs.api.mapper.ContaBancariaMapper;
import com.parisdevs.api.service.AuthUsuario;
import com.parisdevs.api.service.ContaBancariaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

@Tag(name = "Conta Bancaria")
@RestController
@RequestMapping("/contasBancarias")
public class ContaBancariaController {

    private final ContaBancariaService contaBancariaService;
    private final AuthUsuario authUsuario;
    private final Validator validator;

    public ContaBancariaController(
            ContaBancariaService contaBancariaService,
            AuthUsuario authUsuario,
            Validator validator) {
        this.contaBancariaService = contaBancariaService;
        this.authUsuario = authUsuario;
        this.validator = validator;
    }

    @Operation(summary = "Listar contas bancárias")
    @GetMapping
    public ResponseEntity<List<ContaBancariaResponseDto>> listar() {
        authUsuario.obrigatorio();
        List<ContaBancaria> contas = contaBancariaService.listarContas();
        return ResponseEntity.status(200).body(ContaBancariaMapper.toResponseDto(contas));
    }

    @Operation(summary = "Listar contas bancárias da filial")
    @GetMapping("/{idFilial}")
    public ResponseEntity<List<ContaBancariaResponseDto>> listarPorFilial(
            @Parameter(description = "Identificador da filial", example = "1") @PathVariable Integer idFilial) {
        authUsuario.obrigatorio();
        List<ContaBancaria> contas = contaBancariaService.listarContasPorFilial(idFilial);
        return ResponseEntity.status(200).body(ContaBancariaMapper.toResponseDto(contas));
    }

    @Operation(summary = "Cadastrar conta bancária")
    @PostMapping
    public ResponseEntity<ContaBancariaResponseDto> cadastrar(@RequestBody ContaBancariaRequestDto contaBancariaRequestDto) {
        exigirGestaoConta();
        validar(contaBancariaRequestDto);
        ContaBancariaResponseDto resposta = contaBancariaService.cadastrar(contaBancariaRequestDto);
        return ResponseEntity.status(201).body(resposta);
    }

    @Operation(summary = "Atualizar conta bancária")
    @PutMapping("/{idContaBancaria}")
    public ResponseEntity<ContaBancariaResponseDto> atualizar(
            @Parameter(description = "Identificador da conta bancária", example = "1") @PathVariable Long idContaBancaria,
            @RequestBody ContaBancariaRequestDto contaBancariaRequestDto) {
        exigirGestaoConta();
        validar(contaBancariaRequestDto);
        ContaBancariaResponseDto resposta = contaBancariaService.atualizar(idContaBancaria, contaBancariaRequestDto);
        return ResponseEntity.status(200).body(resposta);
    }

    @Operation(summary = "Excluir conta bancária")
    @DeleteMapping("/{idContaBancaria}")
    public ResponseEntity<Void> deletar(
            @Parameter(description = "Identificador da conta bancária", example = "1") @PathVariable Long idContaBancaria) {
        exigirGestaoConta();
        contaBancariaService.deletar(idContaBancaria);
        return ResponseEntity.status(204).build();
    }

    private void exigirGestaoConta() {
        authUsuario.exigirRecurso(PermissaoCargo.Recurso.CONTA_WRITE);
    }

    private void validar(ContaBancariaRequestDto dto) {
        Set<ConstraintViolation<ContaBancariaRequestDto>> violacoes = validator.validate(dto);
        if (!violacoes.isEmpty()) {
            throw new ConstraintViolationException(violacoes);
        }
    }
}
