
package com.parisdevs.api.service;

import com.parisdevs.api.dto.SincronizacaoResponseDto;
import com.parisdevs.api.entity.ConexaoBancaria;
import com.parisdevs.api.enums.ProvedorBancario;
import com.parisdevs.api.enums.StatusConexao;
import com.parisdevs.api.exception.ConexaoNaoEncontradaException;
import com.parisdevs.api.integration.ItauAccountStatementClient;
import com.parisdevs.api.integration.PluggyClient;
import com.parisdevs.api.integration.XpDataAccessClient;
import com.parisdevs.api.repository.CapturaProvedorRepository;
import com.parisdevs.api.repository.ConexaoBancariaRepository;
import com.parisdevs.api.repository.OperacaoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.parisdevs.api.entity.ContaBancaria;
import com.parisdevs.api.entity.Operacao;
import com.parisdevs.api.entity.CapturaProvedor;
import com.parisdevs.api.enums.AmbienteConexao;
import com.parisdevs.api.enums.OrigemDados;
import com.parisdevs.api.enums.TipoOperacao;
import com.parisdevs.api.enums.TipoCaptura;
import com.parisdevs.api.entity.Filial;
import com.parisdevs.api.exception.ProvedorIndisponivelException;
import com.parisdevs.api.dto.PluggyItemRequestDto;
import com.parisdevs.api.exception.ConexaoNaoEncontradaException;
import com.parisdevs.api.exception.ProvedorIndisponivelException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SincronizacaoServiceTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ConexaoService conexaoService;

    @Mock
    private ConexaoBancariaRepository conexaoRepository;

    @Mock
    private OperacaoRepository operacaoRepository;

    @Mock
    private CapturaProvedorRepository capturaRepository;

    @Mock
    private ItauAccountStatementClient itau;

    @Mock
    private PluggyClient pluggy;

    @Mock
    private XpDataAccessClient xp;

    @InjectMocks
    private SincronizacaoService sincronizacaoService;

    @Test
    void deveSincronizarConexaoXpComPendenciasDeAutorizacao() {

        // Arrange
        Long idConexao = 1L;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.XP);

        List<String> faltas = List.of(
                "Certificado digital não configurado.",
                "CName do certificado."
        );

        when(conexaoService.buscar(idConexao)).thenReturn(conexao);
        when(xp.pendencias(conexao)).thenReturn(faltas);
        when(conexaoRepository.save(conexao)).thenReturn(conexao);

        // Act
        SincronizacaoResponseDto resposta =
                sincronizacaoService.sincronizar(
                        idConexao,
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31)
                );

        // Assert
        assertNotNull(resposta);
        assertEquals(0, resposta.novas());
        assertEquals(0, resposta.atualizadas());
        assertEquals("AGUARDANDO_AUTORIZACAO", resposta.status());
        assertEquals(
                "A XP ainda não autorizou o Data Access. Nenhum lançamento foi gerado.",
                resposta.aviso()
        );
        assertEquals(faltas, resposta.faltas());

        assertEquals(StatusConexao.AGUARDANDO_AUTORIZACAO, conexao.getStatus());
        assertEquals(String.join(" ", faltas), conexao.getUltimoErro());
        assertEquals(
                "A XP ainda não autorizou o Data Access. Nenhum lançamento foi gerado.",
                conexao.getAviso()
        );

        verify(conexaoService, times(1)).buscar(idConexao);
        verify(xp, times(1)).pendencias(conexao);
        verify(conexaoRepository, times(1)).save(conexao);

        verifyNoInteractions(itau, pluggy);
    }

    @Test
    void deveLancarExcecaoQuandoDataFinalForAnteriorADataInicial() {

        // Arrange
        Long idConexao = 1L;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.XP);

        LocalDate inicio = LocalDate.of(2026, 12, 20);
        LocalDate fim = LocalDate.of(2026, 12, 10);

        when(conexaoService.buscar(idConexao)).thenReturn(conexao);

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> sincronizacaoService.sincronizar(idConexao, inicio, fim)
        );

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, excecao.getStatusCode());
        assertEquals(
                "A data final é anterior à inicial.",
                excecao.getReason()
        );

        verify(conexaoService, times(1)).buscar(idConexao);

        verifyNoInteractions(xp, itau, pluggy, conexaoRepository);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void deveLancarExcecaoQuandoPluggyItemIdForInvalido(String pluggyItemId) {

        // Arrange
        Long idConexao = 1L;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setPluggyItemId(pluggyItemId);

        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        when(conexaoService.buscar(idConexao)).thenReturn(conexao);

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> sincronizacaoService.sincronizar(idConexao, inicio, fim)
        );

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, excecao.getStatusCode());
        assertEquals(
                "Conecte o sandbox da Pluggy antes de sincronizar.",
                excecao.getReason()
        );

        verify(conexaoService, times(1)).buscar(idConexao);

        verifyNoInteractions(
                pluggy,
                itau,
                xp,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }

    @Test
    void deveLancarExcecaoQuandoConexaoBancariaNaoExistir() {

        // Arrange
        Long idConexao = 999L;

        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        when(conexaoService.buscar(idConexao))
                .thenThrow(new ConexaoNaoEncontradaException());

        // Act
        assertThrows(
                ConexaoNaoEncontradaException.class,
                () -> sincronizacaoService.sincronizar(
                        idConexao, inicio, fim
                )
        );

        // Assert
        verify(conexaoService, times(1)).buscar(idConexao);

        verifyNoInteractions(
                xp,
                itau,
                pluggy,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }

    @ParameterizedTest
    @CsvSource(value = {
            "NULL, NULL",
            "NULL, 2026-12-31",
            "2026-12-01, NULL"
    }, nullValues = "NULL")
    void devePermitirSincronizacaoXpQuandoDatasForemNulas(
            LocalDate inicio,
            LocalDate fim
    ) {

        // Arrange
        Long idConexao = 1L;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.XP);

        List<String> faltas = List.of(
                "Certificado digital não configurado."
        );

        when(conexaoService.buscar(idConexao)).thenReturn(conexao);
        when(xp.pendencias(conexao)).thenReturn(faltas);
        when(conexaoRepository.save(conexao)).thenReturn(conexao);

        // Act
        SincronizacaoResponseDto resposta =
                sincronizacaoService.sincronizar(
                        idConexao, inicio, fim
                );

        // Assert
        assertNotNull(resposta);
        assertEquals(0, resposta.novas());
        assertEquals(0, resposta.atualizadas());

        assertEquals(
                StatusConexao.AGUARDANDO_AUTORIZACAO.name(),
                resposta.status()
        );

        assertEquals(faltas, resposta.faltas());

        verify(conexaoService, times(1)).buscar(idConexao);
        verify(xp, times(1)).pendencias(conexao);
        verify(conexaoRepository, times(1)).save(conexao);

        verifyNoInteractions(
                itau,
                pluggy,
                operacaoRepository,
                capturaRepository
        );
    }

    @Test
    void deveSincronizarConexaoPluggyComSucesso() throws Exception {

        // Arrange
        Long idConexao = 1L;
        String itemId = "item-123";
        String accountId = "account-123";

        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setNumeroConta("12345");
        conta.setSaldo(BigDecimal.ZERO);

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setAmbiente(AmbienteConexao.SANDBOX);
        conexao.setContaBancaria(conta);
        conexao.setPluggyItemId(itemId);
        conexao.setPluggyAccountId(accountId);

        JsonNode item = objectMapper.readTree("""
            {
                "id": "item-123",
                "status": "UPDATED",
                "executionStatus": "SUCCESS"
            }
            """);

        JsonNode contas = objectMapper.readTree("""
            {
                "results": [
                    {
                        "id": "account-123",
                        "type": "BANK",
                        "subtype": "CHECKING_ACCOUNT",
                        "balance": 1500.00
                    }
                ]
            }
            """);

        JsonNode transacoes = objectMapper.readTree("""
            {
                "totalPages": 1,
                "results": [
                    {
                        "id": "transacao-123",
                        "amount": 250.00,
                        "type": "CREDIT",
                        "description": "Venda restaurante",
                        "category": "Vendas",
                        "date": "2026-12-05T10:00:00"
                    }
                ]
            }
            """);

        JsonNode respostaVazia = objectMapper.readTree("""
            {
                "results": []
            }
            """);

        when(conexaoService.buscar(idConexao)).thenReturn(conexao);
        when(pluggy.item(itemId)).thenReturn(item);
        when(pluggy.contas(itemId)).thenReturn(contas);

        when(pluggy.transacoes(
                accountId,
                inicio.toString(),
                fim.toString(),
                1
        )).thenReturn(transacoes);

        when(pluggy.investimentos(itemId)).thenReturn(respostaVazia);
        when(pluggy.emprestimos(itemId)).thenReturn(respostaVazia);

        when(operacaoRepository.findByOrigemAndIdExterno(
                OrigemDados.PLUGGY,
                "transacao-123"
        )).thenReturn(Optional.empty());

        ArgumentCaptor<Operacao> operacaoCaptor =
                ArgumentCaptor.forClass(Operacao.class);

        // Act
        SincronizacaoResponseDto resposta =
                sincronizacaoService.sincronizar(
                        idConexao, inicio, fim
                );

        // Assert
        assertNotNull(resposta);
        assertEquals(1, resposta.novas());
        assertEquals(0, resposta.atualizadas());
        assertEquals("CONECTADA", resposta.status());
        assertEquals("Saldo lido de account.balance.", resposta.aviso());
        assertTrue(resposta.faltas().isEmpty());

        assertEquals(StatusConexao.CONECTADA, conexao.getStatus());
        assertEquals(accountId, conexao.getPluggyAccountId());
        assertEquals(new BigDecimal("1500.00"), conta.getSaldo());
        assertEquals("", conexao.getUltimoErro());
        assertNotNull(conexao.getUltimaSincronizacao());

        verify(operacaoRepository).save(operacaoCaptor.capture());

        Operacao operacao = operacaoCaptor.getValue();

        assertEquals("transacao-123", operacao.getIdExterno());
        assertEquals(OrigemDados.PLUGGY, operacao.getOrigem());
        assertEquals(TipoOperacao.RECEBIMENTO, operacao.getTipoOperacao());
        assertEquals(250.00, operacao.getValorOperacao(), 0.001);
        assertEquals("Venda restaurante", operacao.getRazaoSocial());
        assertEquals("Vendas", operacao.getCategoria());
        assertEquals(
                LocalDateTime.of(2026, 12, 5, 10, 0),
                operacao.getDtHora()
        );
        assertSame(conta, operacao.getContaBancaria());

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).atualizarItem(itemId);
        verify(pluggy).item(itemId);
        verify(pluggy).contas(itemId);

        verify(pluggy).transacoes(
                accountId,
                inicio.toString(),
                fim.toString(),
                1
        );

        verify(pluggy).investimentos(itemId);
        verify(pluggy).emprestimos(itemId);

        verify(capturaRepository, times(2))
                .save(any(CapturaProvedor.class));

        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(itau, xp);
    }

    @Test
    void deveSincronizarConexaoItauComSucesso() throws Exception {

        // Arrange
        Long idConexao = 1L;
        String statementId = "statement-123";

        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        String de = inicio.toString();
        String ate = fim.toString();

        AmbienteConexao ambiente = AmbienteConexao.SANDBOX;

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setAgencia("1234");
        conta.setNumeroConta("56789");
        conta.setTipoConta("CORRENTE");
        conta.setSaldo(BigDecimal.ZERO);

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.ITAU);
        conexao.setAmbiente(ambiente);
        conexao.setContaBancaria(conta);
        conexao.setDigitoVerificador("0");

        String tipo = ConexaoService.tipoItau(
                conexao.getTipoContaItau(), conta
        );

        JsonNode extrato = objectMapper.readTree("""
            {
                "pagination": {
                    "total_pages": 1
                },
                "data": [
                    {
                        "id": "itau-transacao-123",
                        "literal": {
                            "complete": "Pagamento fornecedor",
                            "shortened": "Fornecedores"
                        },
                        "amount": {
                            "value": 350.00
                        },
                        "operation": "DEBIT",
                        "date": "2026-12-05T14:30:00",
                        "counterpart": {
                            "name": "Fornecedor de alimentos"
                        }
                    }
                ]
            }
            """);

        JsonNode saldos = objectMapper.readTree("""
            {
                "data": [
                    {
                        "statementId": "statement-123",
                        "amount": {
                            "value": 2500.00
                        }
                    }
                ]
            }
            """);

        JsonNode respostaVazia = objectMapper.readTree("""
            {
                "data": []
            }
            """);

        Operacao operacaoExistente = new Operacao();
        operacaoExistente.setIdOperacao(10L);
        operacaoExistente.setIdExterno("itau-transacao-123");
        operacaoExistente.setOrigem(OrigemDados.ITAU);
        operacaoExistente.setValorOperacao(100.00);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(conexaoService.statement(conta, "0"))
                .thenReturn(statementId);

        when(itau.extrato(
                ambiente, statementId, tipo, de, ate, 1
        )).thenReturn(extrato);

        when(itau.saldos(ambiente))
                .thenReturn(saldos);

        when(itau.aplicacaoAutomatica(
                ambiente, statementId, de, ate
        )).thenReturn(respostaVazia);

        when(itau.ordensJudiciais(
                ambiente, statementId, de, ate, 1
        )).thenReturn(respostaVazia);

        when(itau.saldosInvestimento(
                ambiente, statementId, ate
        )).thenReturn(respostaVazia);

        when(itau.recebiveis(
                ambiente, statementId, de, ate
        )).thenReturn(respostaVazia);

        when(operacaoRepository.findByOrigemAndIdExterno(
                OrigemDados.ITAU,
                "itau-transacao-123"
        )).thenReturn(Optional.of(operacaoExistente));

        ArgumentCaptor<CapturaProvedor> capturaCaptor =
                ArgumentCaptor.forClass(CapturaProvedor.class);

        // Act
        SincronizacaoResponseDto resposta =
                sincronizacaoService.sincronizar(
                        idConexao, inicio, fim
                );

        // Assert
        assertNotNull(resposta);
        assertEquals(0, resposta.novas());
        assertEquals(1, resposta.atualizadas());
        assertEquals("CONECTADA", resposta.status());
        assertEquals("", resposta.aviso());
        assertTrue(resposta.faltas().isEmpty());

        assertEquals(StatusConexao.CONECTADA, conexao.getStatus());
        assertEquals(statementId, conexao.getStatementId());
        assertEquals(tipo, conexao.getTipoContaItau());
        assertEquals(new BigDecimal("2500.00"), conta.getSaldo());
        assertEquals("", conexao.getUltimoErro());
        assertNotNull(conexao.getUltimaSincronizacao());

        assertEquals(10L, operacaoExistente.getIdOperacao());
        assertEquals(OrigemDados.ITAU, operacaoExistente.getOrigem());
        assertEquals(
                TipoOperacao.PAGAMENTO,
                operacaoExistente.getTipoOperacao()
        );
        assertEquals(
                350.00,
                operacaoExistente.getValorOperacao(),
                0.001
        );
        assertEquals(
                "Fornecedor de alimentos",
                operacaoExistente.getRazaoSocial()
        );
        assertEquals(
                "Fornecedores",
                operacaoExistente.getCategoria()
        );
        assertEquals(
                LocalDateTime.of(2026, 12, 5, 14, 30),
                operacaoExistente.getDtHora()
        );
        assertSame(conta, operacaoExistente.getContaBancaria());

        verify(conexaoService).buscar(idConexao);
        verify(conexaoService).statement(conta, "0");

        verify(itau).extrato(
                ambiente, statementId, tipo, de, ate, 1
        );

        verify(itau).saldos(ambiente);

        verify(itau).aplicacaoAutomatica(
                ambiente, statementId, de, ate
        );

        verify(itau).ordensJudiciais(
                ambiente, statementId, de, ate, 1
        );

        verify(itau).saldosInvestimento(
                ambiente, statementId, ate
        );

        verify(itau).recebiveis(
                ambiente, statementId, de, ate
        );

        verify(operacaoRepository).save(same(operacaoExistente));

        verify(capturaRepository, times(6))
                .save(capturaCaptor.capture());

        List<TipoCaptura> tiposCapturados =
                capturaCaptor.getAllValues()
                        .stream()
                        .map(CapturaProvedor::getTipo)
                        .toList();

        assertEquals(
                List.of(
                        TipoCaptura.EXTRATO,
                        TipoCaptura.SALDO,
                        TipoCaptura.APLICACAO_AUTOMATICA,
                        TipoCaptura.ORDEM_JUDICIAL,
                        TipoCaptura.SALDO_INVESTIMENTO,
                        TipoCaptura.RECEBIVEL
                ),
                tiposCapturados
        );

        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(pluggy, xp);
    }

    @ParameterizedTest
    @CsvSource(value = {
            "NULL, NULL",
            "NULL, 2026-12-15",
            "2026-12-15, NULL"
    }, nullValues = "NULL")
    void deveUtilizarIntervaloDoMesAtualQuandoAlgumaDataForNula(
            LocalDate inicio,
            LocalDate fim
    ) throws Exception {

        // Arrange
        Long idConexao = 1L;
        String itemId = "item-123";
        String accountId = "account-123";

        YearMonth mesAtual = YearMonth.now();

        String inicioEsperado =
                mesAtual.atDay(1).toString();

        String fimEsperado =
                mesAtual.atEndOfMonth().toString();

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setNumeroConta("12345");
        conta.setSaldo(BigDecimal.ZERO);

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setAmbiente(AmbienteConexao.SANDBOX);
        conexao.setContaBancaria(conta);
        conexao.setPluggyItemId(itemId);
        conexao.setPluggyAccountId(accountId);

        JsonNode item = objectMapper.readTree("""
            {
                "id": "item-123",
                "status": "UPDATED",
                "executionStatus": "SUCCESS"
            }
            """);

        JsonNode contas = objectMapper.readTree("""
            {
                "results": [
                    {
                        "id": "account-123",
                        "type": "BANK",
                        "subtype": "CHECKING_ACCOUNT",
                        "balance": 1000.00
                    }
                ]
            }
            """);

        JsonNode respostaVazia = objectMapper.readTree("""
            {
                "totalPages": 1,
                "results": []
            }
            """);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.item(itemId))
                .thenReturn(item);

        when(pluggy.contas(itemId))
                .thenReturn(contas);

        when(pluggy.transacoes(
                eq(accountId),
                anyString(),
                anyString(),
                eq(1)
        )).thenReturn(respostaVazia);

        when(pluggy.investimentos(itemId))
                .thenReturn(respostaVazia);

        when(pluggy.emprestimos(itemId))
                .thenReturn(respostaVazia);

        // Act
        SincronizacaoResponseDto resposta =
                sincronizacaoService.sincronizar(
                        idConexao, inicio, fim
                );

        // Assert
        assertNotNull(resposta);
        assertEquals(0, resposta.novas());
        assertEquals(0, resposta.atualizadas());
        assertEquals("CONECTADA", resposta.status());
        assertTrue(resposta.faltas().isEmpty());

        verify(pluggy).transacoes(
                accountId,
                inicioEsperado,
                fimEsperado,
                1
        );

        verify(conexaoService).buscar(idConexao);
        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                operacaoRepository,
                itau,
                xp
        );
    }

    // Testes do método sincronizarAtivas()

    @Test
    void deveRetornarListaVaziaQuandoNaoExistiremConexoes() {

        // Arrange
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of());

        // Act
        List<SincronizacaoResponseDto> respostas =
                sincronizacaoService.sincronizarAtivas(
                        null, inicio, fim
                );

        // Assert
        assertNotNull(respostas);
        assertTrue(respostas.isEmpty());

        verify(conexaoRepository).findAllWithConta();

        verifyNoMoreInteractions(conexaoRepository);

        verifyNoInteractions(
                conexaoService,
                operacaoRepository,
                capturaRepository,
                itau,
                pluggy,
                xp
        );
    }


    @Test
    void deveSincronizarConexoesElegiveisQuandoFilialNaoForInformada() {

        // Arrange
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        ConexaoBancaria conexao1 = new ConexaoBancaria();
        conexao1.setIdConexao(1L);
        conexao1.setProvedor(ProvedorBancario.XP);
        conexao1.setStatus(StatusConexao.CONECTADA);

        ConexaoBancaria conexao2 = new ConexaoBancaria();
        conexao2.setIdConexao(2L);
        conexao2.setProvedor(ProvedorBancario.XP);
        conexao2.setStatus(StatusConexao.AGUARDANDO_AUTORIZACAO);

        List<String> faltas1 = List.of(
                "Certificado digital não configurado."
        );

        List<String> faltas2 = List.of(
                "CName do certificado."
        );

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao1, conexao2));

        when(conexaoService.buscar(1L))
                .thenReturn(conexao1);

        when(conexaoService.buscar(2L))
                .thenReturn(conexao2);

        when(xp.pendencias(conexao1))
                .thenReturn(faltas1);

        when(xp.pendencias(conexao2))
                .thenReturn(faltas2);

        // Act
        List<SincronizacaoResponseDto> respostas =
                sincronizacaoService.sincronizarAtivas(
                        null, inicio, fim
                );

        // Assert
        assertNotNull(respostas);
        assertEquals(2, respostas.size());

        assertEquals(
                "AGUARDANDO_AUTORIZACAO",
                respostas.get(0).status()
        );

        assertEquals(
                "AGUARDANDO_AUTORIZACAO",
                respostas.get(1).status()
        );

        assertEquals(faltas1, respostas.get(0).faltas());
        assertEquals(faltas2, respostas.get(1).faltas());

        verify(conexaoRepository).findAllWithConta();

        verify(conexaoService).buscar(1L);
        verify(conexaoService).buscar(2L);

        verify(xp).pendencias(conexao1);
        verify(xp).pendencias(conexao2);

        verify(conexaoRepository).save(conexao1);
        verify(conexaoRepository).save(conexao2);

        verifyNoInteractions(
                itau,
                pluggy,
                operacaoRepository,
                capturaRepository
        );
    }


    @ParameterizedTest
    @EnumSource(
            value = ProvedorBancario.class,
            names = {"ITAU", "PLUGGY"}
    )
    void deveIgnorarConexaoDesconectadaQuandoProvedorNaoForXp(
            ProvedorBancario provedor
    ) {

        // Arrange
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(1L);
        conexao.setProvedor(provedor);
        conexao.setStatus(StatusConexao.DESCONECTADA);

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao));

        // Act
        List<SincronizacaoResponseDto> respostas =
                sincronizacaoService.sincronizarAtivas(
                        null, inicio, fim
                );

        // Assert
        assertNotNull(respostas);
        assertTrue(respostas.isEmpty());

        verify(conexaoRepository).findAllWithConta();

        verifyNoMoreInteractions(conexaoRepository);

        verifyNoInteractions(
                conexaoService,
                itau,
                pluggy,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveSincronizarConexaoXpMesmoQuandoEstiverDesconectada() {

        // Arrange
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(1L);
        conexao.setProvedor(ProvedorBancario.XP);
        conexao.setStatus(StatusConexao.DESCONECTADA);

        List<String> faltas = List.of(
                "Certificado digital não configurado."
        );

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao));

        when(conexaoService.buscar(1L))
                .thenReturn(conexao);

        when(xp.pendencias(conexao))
                .thenReturn(faltas);

        // Act
        List<SincronizacaoResponseDto> respostas =
                sincronizacaoService.sincronizarAtivas(
                        null, inicio, fim
                );

        // Assert
        assertNotNull(respostas);
        assertEquals(1, respostas.size());

        assertEquals(
                "AGUARDANDO_AUTORIZACAO",
                respostas.get(0).status()
        );

        assertEquals(faltas, respostas.get(0).faltas());

        assertEquals(
                StatusConexao.AGUARDANDO_AUTORIZACAO,
                conexao.getStatus()
        );

        verify(conexaoRepository).findAllWithConta();
        verify(conexaoService).buscar(1L);
        verify(xp).pendencias(conexao);
        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                itau,
                pluggy,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveSincronizarSomenteConexoesDaFilialInformada() {

        // Arrange
        Integer idFilial = 1;

        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        Filial filial1 = mock(Filial.class);
        Filial filial2 = mock(Filial.class);

        when(filial1.getIdFilial()).thenReturn(1);
        when(filial2.getIdFilial()).thenReturn(2);

        ContaBancaria conta1 = new ContaBancaria();
        conta1.setFilial(filial1);

        ContaBancaria conta2 = new ContaBancaria();
        conta2.setFilial(filial2);

        ConexaoBancaria conexao1 = new ConexaoBancaria();
        conexao1.setIdConexao(1L);
        conexao1.setProvedor(ProvedorBancario.XP);
        conexao1.setStatus(StatusConexao.CONECTADA);
        conexao1.setContaBancaria(conta1);

        ConexaoBancaria conexao2 = new ConexaoBancaria();
        conexao2.setIdConexao(2L);
        conexao2.setProvedor(ProvedorBancario.XP);
        conexao2.setStatus(StatusConexao.CONECTADA);
        conexao2.setContaBancaria(conta2);

        List<String> faltas = List.of(
                "Certificado digital não configurado."
        );

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao1, conexao2));

        when(conexaoService.buscar(1L))
                .thenReturn(conexao1);

        when(xp.pendencias(conexao1))
                .thenReturn(faltas);

        // Act
        List<SincronizacaoResponseDto> respostas =
                sincronizacaoService.sincronizarAtivas(
                        idFilial, inicio, fim
                );

        // Assert
        assertNotNull(respostas);
        assertEquals(1, respostas.size());

        assertEquals(
                "AGUARDANDO_AUTORIZACAO",
                respostas.get(0).status()
        );

        assertEquals(faltas, respostas.get(0).faltas());

        assertEquals(
                StatusConexao.CONECTADA,
                conexao2.getStatus()
        );

        verify(conexaoRepository).findAllWithConta();

        verify(conexaoService).buscar(1L);
        verify(conexaoService, never()).buscar(2L);

        verify(xp).pendencias(conexao1);
        verify(xp, never()).pendencias(conexao2);

        verify(conexaoRepository).save(conexao1);
        verify(conexaoRepository, never()).save(conexao2);

        verifyNoInteractions(
                itau,
                pluggy,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveIgnorarConexaoQuandoPertencerAOutraFilial() {

        // Arrange
        Integer idFilial = 1;

        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        Filial filial = mock(Filial.class);

        when(filial.getIdFilial()).thenReturn(2);

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(1L);
        conexao.setProvedor(ProvedorBancario.XP);
        conexao.setStatus(StatusConexao.CONECTADA);
        conexao.setContaBancaria(conta);

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao));

        // Act
        List<SincronizacaoResponseDto> respostas =
                sincronizacaoService.sincronizarAtivas(
                        idFilial, inicio, fim
                );

        // Assert
        assertNotNull(respostas);
        assertTrue(respostas.isEmpty());

        verify(conexaoRepository).findAllWithConta();

        verifyNoMoreInteractions(conexaoRepository);

        verifyNoInteractions(
                conexaoService,
                itau,
                pluggy,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveIgnorarConexaoSemFilialQuandoFiltroForInformado() {

        // Arrange
        Integer idFilial = 1;

        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(null);

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(1L);
        conexao.setProvedor(ProvedorBancario.XP);
        conexao.setStatus(StatusConexao.CONECTADA);
        conexao.setContaBancaria(conta);

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao));

        // Act
        List<SincronizacaoResponseDto> respostas =
                sincronizacaoService.sincronizarAtivas(
                        idFilial, inicio, fim
                );

        // Assert
        assertNotNull(respostas);
        assertTrue(respostas.isEmpty());

        verify(conexaoRepository).findAllWithConta();

        verifyNoMoreInteractions(conexaoRepository);

        verifyNoInteractions(
                conexaoService,
                itau,
                pluggy,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void devePropagarExcecaoQuandoOcorrerFalhaNaSincronizacao() {

        // Arrange
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 31);

        ConexaoBancaria conexao1 = new ConexaoBancaria();
        conexao1.setIdConexao(1L);
        conexao1.setProvedor(ProvedorBancario.PLUGGY);
        conexao1.setStatus(StatusConexao.CONECTADA);
        conexao1.setPluggyItemId("item-123");

        ConexaoBancaria conexao2 = new ConexaoBancaria();
        conexao2.setIdConexao(2L);
        conexao2.setProvedor(ProvedorBancario.XP);
        conexao2.setStatus(StatusConexao.CONECTADA);

        String mensagem = "Não foi possível consultar a Pluggy.";

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao1, conexao2));

        when(conexaoService.buscar(1L))
                .thenReturn(conexao1);

        when(pluggy.atualizarItem("item-123"))
                .thenThrow(
                        new ProvedorIndisponivelException(mensagem)
                );

        // Act
        ProvedorIndisponivelException excecao = assertThrows(
                ProvedorIndisponivelException.class,
                () -> sincronizacaoService.sincronizarAtivas(
                        null, inicio, fim
                )
        );

        // Assert
        assertEquals(mensagem, excecao.getMessage());

        verify(conexaoRepository).findAllWithConta();

        verify(conexaoService).buscar(1L);
        verify(conexaoService, never()).buscar(2L);

        verify(pluggy).atualizarItem("item-123");

        verifyNoMoreInteractions(pluggy, conexaoRepository);

        verifyNoInteractions(
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }

    // Testes do método conectarPluggy()

    @ParameterizedTest
    @EnumSource(
            value = ProvedorBancario.class,
            names = {"ITAU", "XP"}
    )
    void deveLancarExcecaoAoConectarProvedorDiferenteDePluggy(
            ProvedorBancario provedor
    ) {

        // Arrange
        Long idConexao = 1L;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(provedor);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> sincronizacaoService.conectarPluggy(
                        idConexao, null
                )
        );

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, excecao.getStatusCode());
        assertEquals(
                "Esta conexão não é Open Finance.",
                excecao.getReason()
        );

        verify(conexaoService).buscar(idConexao);

        verifyNoInteractions(
                pluggy,
                itau,
                xp,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveLancarExcecaoAoConectarPluggyComConexaoInexistente() {

        // Arrange
        Long idConexao = 999L;

        when(conexaoService.buscar(idConexao))
                .thenThrow(new ConexaoNaoEncontradaException());

        // Act
        assertThrows(
                ConexaoNaoEncontradaException.class,
                () -> sincronizacaoService.conectarPluggy(
                        idConexao, null
                )
        );

        // Assert
        verify(conexaoService).buscar(idConexao);

        verifyNoInteractions(
                pluggy,
                itau,
                xp,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveConectarPluggyComUsuarioESenha() throws Exception {

        // Arrange
        Long idConexao = 1L;
        int conectorId = 100;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setStatus(StatusConexao.DESCONECTADA);
        conexao.setUltimoErro("Erro anterior.");

        PluggyItemRequestDto pedido = mock(PluggyItemRequestDto.class);

        when(pedido.usuario()).thenReturn("usuario-teste");
        when(pedido.senha()).thenReturn("senha-teste");
        when(pedido.mfa()).thenReturn("123456");
        when(pedido.cpf()).thenReturn("");

        JsonNode item = objectMapper.readTree("""
            {
                "id": "item-123",
                "executionStatus": "SUCCESS",
                "status": "UPDATED"
            }
            """);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.conectorSandbox(false))
                .thenReturn(conectorId);

        when(pluggy.criarItem(
                conectorId,
                "usuario-teste",
                "senha-teste",
                "123456",
                ""
        )).thenReturn(item);

        when(conexaoRepository.save(conexao))
                .thenReturn(conexao);

        // Act
        ConexaoBancaria resposta =
                sincronizacaoService.conectarPluggy(
                        idConexao, pedido
                );

        // Assert
        assertNotNull(resposta);
        assertSame(conexao, resposta);
        assertEquals("item-123", resposta.getPluggyItemId());
        assertEquals("SUCCESS", resposta.getPluggyExecutionStatus());
        assertEquals(StatusConexao.SINCRONIZANDO, resposta.getStatus());
        assertEquals("", resposta.getUltimoErro());

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).conectorSandbox(false);

        verify(pluggy).criarItem(
                conectorId,
                "usuario-teste",
                "senha-teste",
                "123456",
                ""
        );

        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveConectarPluggyComCpfUtilizandoOpenFinance() throws Exception {

        // Arrange
        Long idConexao = 1L;
        int conectorId = 200;
        String cpf = "12345678900";

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);

        PluggyItemRequestDto pedido = mock(PluggyItemRequestDto.class);

        when(pedido.cpf()).thenReturn(cpf);

        JsonNode item = objectMapper.readTree("""
            {
                "id": "item-open-finance",
                "executionStatus": "PENDING"
            }
            """);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.conectorSandbox(true))
                .thenReturn(conectorId);

        when(pluggy.criarItem(
                conectorId, null, null, null, cpf
        )).thenReturn(item);

        when(conexaoRepository.save(conexao))
                .thenReturn(conexao);

        // Act
        ConexaoBancaria resposta =
                sincronizacaoService.conectarPluggy(
                        idConexao, pedido
                );

        // Assert
        assertNotNull(resposta);
        assertSame(conexao, resposta);
        assertEquals("item-open-finance", resposta.getPluggyItemId());
        assertEquals("PENDING", resposta.getPluggyExecutionStatus());
        assertEquals(StatusConexao.SINCRONIZANDO, resposta.getStatus());
        assertEquals("", resposta.getUltimoErro());

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).conectorSandbox(true);

        verify(pluggy).criarItem(
                conectorId, null, null, null, cpf
        );

        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveConectarPluggyQuandoPedidoForNulo() throws Exception {

        // Arrange
        Long idConexao = 1L;
        int conectorId = 100;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);

        JsonNode item = objectMapper.readTree("""
            {
                "id": "item-123",
                "executionStatus": "PENDING"
            }
            """);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.conectorSandbox(false))
                .thenReturn(conectorId);

        when(pluggy.criarItem(
                conectorId, "", "", "", ""
        )).thenReturn(item);

        when(conexaoRepository.save(conexao))
                .thenReturn(conexao);

        // Act
        ConexaoBancaria resposta =
                sincronizacaoService.conectarPluggy(
                        idConexao, null
                );

        // Assert
        assertNotNull(resposta);
        assertSame(conexao, resposta);
        assertEquals("item-123", resposta.getPluggyItemId());
        assertEquals("PENDING", resposta.getPluggyExecutionStatus());
        assertEquals(StatusConexao.SINCRONIZANDO, resposta.getStatus());

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).conectorSandbox(false);
        verify(pluggy).criarItem(conectorId, "", "", "", "");
        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void deveUtilizarSandboxConvencionalQuandoCpfForInvalido(
            String cpf
    ) throws Exception {

        // Arrange
        Long idConexao = 1L;
        int conectorId = 100;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);

        PluggyItemRequestDto pedido = mock(PluggyItemRequestDto.class);

        when(pedido.cpf()).thenReturn(cpf);

        JsonNode item = objectMapper.readTree("""
            {
                "id": "item-123",
                "executionStatus": "SUCCESS"
            }
            """);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.conectorSandbox(false))
                .thenReturn(conectorId);

        when(pluggy.criarItem(
                conectorId, null, null, null, cpf
        )).thenReturn(item);

        when(conexaoRepository.save(conexao))
                .thenReturn(conexao);

        // Act
        ConexaoBancaria resposta =
                sincronizacaoService.conectarPluggy(
                        idConexao, pedido
                );

        // Assert
        assertNotNull(resposta);
        assertEquals("item-123", resposta.getPluggyItemId());
        assertEquals(StatusConexao.SINCRONIZANDO, resposta.getStatus());

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).conectorSandbox(false);
        verify(pluggy, never()).conectorSandbox(true);

        verify(pluggy).criarItem(
                conectorId, null, null, null, cpf
        );

        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"id\": null}",
            "{\"id\": \"\"}",
            "{\"id\": \"   \"}"
    })
    void deveLancarExcecaoQuandoPluggyNaoRetornarItemIdValido(
            String json
    ) throws Exception {

        // Arrange
        Long idConexao = 1L;
        int conectorId = 100;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setStatus(StatusConexao.DESCONECTADA);

        JsonNode item = objectMapper.readTree(json);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.conectorSandbox(false))
                .thenReturn(conectorId);

        when(pluggy.criarItem(
                conectorId, "", "", "", ""
        )).thenReturn(item);

        // Act
        ProvedorIndisponivelException excecao = assertThrows(
                ProvedorIndisponivelException.class,
                () -> sincronizacaoService.conectarPluggy(
                        idConexao, null
                )
        );

        // Assert
        assertEquals(
                "A Pluggy não devolveu o item da conexão.",
                excecao.getMessage()
        );

        assertNull(conexao.getPluggyItemId());
        assertEquals(
                StatusConexao.DESCONECTADA,
                conexao.getStatus()
        );

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).conectorSandbox(false);
        verify(pluggy).criarItem(conectorId, "", "", "", "");

        verifyNoInteractions(
                conexaoRepository,
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @ParameterizedTest
    @ValueSource(strings = {
            "{\"id\":\"item-123\",\"status\":\"UPDATED\"}",
            "{\"id\":\"item-123\",\"executionStatus\":null,\"status\":\"UPDATED\"}",
            "{\"id\":\"item-123\",\"executionStatus\":\"\",\"status\":\"UPDATED\"}",
            "{\"id\":\"item-123\",\"executionStatus\":\"   \",\"status\":\"UPDATED\"}"
    })
    void deveUtilizarStatusQuandoExecutionStatusForInvalido(
            String json
    ) throws Exception {

        // Arrange
        Long idConexao = 1L;
        int conectorId = 100;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);

        JsonNode item = objectMapper.readTree(json);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.conectorSandbox(false))
                .thenReturn(conectorId);

        when(pluggy.criarItem(
                conectorId, "", "", "", ""
        )).thenReturn(item);

        when(conexaoRepository.save(conexao))
                .thenReturn(conexao);

        // Act
        ConexaoBancaria resposta =
                sincronizacaoService.conectarPluggy(
                        idConexao, null
                );

        // Assert
        assertNotNull(resposta);
        assertEquals("item-123", resposta.getPluggyItemId());
        assertEquals("UPDATED", resposta.getPluggyExecutionStatus());
        assertEquals(StatusConexao.SINCRONIZANDO, resposta.getStatus());
        assertEquals("", resposta.getUltimoErro());

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).conectorSandbox(false);
        verify(pluggy).criarItem(conectorId, "", "", "", "");
        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void devePropagarExcecaoQuandoFalharAoBuscarConectorPluggy() {

        // Arrange
        Long idConexao = 1L;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setStatus(StatusConexao.DESCONECTADA);

        String mensagem = "Conector sandbox indisponível.";

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.conectorSandbox(false))
                .thenThrow(
                        new ProvedorIndisponivelException(mensagem)
                );

        // Act
        ProvedorIndisponivelException excecao = assertThrows(
                ProvedorIndisponivelException.class,
                () -> sincronizacaoService.conectarPluggy(
                        idConexao, null
                )
        );

        // Assert
        assertEquals(mensagem, excecao.getMessage());
        assertNull(conexao.getPluggyItemId());
        assertEquals(
                StatusConexao.DESCONECTADA,
                conexao.getStatus()
        );

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).conectorSandbox(false);

        verifyNoMoreInteractions(pluggy);

        verifyNoInteractions(
                conexaoRepository,
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void devePropagarExcecaoQuandoFalharAoCriarItemPluggy() {

        // Arrange
        Long idConexao = 1L;
        int conectorId = 100;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setStatus(StatusConexao.DESCONECTADA);

        String mensagem = "Não foi possível criar o item.";

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.conectorSandbox(false))
                .thenReturn(conectorId);

        when(pluggy.criarItem(
                conectorId, "", "", "", ""
        )).thenThrow(
                new ProvedorIndisponivelException(mensagem)
        );

        // Act
        ProvedorIndisponivelException excecao = assertThrows(
                ProvedorIndisponivelException.class,
                () -> sincronizacaoService.conectarPluggy(
                        idConexao, null
                )
        );

        // Assert
        assertEquals(mensagem, excecao.getMessage());
        assertNull(conexao.getPluggyItemId());
        assertEquals(
                StatusConexao.DESCONECTADA,
                conexao.getStatus()
        );

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).conectorSandbox(false);
        verify(pluggy).criarItem(conectorId, "", "", "", "");

        verifyNoMoreInteractions(pluggy);

        verifyNoInteractions(
                conexaoRepository,
                itau,
                xp,
                operacaoRepository,
                capturaRepository
        );
    }

    // Testes do método connectToken()

    @Test
    void deveRetornarConnectTokenParaConexaoPluggy() {

        // Arrange
        Long idConexao = 1L;
        String itemId = "item-123";
        String tokenEsperado = "connect-token-123";

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setPluggyItemId(itemId);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.connectToken(itemId))
                .thenReturn(tokenEsperado);

        // Act
        String resposta = sincronizacaoService.connectToken(idConexao);

        // Assert
        assertNotNull(resposta);
        assertEquals(tokenEsperado, resposta);

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).connectToken(itemId);

        verifyNoInteractions(
                itau,
                xp,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }


    @ParameterizedTest
    @EnumSource(
            value = ProvedorBancario.class,
            names = {"ITAU", "XP"}
    )
    void deveLancarExcecaoAoSolicitarTokenDeProvedorDiferenteDePluggy(
            ProvedorBancario provedor
    ) {

        // Arrange
        Long idConexao = 1L;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(provedor);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> sincronizacaoService.connectToken(idConexao)
        );

        // Assert
        assertEquals(
                HttpStatus.BAD_REQUEST,
                excecao.getStatusCode()
        );

        assertEquals(
                "Connect token é da conexão Open Finance.",
                excecao.getReason()
        );

        verify(conexaoService).buscar(idConexao);

        verifyNoInteractions(
                pluggy,
                itau,
                xp,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void deveLancarExcecaoAoSolicitarTokenDeConexaoInexistente() {

        // Arrange
        Long idConexao = 999L;

        when(conexaoService.buscar(idConexao))
                .thenThrow(new ConexaoNaoEncontradaException());

        // Act
        assertThrows(
                ConexaoNaoEncontradaException.class,
                () -> sincronizacaoService.connectToken(idConexao)
        );

        // Assert
        verify(conexaoService).buscar(idConexao);

        verifyNoInteractions(
                pluggy,
                itau,
                xp,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }


    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void deveSolicitarConnectTokenQuandoItemIdNaoEstiverPreenchido(
            String itemId
    ) {

        // Arrange
        Long idConexao = 1L;
        String tokenEsperado = "connect-token-123";

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setPluggyItemId(itemId);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.connectToken(itemId))
                .thenReturn(tokenEsperado);

        // Act
        String resposta = sincronizacaoService.connectToken(idConexao);

        // Assert
        assertNotNull(resposta);
        assertEquals(tokenEsperado, resposta);

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).connectToken(itemId);

        verifyNoInteractions(
                itau,
                xp,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }


    @Test
    void devePropagarExcecaoQuandoFalharAoGerarConnectToken() {

        // Arrange
        Long idConexao = 1L;
        String itemId = "item-123";

        String mensagem =
                "A Pluggy não devolveu o connect token.";

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(idConexao);
        conexao.setProvedor(ProvedorBancario.PLUGGY);
        conexao.setPluggyItemId(itemId);

        when(conexaoService.buscar(idConexao))
                .thenReturn(conexao);

        when(pluggy.connectToken(itemId))
                .thenThrow(
                        new ProvedorIndisponivelException(mensagem)
                );

        // Act
        ProvedorIndisponivelException excecao = assertThrows(
                ProvedorIndisponivelException.class,
                () -> sincronizacaoService.connectToken(idConexao)
        );

        // Assert
        assertEquals(mensagem, excecao.getMessage());

        verify(conexaoService).buscar(idConexao);
        verify(pluggy).connectToken(itemId);

        verifyNoInteractions(
                itau,
                xp,
                conexaoRepository,
                operacaoRepository,
                capturaRepository
        );
    }

    private ConexaoBancaria criarConexaoParaCobertura(
            ProvedorBancario provedor
    ) {
        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setNumeroConta("12345");
        conta.setAgencia("1234");
        conta.setTipoConta("CORRENTE");
        conta.setSaldo(new BigDecimal("500.00"));

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(1L);
        conexao.setProvedor(provedor);
        conexao.setAmbiente(AmbienteConexao.SANDBOX);
        conexao.setStatus(StatusConexao.CONECTADA);
        conexao.setContaBancaria(conta);
        conexao.setDigitoVerificador("0");

        if (provedor == ProvedorBancario.PLUGGY) {
            conexao.setPluggyItemId("item-123");
        }

        return conexao;
    }

    private SincronizacaoResponseDto executarSincronizacaoParaCobertura() {
        return sincronizacaoService.sincronizar(
                1L,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31)
        );
    }

    private void prepararPluggyParaCobertura(
            ConexaoBancaria conexao,
            String jsonContas
    ) throws Exception {

        when(conexaoService.buscar(1L))
                .thenReturn(conexao);

        when(pluggy.item("item-123"))
                .thenReturn(objectMapper.readTree("""
                    {
                        "executionStatus": "SUCCESS",
                        "status": "UPDATED"
                    }
                    """));

        when(pluggy.contas("item-123"))
                .thenReturn(objectMapper.readTree(jsonContas));
    }

    private void prepararProdutosPluggyParaCobertura()
            throws Exception {

        JsonNode vazio = objectMapper.readTree("""
            {"results":[]}
            """);

        when(pluggy.investimentos("item-123"))
                .thenReturn(vazio);

        when(pluggy.emprestimos("item-123"))
                .thenReturn(vazio);
    }

    private String prepararItauParaCobertura(
            ConexaoBancaria conexao
    ) {
        when(conexaoService.buscar(1L))
                .thenReturn(conexao);

        when(conexaoService.statement(
                conexao.getContaBancaria(), "0"
        )).thenReturn("statement-123");

        return ConexaoService.tipoItau(
                conexao.getTipoContaItau(),
                conexao.getContaBancaria()
        );
    }

    private void prepararProdutosItauParaCobertura()
            throws Exception {

        JsonNode vazio = objectMapper.readTree("""
            {"data":[]}
            """);

        when(itau.aplicacaoAutomatica(
                AmbienteConexao.SANDBOX,
                "statement-123",
                "2026-12-01",
                "2026-12-31"
        )).thenReturn(vazio);

        when(itau.ordensJudiciais(
                AmbienteConexao.SANDBOX,
                "statement-123",
                "2026-12-01",
                "2026-12-31",
                1
        )).thenReturn(vazio);

        when(itau.saldosInvestimento(
                AmbienteConexao.SANDBOX,
                "statement-123",
                "2026-12-31"
        )).thenReturn(vazio);

        when(itau.recebiveis(
                AmbienteConexao.SANDBOX,
                "statement-123",
                "2026-12-01",
                "2026-12-31"
        )).thenReturn(vazio);
    }

    @Test
    void deveRetornarErroQuandoExecucaoPluggyFalhar()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        when(conexaoService.buscar(1L))
                .thenReturn(conexao);

        when(pluggy.item("item-123"))
                .thenReturn(objectMapper.readTree("""
                    {
                        "executionStatus": "ERROR",
                        "status": "ERROR"
                    }
                    """));

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("ERRO", resposta.status());
        assertEquals("ERROR", resposta.aviso());
        assertEquals(0, resposta.novas());
        assertEquals(0, resposta.atualizadas());

        assertEquals(StatusConexao.ERRO, conexao.getStatus());
        assertEquals("ERROR", conexao.getUltimoErro());
        assertEquals("ERROR", conexao.getPluggyExecutionStatus());

        verify(pluggy).atualizarItem("item-123");
        verify(pluggy).item("item-123");
        verify(pluggy, never()).contas(anyString());
        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                operacaoRepository, capturaRepository, itau, xp
        );
    }


    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "WAITING", "UPDATING", ""})
    void deveManterConexaoSincronizandoQuandoPluggyNaoConcluir(
            String status
    ) throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        ObjectNode item = objectMapper.createObjectNode();
        item.put("executionStatus", status);
        item.put("status", status);

        when(conexaoService.buscar(1L))
                .thenReturn(conexao);

        when(pluggy.item("item-123"))
                .thenReturn(item);

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("SINCRONIZANDO", resposta.status());
        assertEquals(0, resposta.novas());
        assertEquals(0, resposta.atualizadas());

        String erroEsperado = status.isBlank()
                ? "A Pluggy ainda não concluiu a execução."
                : status;

        assertEquals(erroEsperado, resposta.aviso());
        assertEquals(erroEsperado, conexao.getUltimoErro());
        assertEquals(
                StatusConexao.SINCRONIZANDO,
                conexao.getStatus()
        );

        verify(pluggy).atualizarItem("item-123");
        verify(pluggy, times(6)).item("item-123");
        verify(pluggy, never()).contas(anyString());
        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                operacaoRepository, capturaRepository
        );
    }


    @Test
    void deveAguardarQuandoStatusGeralAindaEstiverPendente()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        JsonNode pendente = objectMapper.readTree("""
            {
                "executionStatus": "ERROR",
                "status": "PENDING"
            }
            """);

        JsonNode finalizado = objectMapper.readTree("""
            {
                "executionStatus": "ERROR",
                "status": "ERROR"
            }
            """);

        when(conexaoService.buscar(1L))
                .thenReturn(conexao);

        when(pluggy.item("item-123"))
                .thenReturn(pendente, finalizado);

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("ERRO", resposta.status());
        assertEquals("ERROR", resposta.aviso());

        verify(pluggy, times(2)).item("item-123");
        verify(pluggy, never()).contas(anyString());
        verify(conexaoRepository).save(conexao);
    }


    @Test
    void devePreservarInterrupcaoDuranteEsperaDaPluggy()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        JsonNode item = objectMapper.readTree("""
            {
                "executionStatus": "PENDING",
                "status": "PENDING"
            }
            """);

        when(conexaoService.buscar(1L))
                .thenReturn(conexao);

        when(pluggy.item("item-123"))
                .thenReturn(item);

        try {
            // Act
            Thread.currentThread().interrupt();

            SincronizacaoResponseDto resposta =
                    executarSincronizacaoParaCobertura();

            // Assert
            assertEquals("SINCRONIZANDO", resposta.status());
            assertTrue(Thread.currentThread().isInterrupted());

            verify(pluggy).item("item-123");
            verify(pluggy, never()).contas(anyString());
            verify(conexaoRepository).save(conexao);

        } finally {
            Thread.interrupted();
        }
    }


    @Test
    void deveReconhecerStatusUpdatedComoSucesso()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        when(conexaoService.buscar(1L))
                .thenReturn(conexao);

        when(pluggy.item("item-123"))
                .thenReturn(objectMapper.readTree("""
                    {"status":"UPDATED"}
                    """));

        when(pluggy.contas("item-123"))
                .thenReturn(objectMapper.readTree("""
                    {"results":[]}
                    """));

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("ERRO", resposta.status());

        assertEquals(
                "A Pluggy não devolveu conta para este item.",
                resposta.aviso()
        );

        verify(pluggy).contas("item-123");
        verify(conexaoRepository).save(conexao);
        verifyNoInteractions(operacaoRepository);
    }

    @Test
    void deveRetornarErroQuandoPluggyNaoRetornarContas()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        prepararPluggyParaCobertura(
                conexao,
                """
                {"results":[]}
                """
        );

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("ERRO", resposta.status());

        assertEquals(
                "A Pluggy não devolveu conta para este item.",
                resposta.aviso()
        );

        assertEquals(StatusConexao.ERRO, conexao.getStatus());

        verify(pluggy).contas("item-123");
        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(
                operacaoRepository, capturaRepository
        );
    }


    @Test
    void deveEscolherContaPeloIdPluggyJaCadastrado()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        conexao.setPluggyAccountId("account-2");

        prepararPluggyParaCobertura(conexao, """
            {
                "results": [
                    {"id":"account-1","balance":100},
                    {"id":"account-2","balance":200}
                ]
            }
            """);

        when(pluggy.transacoes(
                "account-2", "2026-12-01", "2026-12-31", 1
        )).thenReturn(objectMapper.readTree("""
            {"results":[]}
            """));

        prepararProdutosPluggyParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("CONECTADA", resposta.status());
        assertEquals("account-2", conexao.getPluggyAccountId());

        assertEquals(
                new BigDecimal("200.00"),
                conexao.getContaBancaria().getSaldo()
        );

        verify(pluggy).transacoes(
                "account-2", "2026-12-01", "2026-12-31", 1
        );

        verify(conexaoRepository).save(conexao);
    }


    @Test
    void deveEscolherContaPeloNumeroBancario()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        conexao.setPluggyAccountId("id-antigo");
        conexao.getContaBancaria().setNumeroConta("12345-6");

        prepararPluggyParaCobertura(conexao, """
            {
                "results": [
                    {
                        "id":"cartao",
                        "type":"CREDIT"
                    },
                    {
                        "id":"outra-conta",
                        "type":"BANK",
                        "subtype":"CHECKING_ACCOUNT",
                        "bankData":{
                            "transferNumber":"99999"
                        }
                    },
                    {
                        "id":"conta-correta",
                        "type":"BANK",
                        "balance":1500,
                        "bankData":{
                            "transferNumber":"12345-6"
                        }
                    }
                ]
            }
            """);

        when(pluggy.transacoes(
                "conta-correta", "2026-12-01", "2026-12-31", 1
        )).thenReturn(objectMapper.readTree("""
            {"results":[]}
            """));

        prepararProdutosPluggyParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("CONECTADA", resposta.status());

        assertEquals(
                "conta-correta",
                conexao.getPluggyAccountId()
        );

        assertEquals(
                new BigDecimal("1500.00"),
                conexao.getContaBancaria().getSaldo()
        );

        verify(pluggy).transacoes(
                "conta-correta", "2026-12-01", "2026-12-31", 1
        );
    }


    @ParameterizedTest
    @NullAndEmptySource
    void devePriorizarPrimeiraContaCorrenteQuandoNumeroNaoExistir(
            String numeroConta
    ) throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        conexao.getContaBancaria().setNumeroConta(numeroConta);

        prepararPluggyParaCobertura(conexao, """
            {
                "results": [
                    {
                        "id":"poupanca",
                        "type":"BANK",
                        "subtype":"SAVINGS_ACCOUNT"
                    },
                    {
                        "id":"corrente-1",
                        "type":"BANK",
                        "subtype":"CHECKING_ACCOUNT"
                    },
                    {
                        "id":"corrente-2",
                        "type":"BANK",
                        "subtype":"CHECKING_ACCOUNT"
                    }
                ]
            }
            """);

        when(pluggy.transacoes(
                "corrente-1", "2026-12-01", "2026-12-31", 1
        )).thenReturn(objectMapper.readTree("""
            {"results":[]}
            """));

        prepararProdutosPluggyParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("CONECTADA", resposta.status());

        assertEquals(
                "corrente-1",
                conexao.getPluggyAccountId()
        );

        assertEquals(
                new BigDecimal("500.00"),
                conexao.getContaBancaria().getSaldo()
        );

        verify(pluggy).transacoes(
                "corrente-1", "2026-12-01", "2026-12-31", 1
        );
    }


    @Test
    void deveEscolherPrimeiraContaQuandoNaoHouverContaCorrente()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        prepararPluggyParaCobertura(conexao, """
            {
                "results": [
                    {
                        "id":"primeira-conta",
                        "type":"BANK",
                        "subtype":"SAVINGS_ACCOUNT"
                    },
                    {
                        "id":"segunda-conta",
                        "type":"BANK",
                        "subtype":"SAVINGS_ACCOUNT"
                    }
                ]
            }
            """);

        when(pluggy.transacoes(
                "primeira-conta", "2026-12-01", "2026-12-31", 1
        )).thenReturn(objectMapper.readTree("""
            {"results":[]}
            """));

        prepararProdutosPluggyParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("CONECTADA", resposta.status());

        assertEquals(
                "primeira-conta",
                conexao.getPluggyAccountId()
        );

        verify(pluggy).transacoes(
                "primeira-conta", "2026-12-01", "2026-12-31", 1
        );
    }

    @Test
    void deveLimitarConsultaPluggyA20Paginas()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        prepararPluggyParaCobertura(conexao, """
            {
                "results":[
                    {"id":"account-123","type":"BANK"}
                ]
            }
            """);

        when(pluggy.transacoes(
                eq("account-123"),
                eq("2026-12-01"),
                eq("2026-12-31"),
                anyInt()
        )).thenAnswer(invocacao -> {

            int pagina = invocacao.getArgument(3);

            return objectMapper.readTree("""
                {
                    "results":[
                        {
                            "id":"transacao-%d",
                            "amount":100,
                            "type":"CREDIT",
                            "description":"Venda",
                            "date":"2026-12-05T10:00:00"
                        }
                    ]
                }
                """.formatted(pagina));
        });

        when(operacaoRepository.findByOrigemAndIdExterno(
                eq(OrigemDados.PLUGGY), anyString()
        )).thenReturn(Optional.empty());

        prepararProdutosPluggyParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals(20, resposta.novas());
        assertEquals(0, resposta.atualizadas());
        assertEquals("CONECTADA", resposta.status());

        verify(pluggy, times(20)).transacoes(
                eq("account-123"),
                eq("2026-12-01"),
                eq("2026-12-31"),
                anyInt()
        );

        verify(pluggy, never()).transacoes(
                "account-123", "2026-12-01", "2026-12-31", 21
        );

        verify(operacaoRepository, times(20))
                .save(any(Operacao.class));
    }


    @Test
    void deveContinuarSincronizacaoQuandoCapturaPluggyFalhar()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.PLUGGY);

        prepararPluggyParaCobertura(conexao, """
            {
                "results":[
                    {"id":"account-123","type":"BANK"}
                ]
            }
            """);

        JsonNode vazio = objectMapper.readTree("""
            {"results":[]}
            """);

        when(pluggy.transacoes(
                "account-123", "2026-12-01", "2026-12-31", 1
        )).thenReturn(vazio);

        when(pluggy.investimentos("item-123"))
                .thenThrow(new ProvedorIndisponivelException(
                        "Investimentos indisponíveis."
                ));

        when(pluggy.emprestimos("item-123"))
                .thenReturn(vazio);

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("CONECTADA", resposta.status());
        assertEquals(0, resposta.novas());
        assertEquals(0, resposta.atualizadas());

        ArgumentCaptor<CapturaProvedor> captor =
                ArgumentCaptor.forClass(CapturaProvedor.class);

        verify(capturaRepository).save(captor.capture());

        assertEquals(
                TipoCaptura.EMPRESTIMO,
                captor.getValue().getTipo()
        );

        verify(pluggy).investimentos("item-123");
        verify(pluggy).emprestimos("item-123");
        verify(conexaoRepository).save(conexao);
    }

    @Test
    void deveGuardarExtratoItauQuandoEsquemaNaoForReconhecido()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.ITAU);

        String tipo = prepararItauParaCobertura(conexao);

        JsonNode extrato = objectMapper.readTree("""
            {
                "data":[
                    {"campoDesconhecido":"valor"}
                ]
            }
            """);

        when(itau.extrato(
                AmbienteConexao.SANDBOX,
                "statement-123",
                tipo,
                "2026-12-01",
                "2026-12-31",
                1
        )).thenReturn(extrato);

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("ERRO", resposta.status());
        assertEquals(0, resposta.novas());
        assertEquals(0, resposta.atualizadas());

        assertEquals(
                StatusConexao.ERRO,
                conexao.getStatus()
        );

        assertEquals(
                conexao.getAviso(),
                conexao.getUltimoErro()
        );

        ArgumentCaptor<CapturaProvedor> captor =
                ArgumentCaptor.forClass(CapturaProvedor.class);

        verify(capturaRepository).save(captor.capture());

        assertEquals(
                TipoCaptura.EXTRATO,
                captor.getValue().getTipo()
        );

        assertEquals(
                extrato.toString(),
                captor.getValue().getPayload()
        );

        verify(itau, never()).saldos(any());
        verify(conexaoRepository).save(conexao);

        verifyNoInteractions(operacaoRepository);
    }


    @Test
    void deveManterSaldoLocalQuandoItauNaoRetornarSaldo()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.ITAU);

        String tipo = prepararItauParaCobertura(conexao);

        JsonNode vazio = objectMapper.readTree("""
            {"data":[]}
            """);

        when(itau.extrato(
                AmbienteConexao.SANDBOX,
                "statement-123",
                tipo,
                "2026-12-01",
                "2026-12-31",
                1
        )).thenReturn(vazio);

        when(itau.saldos(AmbienteConexao.SANDBOX))
                .thenReturn(vazio);

        prepararProdutosItauParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("CONECTADA", resposta.status());

        assertEquals(
                new BigDecimal("500.00"),
                conexao.getContaBancaria().getSaldo()
        );

        assertTrue(
                resposta.aviso().contains(
                        "O saldo local foi mantido."
                )
        );

        verify(itau).saldos(AmbienteConexao.SANDBOX);
        verify(capturaRepository, times(6))
                .save(any(CapturaProvedor.class));

        verify(conexaoRepository).save(conexao);
        verifyNoInteractions(operacaoRepository);
    }


    @Test
    void deveContinuarSincronizacaoQuandoConsultaSaldoItauFalhar()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.ITAU);

        String tipo = prepararItauParaCobertura(conexao);

        JsonNode vazio = objectMapper.readTree("""
            {"data":[]}
            """);

        when(itau.extrato(
                AmbienteConexao.SANDBOX,
                "statement-123",
                tipo,
                "2026-12-01",
                "2026-12-31",
                1
        )).thenReturn(vazio);

        when(itau.saldos(AmbienteConexao.SANDBOX))
                .thenThrow(new ProvedorIndisponivelException(
                        "Saldo indisponível."
                ));

        prepararProdutosItauParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("CONECTADA", resposta.status());

        assertTrue(
                resposta.aviso().contains("Saldo indisponível.")
        );

        assertEquals(
                new BigDecimal("500.00"),
                conexao.getContaBancaria().getSaldo()
        );

        verify(capturaRepository, times(5))
                .save(any(CapturaProvedor.class));

        verify(conexaoRepository).save(conexao);
    }


    @Test
    void deveContinuarSincronizacaoQuandoCapturaLateralItauFalhar()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.ITAU);

        String tipo = prepararItauParaCobertura(conexao);

        JsonNode vazio = objectMapper.readTree("""
            {"data":[]}
            """);

        when(itau.extrato(
                AmbienteConexao.SANDBOX,
                "statement-123",
                tipo,
                "2026-12-01",
                "2026-12-31",
                1
        )).thenReturn(vazio);

        when(itau.saldos(AmbienteConexao.SANDBOX))
                .thenReturn(vazio);

        prepararProdutosItauParaCobertura();

        when(itau.aplicacaoAutomatica(
                AmbienteConexao.SANDBOX,
                "statement-123",
                "2026-12-01",
                "2026-12-31"
        )).thenThrow(new ProvedorIndisponivelException(
                "Aplicação indisponível."
        ));

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals("CONECTADA", resposta.status());

        assertTrue(
                resposta.aviso().contains(
                        "APLICACAO_AUTOMATICA: Aplicação indisponível."
                )
        );

        verify(capturaRepository, times(5))
                .save(any(CapturaProvedor.class));

        verify(conexaoRepository).save(conexao);
    }

    @Test
    void deveIgnorarLancamentosItauDuplicadosEntrePaginas()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.ITAU);

        String tipo = prepararItauParaCobertura(conexao);

        JsonNode extrato = objectMapper.readTree("""
            {
                "data":[
                    {
                        "id":"transacao-123",
                        "literal":{
                            "complete":"Venda",
                            "shortened":"Vendas"
                        },
                        "amount":{"value":100},
                        "operation":"CREDIT",
                        "date":"2026-12-05T10:00:00"
                    }
                ]
            }
            """);

        when(itau.extrato(
                eq(AmbienteConexao.SANDBOX),
                eq("statement-123"),
                eq(tipo),
                eq("2026-12-01"),
                eq("2026-12-31"),
                anyInt()
        )).thenReturn(extrato);

        when(operacaoRepository.findByOrigemAndIdExterno(
                OrigemDados.ITAU, "transacao-123"
        )).thenReturn(Optional.empty());

        when(itau.saldos(AmbienteConexao.SANDBOX))
                .thenReturn(objectMapper.readTree("""
                    {"data":[]}
                    """));

        prepararProdutosItauParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals(1, resposta.novas());
        assertEquals(0, resposta.atualizadas());
        assertEquals("CONECTADA", resposta.status());

        verify(itau, times(2)).extrato(
                eq(AmbienteConexao.SANDBOX),
                eq("statement-123"),
                eq(tipo),
                eq("2026-12-01"),
                eq("2026-12-31"),
                anyInt()
        );

        verify(operacaoRepository).save(any(Operacao.class));
    }


    @Test
    void deveLimitarConsultaItauA30Paginas()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.ITAU);

        String tipo = prepararItauParaCobertura(conexao);

        when(itau.extrato(
                eq(AmbienteConexao.SANDBOX),
                eq("statement-123"),
                eq(tipo),
                eq("2026-12-01"),
                eq("2026-12-31"),
                anyInt()
        )).thenAnswer(invocacao -> {

            int pagina = invocacao.getArgument(5);

            return objectMapper.readTree("""
                {
                    "data":[
                        {
                            "id":"transacao-%d",
                            "literal":{
                                "complete":"Venda",
                                "shortened":"Vendas"
                            },
                            "amount":{"value":100},
                            "operation":"CREDIT",
                            "date":"2026-12-05T10:00:00"
                        }
                    ]
                }
                """.formatted(pagina));
        });

        when(operacaoRepository.findByOrigemAndIdExterno(
                eq(OrigemDados.ITAU), anyString()
        )).thenReturn(Optional.empty());

        when(itau.saldos(AmbienteConexao.SANDBOX))
                .thenReturn(objectMapper.readTree("""
                    {"data":[]}
                    """));

        prepararProdutosItauParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals(30, resposta.novas());
        assertEquals(0, resposta.atualizadas());

        verify(itau, times(30)).extrato(
                eq(AmbienteConexao.SANDBOX),
                eq("statement-123"),
                eq(tipo),
                eq("2026-12-01"),
                eq("2026-12-31"),
                anyInt()
        );

        verify(itau, never()).extrato(
                AmbienteConexao.SANDBOX,
                "statement-123",
                tipo,
                "2026-12-01",
                "2026-12-31",
                31
        );

        verify(operacaoRepository, times(30))
                .save(any(Operacao.class));
    }


    @Test
    void deveLimitarTamanhoDosLancamentosEDoPayloadItau()
            throws Exception {

        // Arrange
        ConexaoBancaria conexao =
                criarConexaoParaCobertura(ProvedorBancario.ITAU);

        String tipo = prepararItauParaCobertura(conexao);

        String textoGrande = "A".repeat(400001);
        String idGrande = "B".repeat(300);
        String categoriaGrande = "C".repeat(300);

        ObjectNode extrato = objectMapper.createObjectNode();

        ObjectNode evento = extrato.putArray("data").addObject();

        evento.put("id", idGrande);

        evento.putObject("literal")
                .put("complete", textoGrande)
                .put("shortened", categoriaGrande);

        evento.putObject("amount")
                .put("value", 100);

        evento.put("operation", "CREDIT");
        evento.put("date", "2026-12-05T10:00:00");

        when(itau.extrato(
                eq(AmbienteConexao.SANDBOX),
                eq("statement-123"),
                eq(tipo),
                eq("2026-12-01"),
                eq("2026-12-31"),
                anyInt()
        )).thenReturn(extrato);

        when(operacaoRepository.findByOrigemAndIdExterno(
                OrigemDados.ITAU, idGrande
        )).thenReturn(Optional.empty());

        when(itau.saldos(AmbienteConexao.SANDBOX))
                .thenReturn(objectMapper.readTree("""
                    {"data":[]}
                    """));

        prepararProdutosItauParaCobertura();

        // Act
        SincronizacaoResponseDto resposta =
                executarSincronizacaoParaCobertura();

        // Assert
        assertEquals(1, resposta.novas());

        ArgumentCaptor<Operacao> operacaoCaptor =
                ArgumentCaptor.forClass(Operacao.class);

        verify(operacaoRepository)
                .save(operacaoCaptor.capture());

        Operacao operacao = operacaoCaptor.getValue();

        assertEquals(250, operacao.getIdExterno().length());
        assertEquals(250, operacao.getRazaoSocial().length());
        assertEquals(250, operacao.getCategoria().length());

        ArgumentCaptor<CapturaProvedor> capturaCaptor =
                ArgumentCaptor.forClass(CapturaProvedor.class);

        verify(capturaRepository, times(6))
                .save(capturaCaptor.capture());

        CapturaProvedor capturaExtrato =
                capturaCaptor.getAllValues()
                        .stream()
                        .filter(c -> c.getTipo() == TipoCaptura.EXTRATO)
                        .findFirst()
                        .orElseThrow();

        assertEquals(
                400000,
                capturaExtrato.getPayload().length()
        );

        verify(itau, times(2)).extrato(
                eq(AmbienteConexao.SANDBOX),
                eq("statement-123"),
                eq(tipo),
                eq("2026-12-01"),
                eq("2026-12-31"),
                anyInt()
        );
    }
}


