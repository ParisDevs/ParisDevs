package com.parisdevs.api.service;

import com.parisdevs.api.entity.Operacao;
import com.parisdevs.api.repository.ContaBancariaRepository;
import com.parisdevs.api.repository.OperacaoRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.parisdevs.api.enums.OrigemDados;
import com.parisdevs.api.enums.TipoOperacao;
import com.parisdevs.api.exception.OperacaoNaoEncontradaException;
import com.parisdevs.api.dto.OperacaoRequestDto;
import com.parisdevs.api.entity.ContaBancaria;
import com.parisdevs.api.exception.AcessoNegadoException;
import com.parisdevs.api.exception.TokenAusenteException;
import com.parisdevs.api.exception.ContaBancariaNaoEncontradaException;
import com.parisdevs.api.exception.OperacaoDuplicadaException;
import com.parisdevs.api.exception.OperacaoProtegidaException;

import org.junit.jupiter.params.provider.EnumSource;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.math.BigDecimal;

import java.time.LocalDateTime;
import java.util.Optional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OperacaoServiceTest {

    @Mock
    private OperacaoRepository operacaoRepository;

    @Mock
    private ContaBancariaRepository contaBancariaRepository;

    @Mock
    private AuthUsuario authUsuario;

    @InjectMocks
    private OperacaoService operacaoService;

    @Test
    void deveListarOperacoesQuandoExistiremRegistros() {

        // Arrange
        Operacao operacao1 = new Operacao();
        operacao1.setIdOperacao(1L);

        Operacao operacao2 = new Operacao();
        operacao2.setIdOperacao(2L);

        List<Operacao> operacoes = List.of(
                operacao1,
                operacao2
        );

        when(operacaoRepository.findAllWithConta())
                .thenReturn(operacoes);

        // Act
        List<Operacao> resposta =
                operacaoService.listarOperacoes();

        // Assert
        assertNotNull(resposta);
        assertEquals(2, resposta.size());
        assertEquals(operacoes, resposta);

        assertSame(operacao1, resposta.get(0));
        assertSame(operacao2, resposta.get(1));

        verify(operacaoRepository, times(1))
                .findAllWithConta();

        verifyNoMoreInteractions(operacaoRepository);

        verifyNoInteractions(
                contaBancariaRepository,
                authUsuario
        );
    }

    @Test
    void deveRetornarListaVaziaQuandoNaoExistiremOperacoes() {

        // Arrange
        when(operacaoRepository.findAllWithConta())
                .thenReturn(List.of());

        // Act
        List<Operacao> resposta =
                operacaoService.listarOperacoes();

        // Assert
        assertNotNull(resposta);
        assertTrue(resposta.isEmpty());

        verify(operacaoRepository, times(1))
                .findAllWithConta();

        verifyNoMoreInteractions(operacaoRepository);

        verifyNoInteractions(
                contaBancariaRepository,
                authUsuario
        );
    }

    @Test
    void deveBuscarOperacaoPorIdQuandoExistir() {

        // Arrange
        Long id = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(id);
        operacao.setValorOperacao(1500.50);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setRazaoSocial("Fornecedor de Alimentos");
        operacao.setCategoria("Alimentos");
        operacao.setDtHora(dtHora);
        operacao.setOrigem(OrigemDados.MANUAL);

        when(operacaoRepository.findById(id))
                .thenReturn(Optional.of(operacao));

        // Act
        Operacao resposta = operacaoService.buscarPorId(id);

        // Assert
        assertNotNull(resposta);
        assertSame(operacao, resposta);
        assertEquals(id, resposta.getIdOperacao());
        assertEquals(1500.50, resposta.getValorOperacao());
        assertEquals(TipoOperacao.PAGAMENTO, resposta.getTipoOperacao());
        assertEquals("Fornecedor de Alimentos", resposta.getRazaoSocial());
        assertEquals("Alimentos", resposta.getCategoria());
        assertEquals(dtHora, resposta.getDtHora());
        assertEquals(OrigemDados.MANUAL, resposta.getOrigem());

        verify(operacaoRepository, times(1)).findById(id);

        verifyNoMoreInteractions(operacaoRepository);

        verifyNoInteractions(
                contaBancariaRepository,
                authUsuario
        );
    }

    @Test
    void deveLancarExcecaoQuandoOperacaoNaoForEncontrada() {

        // Arrange
        Long id = 999L;

        when(operacaoRepository.findById(id))
                .thenReturn(Optional.empty());

        // Act
        assertThrows(
                OperacaoNaoEncontradaException.class,
                () -> operacaoService.buscarPorId(id)
        );

        // Assert
        verify(operacaoRepository, times(1)).findById(id);

        verifyNoMoreInteractions(operacaoRepository);

        verifyNoInteractions(
                contaBancariaRepository,
                authUsuario
        );
    }

    @ParameterizedTest
    @CsvSource({
            "RECEBIMENTO, 250.50, 1250.50",
            "PAGAMENTO, 250.50, 749.50",
            "RECEBIMENTO, 100.125, 1100.13",
            "PAGAMENTO, 100.125, 899.87"
    })
    void deveCadastrarOperacaoEAtualizarSaldoCorretamente(
            TipoOperacao tipo,
            Double valor,
            String saldoEsperado
    ) {

        // Arrange
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(new BigDecimal("1000.00"));

        OperacaoRequestDto dto = new OperacaoRequestDto(
                valor,
                tipo,
                "  Fornecedor de Alimentos  ",
                "  Alimentos  ",
                dtHora,
                idConta
        );

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        tipo,
                        "Fornecedor de Alimentos"
                ))
                .thenReturn(List.of());

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> {
                    Operacao operacao = invocacao.getArgument(0);
                    operacao.setIdOperacao(10L);
                    return operacao;
                });

        ArgumentCaptor<Operacao> captor =
                ArgumentCaptor.forClass(Operacao.class);

        // Act
        Operacao resposta = operacaoService.cadastrar(dto);

        // Assert
        assertNotNull(resposta);
        assertEquals(10L, resposta.getIdOperacao());
        assertEquals(valor, resposta.getValorOperacao());
        assertEquals(tipo, resposta.getTipoOperacao());
        assertEquals("Fornecedor de Alimentos", resposta.getRazaoSocial());
        assertEquals("Alimentos", resposta.getCategoria());
        assertEquals(dtHora, resposta.getDtHora());
        assertEquals(OrigemDados.MANUAL, resposta.getOrigem());
        assertNull(resposta.getIdExterno());
        assertSame(conta, resposta.getContaBancaria());

        assertEquals(
                new BigDecimal(saldoEsperado),
                conta.getSaldo()
        );

        InOrder ordem = inOrder(
                authUsuario,
                contaBancariaRepository,
                operacaoRepository
        );

        ordem.verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        ordem.verify(contaBancariaRepository)
                .findById(idConta);

        ordem.verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        tipo,
                        "Fornecedor de Alimentos"
                );

        ordem.verify(operacaoRepository)
                .save(captor.capture());

        assertSame(resposta, captor.getValue());

        verifyNoMoreInteractions(
                authUsuario,
                contaBancariaRepository,
                operacaoRepository
        );
    }

    @ParameterizedTest
    @CsvSource({
            "RECEBIMENTO, 150.00",
            "PAGAMENTO, -150.00"
    })
    void deveCadastrarOperacaoQuandoSaldoBancarioForNulo(
            TipoOperacao tipo,
            String saldoEsperado
    ) {

        // Arrange
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(null);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                150.00,
                tipo,
                "Fornecedor",
                "Alimentos",
                dtHora,
                idConta
        );

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        tipo,
                        dto.getRazaoSocial()
                ))
                .thenReturn(List.of());

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Operacao resposta = operacaoService.cadastrar(dto);

        // Assert
        assertNotNull(resposta);
        assertSame(conta, resposta.getContaBancaria());
        assertEquals(OrigemDados.MANUAL, resposta.getOrigem());

        assertEquals(
                new BigDecimal(saldoEsperado),
                conta.getSaldo()
        );

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(contaBancariaRepository).findById(idConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        tipo,
                        dto.getRazaoSocial()
                );

        verify(operacaoRepository).save(same(resposta));
    }

    @Test
    void deveNormalizarRazaoSocialECategoriaNulasAoCadastrar() {

        // Arrange
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(new BigDecimal("1000.00"));

        OperacaoRequestDto dto = new OperacaoRequestDto(
                100.00,
                TipoOperacao.RECEBIMENTO,
                null,
                null,
                dtHora,
                idConta
        );

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.RECEBIMENTO,
                        ""
                ))
                .thenReturn(List.of());

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Operacao resposta = operacaoService.cadastrar(dto);

        // Assert
        assertNotNull(resposta);
        assertEquals("", resposta.getRazaoSocial());
        assertEquals("", resposta.getCategoria());
        assertEquals(OrigemDados.MANUAL, resposta.getOrigem());
        assertSame(conta, resposta.getContaBancaria());

        assertEquals(
                new BigDecimal("1100.00"),
                conta.getSaldo()
        );

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(contaBancariaRepository).findById(idConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.RECEBIMENTO,
                        ""
                );

        verify(operacaoRepository).save(same(resposta));
    }

    @Test
    void deveImpedirCadastroDeOperacaoSemPermissao() {

        // Arrange
        OperacaoRequestDto dto = new OperacaoRequestDto(
                100.00,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                1L
        );

        doThrow(new AcessoNegadoException())
                .when(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        // Act
        assertThrows(
                AcessoNegadoException.class,
                () -> operacaoService.cadastrar(dto)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verifyNoMoreInteractions(authUsuario);

        verifyNoInteractions(
                operacaoRepository,
                contaBancariaRepository
        );
    }

    @Test
    void deveImpedirCadastroDeOperacaoSemAutenticacao() {

        // Arrange
        OperacaoRequestDto dto = new OperacaoRequestDto(
                100.00,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                1L
        );

        doThrow(new TokenAusenteException())
                .when(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        // Act
        assertThrows(
                TokenAusenteException.class,
                () -> operacaoService.cadastrar(dto)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verifyNoMoreInteractions(authUsuario);

        verifyNoInteractions(
                operacaoRepository,
                contaBancariaRepository
        );
    }

    @Test
    void deveLancarExcecaoAoCadastrarOperacaoSemContaBancaria() {

        // Arrange
        OperacaoRequestDto dto = new OperacaoRequestDto(
                100.00,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                null
        );

        // Act
        assertThrows(
                ContaBancariaNaoEncontradaException.class,
                () -> operacaoService.cadastrar(dto)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verifyNoInteractions(
                operacaoRepository,
                contaBancariaRepository
        );
    }

    @Test
    void deveLancarExcecaoAoCadastrarOperacaoComContaInexistente() {

        // Arrange
        Long idConta = 999L;

        OperacaoRequestDto dto = new OperacaoRequestDto(
                100.00,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                idConta
        );

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.empty());

        // Act
        assertThrows(
                ContaBancariaNaoEncontradaException.class,
                () -> operacaoService.cadastrar(dto)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(contaBancariaRepository).findById(idConta);

        verifyNoMoreInteractions(contaBancariaRepository);

        verifyNoInteractions(operacaoRepository);
    }

    @ParameterizedTest
    @ValueSource(doubles = {
            100.00,
            100.001,
            100.004
    })
    void deveLancarExcecaoAoCadastrarOperacaoDuplicada(
            Double valorInformado
    ) {

        // Arrange
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        BigDecimal saldoOriginal = new BigDecimal("1000.00");

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(saldoOriginal);

        Operacao operacaoExistente = new Operacao();
        operacaoExistente.setIdOperacao(10L);
        operacaoExistente.setValorOperacao(100.00);
        operacaoExistente.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacaoExistente.setRazaoSocial("Fornecedor");
        operacaoExistente.setCategoria("Alimentos");
        operacaoExistente.setDtHora(dtHora);
        operacaoExistente.setContaBancaria(conta);
        operacaoExistente.setOrigem(OrigemDados.MANUAL);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                valorInformado,
                TipoOperacao.PAGAMENTO,
                "  Fornecedor  ",
                "Alimentos",
                dtHora,
                idConta
        );

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                ))
                .thenReturn(List.of(operacaoExistente));

        // Act
        assertThrows(
                OperacaoDuplicadaException.class,
                () -> operacaoService.cadastrar(dto)
        );

        // Assert
        assertEquals(saldoOriginal, conta.getSaldo());

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(contaBancariaRepository).findById(idConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                );

        verify(operacaoRepository, never())
                .save(any(Operacao.class));

        verifyNoMoreInteractions(operacaoRepository);
    }

    @Test
    void deveCadastrarOperacaoSemelhanteQuandoValorForDiferente() {

        // Arrange
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(new BigDecimal("1000.00"));

        Operacao operacaoExistente = new Operacao();
        operacaoExistente.setIdOperacao(10L);
        operacaoExistente.setValorOperacao(100.00);
        operacaoExistente.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacaoExistente.setRazaoSocial("Fornecedor");
        operacaoExistente.setCategoria("Alimentos");
        operacaoExistente.setDtHora(dtHora);
        operacaoExistente.setContaBancaria(conta);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                100.01,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                dtHora,
                idConta
        );

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                ))
                .thenReturn(List.of(operacaoExistente));

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> {
                    Operacao operacao = invocacao.getArgument(0);
                    operacao.setIdOperacao(11L);
                    return operacao;
                });

        // Act
        Operacao resposta = operacaoService.cadastrar(dto);

        // Assert
        assertNotNull(resposta);
        assertEquals(11L, resposta.getIdOperacao());
        assertEquals(100.01, resposta.getValorOperacao());
        assertEquals(TipoOperacao.PAGAMENTO, resposta.getTipoOperacao());
        assertEquals(OrigemDados.MANUAL, resposta.getOrigem());
        assertSame(conta, resposta.getContaBancaria());

        assertEquals(
                new BigDecimal("899.99"),
                conta.getSaldo()
        );

        assertEquals(
                100.00,
                operacaoExistente.getValorOperacao()
        );

        assertNotSame(operacaoExistente, resposta);

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(contaBancariaRepository).findById(idConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                );

        verify(operacaoRepository).save(same(resposta));
    }

    @ParameterizedTest
    @CsvSource({
            "RECEBIMENTO, RECEBIMENTO, 1100.00",
            "PAGAMENTO, PAGAMENTO, 900.00",
            "RECEBIMENTO, PAGAMENTO, 700.00",
            "PAGAMENTO, RECEBIMENTO, 1300.00"
    })
    void deveAtualizarOperacaoNaMesmaContaBancaria(
            TipoOperacao tipoAnterior,
            TipoOperacao novoTipo,
            String saldoEsperado
    ) {

        // Arrange
        Long idOperacao = 10L;
        Long idConta = 1L;

        LocalDateTime dataAnterior =
                LocalDateTime.of(2026, 12, 8, 10, 0);

        LocalDateTime novaData =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(new BigDecimal("1000.00"));

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(tipoAnterior);
        operacao.setRazaoSocial("Fornecedor Antigo");
        operacao.setCategoria("Categoria Antiga");
        operacao.setDtHora(dataAnterior);
        operacao.setContaBancaria(conta);
        operacao.setOrigem(OrigemDados.MANUAL);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.00,
                novoTipo,
                "  Novo Fornecedor  ",
                "  Nova Categoria  ",
                novaData,
                idConta
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        novaData,
                        novoTipo,
                        "Novo Fornecedor"
                ))
                .thenReturn(List.of());

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Operacao resposta =
                operacaoService.atualizar(idOperacao, dto);

        // Assert
        assertNotNull(resposta);
        assertSame(operacao, resposta);
        assertEquals(idOperacao, resposta.getIdOperacao());
        assertEquals(200.00, resposta.getValorOperacao());
        assertEquals(novoTipo, resposta.getTipoOperacao());
        assertEquals("Novo Fornecedor", resposta.getRazaoSocial());
        assertEquals("Nova Categoria", resposta.getCategoria());
        assertEquals(novaData, resposta.getDtHora());
        assertEquals(OrigemDados.MANUAL, resposta.getOrigem());
        assertSame(conta, resposta.getContaBancaria());

        assertEquals(
                new BigDecimal(saldoEsperado),
                conta.getSaldo()
        );

        InOrder ordem = inOrder(
                authUsuario,
                operacaoRepository,
                contaBancariaRepository
        );

        ordem.verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        ordem.verify(operacaoRepository)
                .findById(idOperacao);

        ordem.verify(contaBancariaRepository)
                .findById(idConta);

        ordem.verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        novaData,
                        novoTipo,
                        "Novo Fornecedor"
                );

        ordem.verify(operacaoRepository)
                .save(same(operacao));

        verifyNoMoreInteractions(
                authUsuario,
                operacaoRepository,
                contaBancariaRepository
        );
    }

    @ParameterizedTest
    @CsvSource({
            "PAGAMENTO, PAGAMENTO, 1100.00, 300.00",
            "RECEBIMENTO, RECEBIMENTO, 900.00, 700.00",
            "PAGAMENTO, RECEBIMENTO, 1100.00, 700.00",
            "RECEBIMENTO, PAGAMENTO, 900.00, 300.00"
    })
    void deveAtualizarOperacaoTransferindoParaOutraConta(
            TipoOperacao tipoAnterior,
            TipoOperacao novoTipo,
            String saldoAnteriorEsperado,
            String saldoNovoEsperado
    ) {

        // Arrange
        Long idOperacao = 10L;
        Long idContaAnterior = 1L;
        Long idNovaConta = 2L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        ContaBancaria contaAnterior = new ContaBancaria();
        contaAnterior.setIdContaBancaria(idContaAnterior);
        contaAnterior.setSaldo(new BigDecimal("1000.00"));

        ContaBancaria novaConta = new ContaBancaria();
        novaConta.setIdContaBancaria(idNovaConta);
        novaConta.setSaldo(new BigDecimal("500.00"));

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(tipoAnterior);
        operacao.setContaBancaria(contaAnterior);
        operacao.setOrigem(OrigemDados.MANUAL);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.00,
                novoTipo,
                "Fornecedor",
                "Alimentos",
                dtHora,
                idNovaConta
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        when(contaBancariaRepository.findById(idNovaConta))
                .thenReturn(Optional.of(novaConta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idNovaConta,
                        dtHora,
                        novoTipo,
                        "Fornecedor"
                ))
                .thenReturn(List.of());

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Operacao resposta =
                operacaoService.atualizar(idOperacao, dto);

        // Assert
        assertNotNull(resposta);
        assertSame(operacao, resposta);
        assertEquals(idOperacao, resposta.getIdOperacao());
        assertEquals(200.00, resposta.getValorOperacao());
        assertEquals(novoTipo, resposta.getTipoOperacao());
        assertSame(novaConta, resposta.getContaBancaria());
        assertNotSame(contaAnterior, resposta.getContaBancaria());

        assertEquals(
                new BigDecimal(saldoAnteriorEsperado),
                contaAnterior.getSaldo()
        );

        assertEquals(
                new BigDecimal(saldoNovoEsperado),
                novaConta.getSaldo()
        );

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(contaBancariaRepository).findById(idNovaConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idNovaConta,
                        dtHora,
                        novoTipo,
                        "Fornecedor"
                );

        verify(operacaoRepository).save(same(operacao));

        verifyNoMoreInteractions(
                authUsuario,
                operacaoRepository,
                contaBancariaRepository
        );
    }

    @Test
    void deveAtualizarOperacaoQuandoContaAnteriorForNula() {

        // Arrange
        Long idOperacao = 10L;
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(new BigDecimal("1000.00"));

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setContaBancaria(null);
        operacao.setOrigem(OrigemDados.MANUAL);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.00,
                TipoOperacao.RECEBIMENTO,
                "Cliente",
                "Vendas",
                dtHora,
                idConta
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.RECEBIMENTO,
                        "Cliente"
                ))
                .thenReturn(List.of());

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Operacao resposta =
                operacaoService.atualizar(idOperacao, dto);

        // Assert
        assertNotNull(resposta);
        assertSame(operacao, resposta);
        assertSame(conta, resposta.getContaBancaria());
        assertEquals(200.00, resposta.getValorOperacao());
        assertEquals(TipoOperacao.RECEBIMENTO, resposta.getTipoOperacao());

        assertEquals(
                new BigDecimal("1200.00"),
                conta.getSaldo()
        );

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(contaBancariaRepository).findById(idConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.RECEBIMENTO,
                        "Cliente"
                );

        verify(operacaoRepository).save(same(operacao));
    }

    @Test
    void deveIgnorarPropriaOperacaoNaVerificacaoDeDuplicidade() {

        // Arrange
        Long idOperacao = 10L;
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        BigDecimal saldoOriginal = new BigDecimal("1000.00");

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(saldoOriginal);

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setRazaoSocial("Fornecedor");
        operacao.setCategoria("Alimentos");
        operacao.setDtHora(dtHora);
        operacao.setContaBancaria(conta);
        operacao.setOrigem(OrigemDados.MANUAL);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                100.00,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Nova Categoria",
                dtHora,
                idConta
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                ))
                .thenReturn(List.of(operacao));

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Operacao resposta =
                operacaoService.atualizar(idOperacao, dto);

        // Assert
        assertNotNull(resposta);
        assertSame(operacao, resposta);
        assertEquals(idOperacao, resposta.getIdOperacao());
        assertEquals("Nova Categoria", resposta.getCategoria());
        assertEquals(100.00, resposta.getValorOperacao());

        assertEquals(saldoOriginal, conta.getSaldo());

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(contaBancariaRepository).findById(idConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                );

        verify(operacaoRepository).save(same(operacao));
    }

    @Test
    void deveAtualizarOperacaoQuandoOutraPossuirValorDiferente() {

        // Arrange
        Long idOperacao = 10L;
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(new BigDecimal("1000.00"));

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setContaBancaria(conta);
        operacao.setOrigem(OrigemDados.MANUAL);

        Operacao outraOperacao = new Operacao();
        outraOperacao.setIdOperacao(20L);
        outraOperacao.setValorOperacao(200.00);
        outraOperacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        outraOperacao.setRazaoSocial("Fornecedor");
        outraOperacao.setDtHora(dtHora);
        outraOperacao.setContaBancaria(conta);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.01,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                dtHora,
                idConta
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                ))
                .thenReturn(List.of(outraOperacao));

        when(operacaoRepository.save(any(Operacao.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        Operacao resposta =
                operacaoService.atualizar(idOperacao, dto);

        // Assert
        assertNotNull(resposta);
        assertSame(operacao, resposta);
        assertEquals(200.01, resposta.getValorOperacao());

        assertEquals(
                new BigDecimal("899.99"),
                conta.getSaldo()
        );

        assertEquals(200.00, outraOperacao.getValorOperacao());
        assertEquals(20L, outraOperacao.getIdOperacao());

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(contaBancariaRepository).findById(idConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                );

        verify(operacaoRepository).save(same(operacao));
    }

    @Test
    void deveLancarExcecaoAoAtualizarOperacaoGerandoDuplicidade() {

        // Arrange
        Long idOperacao = 10L;
        Long idConta = 1L;

        LocalDateTime dtHora =
                LocalDateTime.of(2026, 12, 9, 14, 30);

        BigDecimal saldoOriginal = new BigDecimal("1000.00");

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(saldoOriginal);

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setRazaoSocial("Fornecedor");
        operacao.setCategoria("Categoria Original");
        operacao.setDtHora(dtHora);
        operacao.setContaBancaria(conta);
        operacao.setOrigem(OrigemDados.MANUAL);

        Operacao outraOperacao = new Operacao();
        outraOperacao.setIdOperacao(20L);
        outraOperacao.setValorOperacao(200.00);
        outraOperacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        outraOperacao.setRazaoSocial("Fornecedor");
        outraOperacao.setDtHora(dtHora);
        outraOperacao.setContaBancaria(conta);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.004,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Nova Categoria",
                dtHora,
                idConta
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(Optional.of(conta));

        when(operacaoRepository
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                ))
                .thenReturn(List.of(operacao, outraOperacao));

        // Act
        assertThrows(
                OperacaoDuplicadaException.class,
                () -> operacaoService.atualizar(idOperacao, dto)
        );

        // Assert
        assertEquals(saldoOriginal, conta.getSaldo());
        assertEquals(100.00, operacao.getValorOperacao());
        assertEquals("Categoria Original", operacao.getCategoria());
        assertEquals(TipoOperacao.PAGAMENTO, operacao.getTipoOperacao());
        assertSame(conta, operacao.getContaBancaria());

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(contaBancariaRepository).findById(idConta);

        verify(operacaoRepository)
                .findByContaBancaria_IdContaBancariaAndDtHoraAndTipoOperacaoAndRazaoSocial(
                        idConta,
                        dtHora,
                        TipoOperacao.PAGAMENTO,
                        "Fornecedor"
                );

        verify(operacaoRepository, never())
                .save(any(Operacao.class));

        verifyNoMoreInteractions(operacaoRepository);
    }

    @ParameterizedTest
    @EnumSource(
            value = OrigemDados.class,
            names = {"IMPORTACAO", "ITAU", "XP", "PLUGGY"}
    )
    void deveImpedirAtualizacaoDeOperacaoProtegida(
            OrigemDados origem
    ) {

        // Arrange
        Long idOperacao = 10L;
        Long idConta = 1L;

        BigDecimal saldoOriginal = new BigDecimal("1000.00");

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);
        conta.setSaldo(saldoOriginal);

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setContaBancaria(conta);
        operacao.setOrigem(origem);
        operacao.setIdExterno("operacao-externa-123");

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.00,
                TipoOperacao.RECEBIMENTO,
                "Fornecedor",
                "Alimentos",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                idConta
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        // Act
        assertThrows(
                OperacaoProtegidaException.class,
                () -> operacaoService.atualizar(idOperacao, dto)
        );

        // Assert
        assertEquals(saldoOriginal, conta.getSaldo());
        assertEquals(100.00, operacao.getValorOperacao());
        assertEquals(TipoOperacao.PAGAMENTO, operacao.getTipoOperacao());
        assertEquals(origem, operacao.getOrigem());
        assertEquals("operacao-externa-123", operacao.getIdExterno());
        assertSame(conta, operacao.getContaBancaria());

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(operacaoRepository, never())
                .save(any(Operacao.class));

        verifyNoMoreInteractions(operacaoRepository);

        verifyNoInteractions(contaBancariaRepository);
    }

    @Test
    void deveLancarExcecaoAoAtualizarOperacaoInexistente() {

        // Arrange
        Long idOperacao = 999L;

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.00,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                1L
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.empty());

        // Act
        assertThrows(
                OperacaoNaoEncontradaException.class,
                () -> operacaoService.atualizar(idOperacao, dto)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verifyNoMoreInteractions(operacaoRepository);

        verifyNoInteractions(contaBancariaRepository);
    }

    @Test
    void deveImpedirAtualizacaoDeOperacaoSemPermissao() {

        // Arrange
        Long idOperacao = 10L;

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.00,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                1L
        );

        doThrow(new AcessoNegadoException())
                .when(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        // Act
        assertThrows(
                AcessoNegadoException.class,
                () -> operacaoService.atualizar(idOperacao, dto)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verifyNoMoreInteractions(authUsuario);

        verifyNoInteractions(
                operacaoRepository,
                contaBancariaRepository
        );
    }

    @Test
    void deveImpedirAtualizacaoDeOperacaoSemAutenticacao() {

        // Arrange
        Long idOperacao = 10L;

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.00,
                TipoOperacao.PAGAMENTO,
                "Fornecedor",
                "Alimentos",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                1L
        );

        doThrow(new TokenAusenteException())
                .when(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        // Act
        assertThrows(
                TokenAusenteException.class,
                () -> operacaoService.atualizar(idOperacao, dto)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verifyNoMoreInteractions(authUsuario);

        verifyNoInteractions(
                operacaoRepository,
                contaBancariaRepository
        );
    }

    @ParameterizedTest
    @CsvSource({
            "NULL",
            "999"
    })
    void deveImpedirAtualizacaoComContaBancariaInvalida(
            String idContaInformado
    ) {

        // Arrange
        Long idOperacao = 10L;

        Long idNovaConta = "NULL".equals(idContaInformado)
                ? null
                : Long.valueOf(idContaInformado);

        BigDecimal saldoOriginal = new BigDecimal("1000.00");

        ContaBancaria contaAnterior = new ContaBancaria();
        contaAnterior.setIdContaBancaria(1L);
        contaAnterior.setSaldo(saldoOriginal);

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setRazaoSocial("Fornecedor Original");
        operacao.setCategoria("Categoria Original");
        operacao.setContaBancaria(contaAnterior);
        operacao.setOrigem(OrigemDados.MANUAL);

        OperacaoRequestDto dto = new OperacaoRequestDto(
                200.00,
                TipoOperacao.RECEBIMENTO,
                "Novo Fornecedor",
                "Nova Categoria",
                LocalDateTime.of(2026, 12, 9, 14, 30),
                idNovaConta
        );

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        if (idNovaConta != null) {
            when(contaBancariaRepository.findById(idNovaConta))
                    .thenReturn(Optional.empty());
        }

        // Act
        assertThrows(
                ContaBancariaNaoEncontradaException.class,
                () -> operacaoService.atualizar(idOperacao, dto)
        );

        // Assert
        assertEquals(saldoOriginal, contaAnterior.getSaldo());
        assertEquals(100.00, operacao.getValorOperacao());
        assertEquals(TipoOperacao.PAGAMENTO, operacao.getTipoOperacao());
        assertEquals("Fornecedor Original", operacao.getRazaoSocial());
        assertEquals("Categoria Original", operacao.getCategoria());
        assertSame(contaAnterior, operacao.getContaBancaria());

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        if (idNovaConta == null) {
            verifyNoInteractions(contaBancariaRepository);
        } else {
            verify(contaBancariaRepository).findById(idNovaConta);
            verifyNoMoreInteractions(contaBancariaRepository);
        }

        verify(operacaoRepository, never())
                .save(any(Operacao.class));

        verifyNoMoreInteractions(operacaoRepository);
    }

    @ParameterizedTest
    @CsvSource({
            "PAGAMENTO, 250.50, 1250.50",
            "RECEBIMENTO, 250.50, 749.50",
            "PAGAMENTO, 100.125, 1100.13",
            "RECEBIMENTO, 100.125, 899.87"
    })
    void deveDeletarOperacaoEEstornarSaldoCorretamente(
            TipoOperacao tipo,
            Double valor,
            String saldoEsperado
    ) {

        // Arrange
        Long idOperacao = 10L;

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setSaldo(new BigDecimal("1000.00"));

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(valor);
        operacao.setTipoOperacao(tipo);
        operacao.setRazaoSocial("Fornecedor");
        operacao.setCategoria("Alimentos");
        operacao.setDtHora(
                LocalDateTime.of(2026, 12, 9, 14, 30)
        );
        operacao.setContaBancaria(conta);
        operacao.setOrigem(OrigemDados.MANUAL);

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        // Act
        operacaoService.deletarOperacao(idOperacao);

        // Assert
        assertEquals(
                new BigDecimal(saldoEsperado),
                conta.getSaldo()
        );

        InOrder ordem = inOrder(
                authUsuario,
                operacaoRepository
        );

        ordem.verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        ordem.verify(operacaoRepository)
                .findById(idOperacao);

        ordem.verify(operacaoRepository)
                .delete(same(operacao));

        verifyNoMoreInteractions(
                authUsuario,
                operacaoRepository
        );

        verifyNoInteractions(contaBancariaRepository);
    }

    @ParameterizedTest
    @CsvSource({
            "PAGAMENTO, 150.00",
            "RECEBIMENTO, -150.00"
    })
    void deveDeletarOperacaoQuandoSaldoBancarioForNulo(
            TipoOperacao tipo,
            String saldoEsperado
    ) {

        // Arrange
        Long idOperacao = 10L;

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setSaldo(null);

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(150.00);
        operacao.setTipoOperacao(tipo);
        operacao.setContaBancaria(conta);
        operacao.setOrigem(OrigemDados.MANUAL);

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        // Act
        operacaoService.deletarOperacao(idOperacao);

        // Assert
        assertNotNull(conta.getSaldo());

        assertEquals(
                new BigDecimal(saldoEsperado),
                conta.getSaldo()
        );

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(operacaoRepository).delete(same(operacao));

        verifyNoMoreInteractions(
                authUsuario,
                operacaoRepository
        );

        verifyNoInteractions(contaBancariaRepository);
    }

    @Test
    void deveDeletarOperacaoQuandoContaBancariaForNula() {

        // Arrange
        Long idOperacao = 10L;

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(100.00);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setContaBancaria(null);
        operacao.setOrigem(OrigemDados.MANUAL);

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        // Act
        assertDoesNotThrow(
                () -> operacaoService.deletarOperacao(idOperacao)
        );

        // Assert
        assertNull(operacao.getContaBancaria());

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(operacaoRepository).delete(same(operacao));

        verifyNoMoreInteractions(
                authUsuario,
                operacaoRepository
        );

        verifyNoInteractions(contaBancariaRepository);
    }

    @ParameterizedTest
    @EnumSource(
            value = OrigemDados.class,
            names = {"IMPORTACAO", "ITAU", "XP", "PLUGGY"}
    )
    void deveImpedirExclusaoDeOperacaoProtegida(
            OrigemDados origem
    ) {

        // Arrange
        Long idOperacao = 10L;

        BigDecimal saldoOriginal = new BigDecimal("1000.00");

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setSaldo(saldoOriginal);

        Operacao operacao = new Operacao();
        operacao.setIdOperacao(idOperacao);
        operacao.setValorOperacao(250.00);
        operacao.setTipoOperacao(TipoOperacao.PAGAMENTO);
        operacao.setRazaoSocial("Fornecedor");
        operacao.setCategoria("Alimentos");
        operacao.setContaBancaria(conta);
        operacao.setOrigem(origem);
        operacao.setIdExterno("operacao-externa-123");

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.of(operacao));

        // Act
        assertThrows(
                OperacaoProtegidaException.class,
                () -> operacaoService.deletarOperacao(idOperacao)
        );

        // Assert
        assertEquals(saldoOriginal, conta.getSaldo());
        assertEquals(250.00, operacao.getValorOperacao());
        assertEquals(TipoOperacao.PAGAMENTO, operacao.getTipoOperacao());
        assertEquals(origem, operacao.getOrigem());
        assertEquals("operacao-externa-123", operacao.getIdExterno());
        assertSame(conta, operacao.getContaBancaria());

        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(operacaoRepository, never())
                .delete(any(Operacao.class));

        verifyNoMoreInteractions(
                authUsuario,
                operacaoRepository
        );

        verifyNoInteractions(contaBancariaRepository);
    }

    @Test
    void deveLancarExcecaoAoDeletarOperacaoInexistente() {

        // Arrange
        Long idOperacao = 999L;

        when(operacaoRepository.findById(idOperacao))
                .thenReturn(Optional.empty());

        // Act
        assertThrows(
                OperacaoNaoEncontradaException.class,
                () -> operacaoService.deletarOperacao(idOperacao)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verify(operacaoRepository).findById(idOperacao);

        verify(operacaoRepository, never())
                .delete(any(Operacao.class));

        verifyNoMoreInteractions(
                authUsuario,
                operacaoRepository
        );

        verifyNoInteractions(contaBancariaRepository);
    }

    @Test
    void deveImpedirExclusaoDeOperacaoSemPermissao() {

        // Arrange
        Long idOperacao = 10L;

        doThrow(new AcessoNegadoException())
                .when(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        // Act
        assertThrows(
                AcessoNegadoException.class,
                () -> operacaoService.deletarOperacao(idOperacao)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verifyNoMoreInteractions(authUsuario);

        verifyNoInteractions(
                operacaoRepository,
                contaBancariaRepository
        );
    }

    @Test
    void deveImpedirExclusaoDeOperacaoSemAutenticacao() {

        // Arrange
        Long idOperacao = 10L;

        doThrow(new TokenAusenteException())
                .when(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        // Act
        assertThrows(
                TokenAusenteException.class,
                () -> operacaoService.deletarOperacao(idOperacao)
        );

        // Assert
        verify(authUsuario)
                .exigirRecurso(PermissaoCargo.Recurso.OPERACAO_WRITE);

        verifyNoMoreInteractions(authUsuario);

        verifyNoInteractions(
                operacaoRepository,
                contaBancariaRepository
        );
    }




}