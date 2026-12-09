package com.parisdevs.api.controller;

import com.parisdevs.api.dto.FilialRequestDto;
import com.parisdevs.api.dto.FilialResponseDto;
import com.parisdevs.api.entity.Filial;
import com.parisdevs.api.mapper.FilialMapper;
import com.parisdevs.api.service.AuthUsuario;
import com.parisdevs.api.service.FilialService;
import com.parisdevs.api.service.PermissaoCargo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Filiais")
@RestController
@RequestMapping("/filiais")
public class FilialController {

    private final FilialService filialService;
    private final AuthUsuario authUsuario;

    public FilialController(FilialService filialService, AuthUsuario authUsuario) {
        this.filialService = filialService;
        this.authUsuario = authUsuario;
    }

    @Operation(summary = "Listar filiais")
    @GetMapping
    public ResponseEntity<List<FilialResponseDto>> listar() {
        authUsuario.obrigatorio();
        List<Filial> filiais = filialService.listarFiliais();
        return ResponseEntity.status(200).body(FilialMapper.toResponseDto(filiais));
    }

    @Operation(summary = "Buscar filial por id")
    @GetMapping("/{id}")
    public ResponseEntity<FilialResponseDto> buscarPorId(
            @Parameter(description = "Identificador da filial", example = "1") @PathVariable Integer id) {
        authUsuario.obrigatorio();
        Filial filial = filialService.buscarPorId(id);
        return ResponseEntity.status(200).body(FilialMapper.toResponseDto(filial));
    }

    @Operation(summary = "Cadastrar filial")
    @PostMapping
    public ResponseEntity<FilialResponseDto> cadastrar(@Valid @RequestBody FilialRequestDto filialRequestDto) {
        authUsuario.exigirRecurso(PermissaoCargo.Recurso.FILIAL_WRITE);
        Filial filial = FilialMapper.toEntity(filialRequestDto);
        Filial filialSalvo = filialService.cadastrar(filial);
        return ResponseEntity.status(201).body(FilialMapper.toResponseDto(filialSalvo));
    }

    @Operation(summary = "Atualizar filial")
    @PutMapping("/{id}")
    public ResponseEntity<FilialResponseDto> atualizar(
            @Parameter(description = "Identificador da filial", example = "1") @PathVariable Integer id,
            @Valid @RequestBody FilialRequestDto filialRequestDto) {
        authUsuario.exigirRecurso(PermissaoCargo.Recurso.FILIAL_WRITE);
        Filial filial = FilialMapper.toEntity(filialRequestDto);
        Filial filialAtualizado = filialService.atualizar(id, filial);
        return ResponseEntity.status(200).body(FilialMapper.toResponseDto(filialAtualizado));
    }

    @Operation(summary = "Excluir filial")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletar(
            @Parameter(description = "Identificador da filial", example = "1") @PathVariable Integer id) {
        authUsuario.exigirRecurso(PermissaoCargo.Recurso.FILIAL_WRITE);
        filialService.deletarPorId(id);
        return ResponseEntity.status(204).build();
    }
}
