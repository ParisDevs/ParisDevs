package com.parisdevs.api.service;

import com.parisdevs.api.dto.AssistenteChatRequestDto;
import com.parisdevs.api.dto.AssistenteMensagemDto;
import com.parisdevs.api.dto.AssistenteStatusDto;
import com.parisdevs.api.exception.AssistenteNaoConfiguradoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssistenteServiceTest {

    private AssistenteService assistenteService;

    @BeforeEach
    void setUp() {
        // Inicializa o AssistenteService sem chave em ambiente, permitindo testar cenários de não configuração e painel
        assistenteService = new AssistenteService("", "gpt-4o-mini", "", "claude-sonnet-4-5", "", "gemini-2.5-flash");
    }

    private AssistenteService criarAssistenteServiceConfigurado() {
        return new AssistenteService("sk-env-openai-123", "gpt-4o-mini", "", "claude-sonnet-4-5", "", "gemini-2.5-flash");
    }

    @Test
    void statusProvedorPadraoQuandoNuloOuBranco() {
        AssistenteStatusDto statusNulo = assistenteService.status(null);
        assertNotNull(statusNulo);
        assertEquals("openai", statusNulo.provedor());
        assertFalse(statusNulo.configurado());
        assertEquals("nenhuma", statusNulo.origem());

        AssistenteStatusDto statusBranco = assistenteService.status("   ");
        assertNotNull(statusBranco);
        assertEquals("openai", statusBranco.provedor());
        assertFalse(statusBranco.configurado());
    }

    @ParameterizedTest
    @CsvSource({
            "openai, openai",
            "OPENAI, openai",
            "claude, claude",
            "anthropic, claude",
            "gemini, gemini",
            "google, gemini"
    })
    void statusProvedoresValidosEAliases(String entrada, String esperado) {
        AssistenteStatusDto status = assistenteService.status(entrada);
        assertNotNull(status);
        assertEquals(esperado, status.provedor());
    }

    @ParameterizedTest
    @ValueSource(strings = {"desconhecido", "deepseek", "llama", "outros"})
    void statusProvedorInvalidoLancaBadRequest(String provedorInvalido) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            assistenteService.status(provedorInvalido);
        });
        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void statusComChavePainel() {
        assistenteService.definirChave("openai", "sk-proj-test-123");
        AssistenteStatusDto status = assistenteService.status("openai");
        assertTrue(status.configurado());
        assertEquals("painel", status.origem());
        assertEquals("openai", status.provedor());
    }

    @Test
    void definirChaveComValoresNulosOuVaziosLimpaPainel() {
        assistenteService.definirChave("gemini", "sk-gemini-abc");
        assertTrue(assistenteService.status("gemini").configurado());

        assistenteService.definirChave("gemini", "   ");
        AssistenteStatusDto statusVazio = assistenteService.status("gemini");
        assertFalse(statusVazio.configurado());
        assertEquals("nenhuma", statusVazio.origem());

        assistenteService.definirChave("gemini", "sk-gemini-xyz");
        assertTrue(assistenteService.status("gemini").configurado());

        assistenteService.definirChave("gemini", null);
        AssistenteStatusDto statusNulo = assistenteService.status("gemini");
        assertFalse(statusNulo.configurado());
        assertEquals("nenhuma", statusNulo.origem());
    }

    @Test
    void conversarLancaNaoConfiguradoQuandoSemChave() {
        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                null,
                null,
                List.of(new AssistenteMensagemDto("user", "Qual o saldo?"))
        );

        AssistenteNaoConfiguradoException ex = assertThrows(AssistenteNaoConfiguradoException.class, () -> {
            assistenteService.conversar(pedido);
        });
        assertNotNull(ex.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void conversarLancaBadRequestComMensagensNulasOuVazias(List<AssistenteMensagemDto> mensagens) {
        AssistenteService serviceConfigurado = criarAssistenteServiceConfigurado();
        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto("openai", null, null, mensagens);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            serviceConfigurado.conversar(pedido);
        });
        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void conversarLancaBadRequestComPedidoRealmenteNulo() {
        AssistenteService serviceConfigurado = criarAssistenteServiceConfigurado();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            serviceConfigurado.conversar(null);
        });
        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void conversarLancaBadRequestQuandoUltimaMensagemNaoForUsuario() {
        AssistenteService serviceConfigurado = criarAssistenteServiceConfigurado();
        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                null,
                null,
                List.of(new AssistenteMensagemDto("user", "Olá"),
                        new AssistenteMensagemDto("assistant", "Olá! Como posso ajudar?"))
        );

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> {
            serviceConfigurado.conversar(pedido);
        });
        assertEquals(400, ex.getStatusCode().value());
    }
}
