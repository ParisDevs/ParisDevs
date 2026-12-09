package com.parisdevs.api.service;

import org.mockito.Mockito;

import com.parisdevs.api.dto.AssistenteChatRequestDto;
import com.parisdevs.api.dto.AssistenteChatResponseDto;
import com.parisdevs.api.dto.AssistenteMensagemDto;
import com.parisdevs.api.dto.AssistenteStatusDto;
import com.parisdevs.api.exception.AssistenteIndisponivelException;
import com.parisdevs.api.exception.AssistenteNaoConfiguradoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssistenteServiceTest {

    private AssistenteService assistenteService;

    private final AuditoriaSegurancaService auditoria =
            Mockito.mock(AuditoriaSegurancaService.class);

    @BeforeEach
    void setUp() {
        // Inicializa o AssistenteService sem chave em ambiente, permitindo testar cenários de não configuração e painel
        assistenteService = new AssistenteService(auditoria, "", "gpt-4o-mini", "", "claude-sonnet-4-5", "", "gemini-2.5-flash");
    }

    private AssistenteService criarAssistenteServiceConfigurado() {
        return new AssistenteService(auditoria, "sk-env-openai-123", "gpt-4o-mini", "", "claude-sonnet-4-5", "", "gemini-2.5-flash");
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

    @Test
    void conversarLancaNaoConfiguradoQuandoClaudeSemChave() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "claude",
                null,
                null,
                List.of(new AssistenteMensagemDto("user", "Olá"))
        );

        // Act
        AssistenteNaoConfiguradoException excecao = assertThrows(
                AssistenteNaoConfiguradoException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertTrue(excecao.getMessage().contains("Claude"));
    }

    @Test
    void conversarLancaNaoConfiguradoQuandoGeminiSemChave() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "gemini",
                null,
                null,
                List.of(new AssistenteMensagemDto("user", "Olá"))
        );

        // Act
        AssistenteNaoConfiguradoException excecao = assertThrows(
                AssistenteNaoConfiguradoException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertTrue(excecao.getMessage().contains("Gemini"));
    }

    @Test
    void deveRetornarStatusAmbienteQuandoChaveDoPainelEstiverVazia() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-ambiente", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        // Act
        AssistenteStatusDto resultado = service.status("openai");

        // Assert
        assertTrue(resultado.configurado());
        assertEquals("ambiente", resultado.origem());
        assertEquals("openai", resultado.provedor());
    }

    @Test
    void deveRetornarRespostaQuandoOpenAiResponderComSucesso() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer chave-openai"))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Seu saldo está positivo."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Como está meu saldo?"))
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("Seu saldo está positivo.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveRetornarRespostaQuandoClaudeResponderComSucesso() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "", "gpt-4o-mini",
                "chave-claude", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.anthropic.com/v1/messages"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-api-key", "chave-claude"))
                .andRespond(withSuccess("""
                    {
                      "content": [
                        {
                          "type": "text",
                          "text": "Seu fluxo de caixa está equilibrado."
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "claude",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Como está meu fluxo de caixa?"))
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("Seu fluxo de caixa está equilibrado.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveRetornarRespostaQuandoGeminiResponderComSucesso() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "chave-gemini", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo(
                        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              {
                                "text": "As receitas superaram as despesas."
                              }
                            ]
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "gemini",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Como estão minhas finanças?"))
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("As receitas superaram as despesas.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveLancarExcecaoQuandoOpenAiResponderSemTexto() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": ""
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Como está meu saldo?"))
        );

        // Act
        AssistenteIndisponivelException excecao = assertThrows(
                AssistenteIndisponivelException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertTrue(excecao.getMessage().contains("respondeu sem texto"));
        servidor.verify();
    }

    @Test
    void deveLancarExcecaoQuandoOpenAiRetornarJsonInvalido() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withSuccess(
                        "{ JSON inválido",
                        MediaType.APPLICATION_JSON
                ));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Como está meu saldo?"))
        );

        // Act
        AssistenteIndisponivelException excecao = assertThrows(
                AssistenteIndisponivelException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertTrue(excecao.getMessage().contains("Não foi possível ler a resposta"));
        servidor.verify();
    }

    @Test
    void deveLancarExcecaoQuandoOpenAiRetornarErroHttp() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withServerError());

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Como está meu saldo?"))
        );

        // Act
        AssistenteIndisponivelException excecao = assertThrows(
                AssistenteIndisponivelException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertNotNull(excecao.getMessage());
        servidor.verify();
    }

    @Test
    void deveLancarExcecaoQuandoFalharComunicacaoComOpenAi() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(request -> {
                    throw new RuntimeException("Falha simulada de conexão");
                });

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Como está meu saldo?"))
        );

        // Act
        AssistenteIndisponivelException excecao = assertThrows(
                AssistenteIndisponivelException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertTrue(excecao.getMessage().contains("Não foi possível consultar o OpenAI"));
        servidor.verify();
    }

    @Test
    void deveLancarExcecaoQuandoPedidoNaoPossuirMensagens() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of()
        );

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertEquals(400, excecao.getStatusCode().value());
    }

    @Test
    void deveLancarExcecaoQuandoPedidoForNulo() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> service.conversar(null)
        );

        // Assert
        assertEquals(400, excecao.getStatusCode().value());
    }

    @Test
    void deveLancarExcecaoQuandoMensagemPossuirTextoVazio() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "   "))
        );

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertEquals(400, excecao.getStatusCode().value());
    }

    @Test
    void deveConverterPapelAssistantParaModelNoGemini() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "chave-gemini", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo(
                        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "chave-gemini"))
                .andExpect(content().json("""
                    {
                      "contents": [
                        {
                          "role": "user",
                          "parts": [{"text": "Olá"}]
                        },
                        {
                          "role": "model",
                          "parts": [{"text": "Olá! Como posso ajudar?"}]
                        },
                        {
                          "role": "user",
                          "parts": [{"text": "Quero consultar meu saldo"}]
                        }
                      ]
                    }
                    """))
                .andRespond(withSuccess("""
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              {"text": "Seu saldo está atualizado."}
                            ]
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "gemini",
                "Você é um assistente financeiro.",
                null,
                List.of(
                        new AssistenteMensagemDto("user", "Olá"),
                        new AssistenteMensagemDto("assistant", "Olá! Como posso ajudar?"),
                        new AssistenteMensagemDto("user", "Quero consultar meu saldo")
                )
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("Seu saldo está atualizado.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveRelancarAssistenteIndisponivelQuandoEstiverNaCausaDaExcecao() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(request -> {
                    throw new RuntimeException(
                            "Erro intermediário",
                            new AssistenteIndisponivelException("Erro interno simulado")
                    );
                });

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Como está meu saldo?"))
        );

        // Act
        AssistenteIndisponivelException excecao = assertThrows(
                AssistenteIndisponivelException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertEquals("Erro interno simulado", excecao.getMessage());
        servidor.verify();
    }

    @Test
    void devePriorizarChaveDoPainelSobreChaveDeAmbiente() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-ambiente", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        service.definirChave("openai", "chave-painel");

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer chave-painel"))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Chave do painel utilizada."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Teste de chave"))
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("Chave do painel utilizada.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveUtilizarChaveDeAmbienteQuandoChaveDoPainelEstiverVazia() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-ambiente", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        service.definirChave("openai", "");

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer chave-ambiente"))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Chave de ambiente utilizada."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(new AssistenteMensagemDto("user", "Teste de chave"))
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("Chave de ambiente utilizada.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveIgnorarMensagemNulaERemoverAssistantInicial() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                    {
                      "messages": [
                        {
                          "role": "system"
                        },
                        {
                          "role": "user",
                          "content": "Como está meu saldo?"
                        }
                      ]
                    }
                    """))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Seu saldo está atualizado."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                java.util.Arrays.asList(
                        null,
                        new AssistenteMensagemDto("assistant", "Mensagem anterior"),
                        new AssistenteMensagemDto("user", "Como está meu saldo?")
                )
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("Seu saldo está atualizado.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveIgnorarMensagemQuandoPapelForInvalido() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Mensagem válida."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(
                        new AssistenteMensagemDto("invalid", "Mensagem ignorada"),
                        new AssistenteMensagemDto("user", "Mensagem válida.")
                )
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("Mensagem válida.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveIgnorarMensagemQuandoTextoEstiverVazio() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o-mini",
                "", "claude-sonnet-4-5",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Mensagem válida."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                null,
                List.of(
                        new AssistenteMensagemDto("user", "   "),
                        new AssistenteMensagemDto("user", "Mensagem válida.")
                )
        );

        // Act
        AssistenteChatResponseDto resultado = service.conversar(pedido);

        // Assert
        assertEquals("Mensagem válida.", resultado.texto());
        servidor.verify();
    }

    @Test
    void deveEnviarContextoInformadoParaOpenAi() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(content().json("""
                    {
                      "messages": [
                        {
                          "role": "system",
                          "content": "Você é um assistente financeiro.\\n\\nUse apenas os números do contexto abaixo. Se o dado não estiver no contexto, diga que não tem esse número. Não peça nem repita chaves de API.\\n\\nContexto:\\nSaldo disponível: R$ 500,00"
                        },
                        {
                          "role": "user",
                          "content": "Qual meu saldo?"
                        }
                      ]
                    }
                    """, false))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Saldo disponível: R$ 500,00"
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "Saldo disponível: R$ 500,00",
                List.of(new AssistenteMensagemDto("user", "Qual meu saldo?"))
        );

        // Act
        AssistenteChatResponseDto resposta = service.conversar(pedido);

        // Assert
        assertEquals("Saldo disponível: R$ 500,00", resposta.texto());
        servidor.verify();
    }

    @Test
    void deveInformarQuandoContextoEstiverVazio() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(content().json("""
                    {
                      "messages": [
                        {
                          "role": "system",
                          "content": "Você é um assistente financeiro.\\n\\nUse apenas os números do contexto abaixo. Se o dado não estiver no contexto, diga que não tem esse número. Não peça nem repita chaves de API.\\n\\nContexto:\\nNenhum número deste recorte foi enviado."
                        },
                        {
                          "role": "user",
                          "content": "Qual meu saldo?"
                        }
                      ]
                    }
                    """, false))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Não tenho esse número no contexto enviado."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "   ",
                List.of(new AssistenteMensagemDto("user", "Qual meu saldo?"))
        );

        // Act
        AssistenteChatResponseDto resposta = service.conversar(pedido);

        // Assert
        assertEquals("Não tenho esse número no contexto enviado.", resposta.texto());
        servidor.verify();
    }

    @Test
    void deveLancarExcecaoQuandoOpenAiRecusarChave() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withUnauthorizedRequest());

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "",
                List.of(new AssistenteMensagemDto("user", "Qual meu saldo?"))
        );

        // Act
        AssistenteIndisponivelException excecao = assertThrows(
                AssistenteIndisponivelException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertTrue(excecao.getMessage().contains(
                "A chave do OpenAI foi recusada."
        ));
        servidor.verify();
    }

    @Test
    void deveLancarExcecaoQuandoOpenAiAtingirLimiteDeConsultas() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withTooManyRequests());

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "",
                List.of(new AssistenteMensagemDto("user", "Qual meu saldo?"))
        );

        // Act
        AssistenteIndisponivelException excecao = assertThrows(
                AssistenteIndisponivelException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertTrue(excecao.getMessage().contains(
                "O OpenAI limitou as consultas."
        ));
        servidor.verify();
    }

    @Test
    void deveLancarExcecaoQuandoOpenAiRetornarAcessoProibido() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withForbiddenRequest());

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "",
                List.of(new AssistenteMensagemDto("user", "Qual meu saldo?"))
        );

        // Act
        AssistenteIndisponivelException excecao = assertThrows(
                AssistenteIndisponivelException.class,
                () -> service.conversar(pedido)
        );

        // Assert
        assertTrue(excecao.getMessage().contains(
                "A chave do OpenAI foi recusada."
        ));
        servidor.verify();
    }

    @Test
    void deveReconhecerPapelUsuario() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(content().json("""
                    {
                      "messages": [
                        {
                          "role": "system",
                          "content": "Você é um assistente financeiro.\\n\\nUse apenas os números do contexto abaixo. Se o dado não estiver no contexto, diga que não tem esse número. Não peça nem repita chaves de API.\\n\\nContexto:\\nNenhum número deste recorte foi enviado."
                        },
                        {
                          "role": "user",
                          "content": "Qual meu saldo?"
                        }
                      ]
                    }
                    """, false))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Seu saldo é R$ 500,00."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "",
                List.of(new AssistenteMensagemDto("usuario", "Qual meu saldo?"))
        );

        // Act
        AssistenteChatResponseDto resposta = service.conversar(pedido);

        // Assert
        assertEquals("Seu saldo é R$ 500,00.", resposta.texto());
        servidor.verify();
    }

    @Test
    void deveReconhecerPapelBot() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(content().json("""
                    {
                      "messages": [
                        {
                          "role": "system",
                          "content": "Você é um assistente financeiro.\\n\\nUse apenas os números do contexto abaixo. Se o dado não estiver no contexto, diga que não tem esse número. Não peça nem repita chaves de API.\\n\\nContexto:\\nNenhum número deste recorte foi enviado."
                        },
                        {
                          "role": "user",
                          "content": "Olá!"
                        },
                        {
                          "role": "assistant",
                          "content": "Saldo consultado anteriormente."
                        },
                        {
                          "role": "user",
                          "content": "Qual meu saldo atualizado?"
                        }
                      ]
                    }
                    """, false))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Seu saldo atualizado é R$ 600,00."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "",
                List.of(
                        new AssistenteMensagemDto("user", "Olá!"),
                        new AssistenteMensagemDto("bot", "Saldo consultado anteriormente."),
                        new AssistenteMensagemDto("user", "Qual meu saldo atualizado?")
                )
        );

        // Act
        AssistenteChatResponseDto resposta = service.conversar(pedido);

        // Assert
        assertEquals("Seu saldo atualizado é R$ 600,00.", resposta.texto());
        servidor.verify();
    }

    @Test
    void deveLimitarInstrucoesAQuatroMilCaracteres() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "gpt-4o",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        String instrucoes = "A".repeat(4500);
        String instrucoesEsperadas = "A".repeat(4000);

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString(instrucoesEsperadas),
                        org.hamcrest.Matchers.not(
                                org.hamcrest.Matchers.containsString("A".repeat(4001))
                        )
                )))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Instruções processadas."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                instrucoes,
                "",
                List.of(new AssistenteMensagemDto("user", "Olá!"))
        );

        // Act
        AssistenteChatResponseDto resposta = service.conversar(pedido);

        // Assert
        assertEquals("Instruções processadas.", resposta.texto());
        servidor.verify();
    }

    @Test
    void deveUtilizarModeloPadraoQuandoValorEstiverVazio() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("gpt-4o")))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Modelo padrão utilizado."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "",
                List.of(new AssistenteMensagemDto("user", "Olá!"))
        );

        // Act
        AssistenteChatResponseDto resposta = service.conversar(pedido);

        // Assert
        assertEquals("Modelo padrão utilizado.", resposta.texto());
        servidor.verify();
    }

    @Test
    void deveUtilizarModeloInformadoQuandoValorNaoEstiverVazio() {
        // Arrange
        AssistenteService service = new AssistenteService(auditoria, 
                "chave-openai", "modelo-personalizado",
                "", "claude-3",
                "", "gemini-2.5-flash"
        );

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(service, "restClient", builder.build());

        servidor.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("modelo-personalizado")
                ))
                .andRespond(withSuccess("""
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "Modelo informado utilizado."
                          }
                        }
                      ]
                    }
                    """, MediaType.APPLICATION_JSON));

        AssistenteChatRequestDto pedido = new AssistenteChatRequestDto(
                "openai",
                "Você é um assistente financeiro.",
                "",
                List.of(new AssistenteMensagemDto("user", "Olá!"))
        );

        // Act
        AssistenteChatResponseDto resposta = service.conversar(pedido);

        // Assert
        assertEquals("Modelo informado utilizado.", resposta.texto());
        servidor.verify();
    }

}
