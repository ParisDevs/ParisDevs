package com.parisdevs.api.controller;

import com.parisdevs.api.dto.ImportacaoExtratoResponse;
import com.parisdevs.api.service.ImportacaoExtratoService;
import com.webcohesion.ofx4j.io.OFXParseException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/extratos")
public class ImportacaoExtratoController {

    private static final long LIMITE_BYTES = 5L * 1024 * 1024;

    private final ImportacaoExtratoService importacaoExtratoService;

    public ImportacaoExtratoController(
            ImportacaoExtratoService importacaoExtratoService) {
        this.importacaoExtratoService = importacaoExtratoService;
    }

    @PostMapping("/previa")
    public ResponseEntity<?> previsualizar(
            @RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "idContaBancaria", required = false)
            Long idContaBancaria) {

        return executar(arquivo, idContaBancaria, false);
    }

    @PostMapping("/importar")
    public ResponseEntity<?> importar(
            @RequestParam("arquivo") MultipartFile arquivo,
            @RequestParam(value = "idContaBancaria", required = false)
            Long idContaBancaria) {

        return executar(arquivo, idContaBancaria, true);
    }

    private ResponseEntity<?> executar(
            MultipartFile arquivo,
            Long idContaBancaria,
            boolean importar) {

        ResponseEntity<?> invalido = validarArquivo(arquivo);
        if (invalido != null) {
            return invalido;
        }

        try {
            ImportacaoExtratoResponse resposta = importar
                    ? importacaoExtratoService.importar(arquivo, idContaBancaria)
                    : importacaoExtratoService.previsualizar(arquivo, idContaBancaria);

            return ResponseEntity.ok(resposta);

        } catch (OFXParseException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message",
                            "Não foi possível interpretar o arquivo OFX: "
                                    + mensagem(e)));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", mensagem(e)));

        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Erro ao ler o arquivo enviado."));

        } catch (DataIntegrityViolationException e) {
            // O rollback é automático: nada do arquivo fica gravado.
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message",
                            "Conflito ao gravar o extrato: alguma transação já existe na conta. Nada foi gravado; atualize a prévia e tente novamente."));
        }
    }

    private ResponseEntity<?> validarArquivo(MultipartFile arquivo) {

        if (arquivo == null || arquivo.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "O arquivo enviado está vazio."));
        }

        String nomeArquivo = arquivo.getOriginalFilename();

        if (nomeArquivo == null ||
                !nomeArquivo.toLowerCase().endsWith(".ofx")) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Envie um arquivo com extensão .ofx."));
        }

        if (arquivo.getSize() > LIMITE_BYTES) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "O arquivo ultrapassa o limite de 5 MB."));
        }

        return null;
    }

    private String mensagem(Exception e) {
        String texto = e.getMessage();
        return texto == null || texto.isBlank()
                ? "formato inválido."
                : texto;
    }
}
