package com.parisdevs.api.service;

import com.parisdevs.api.dto.DreHistoricoItemDto;
import com.parisdevs.api.dto.DreLinhaDto;
import com.parisdevs.api.exception.DataInvalidaException;
import com.parisdevs.api.exception.FilialNaoEncontradaException;
import com.parisdevs.api.repository.DreDiarioRepository;
import com.parisdevs.api.repository.FilialRepository;
import com.parisdevs.api.repository.OperacaoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.lang.reflect.InvocationTargetException;

import java.time.LocalDate;
import com.parisdevs.api.dto.DreRelatorioDto;
import com.parisdevs.api.entity.DreDiario;
import com.parisdevs.api.entity.Filial;
import com.parisdevs.api.entity.ContaBancaria;
import com.parisdevs.api.entity.Operacao;
import com.parisdevs.api.enums.TipoOperacao;

import org.mockito.ArgumentCaptor;
import java.math.BigDecimal;

import com.parisdevs.api.dto.DreGerarRequestDto;
import static org.mockito.ArgumentMatchers.any;

import java.time.LocalDateTime;
import java.util.Optional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DreServiceTest {

    @Mock
    private DreDiarioRepository dreDiarioRepository;

    @Mock
    private FilialRepository filialRepository;

    @Mock
    private OperacaoRepository operacaoRepository;

    @InjectMocks
    private DreService service;

    @Test
    void deveRetornarDiaAnteriorComoDataPadrao() {
        // Arrange
        LocalDate dataEsperada = LocalDate.now(DreService.ZONE).minusDays(1);

        // Act
        LocalDate resultado = service.dataPadrao();

        // Assert
        assertEquals(dataEsperada, resultado);
    }

    @Test
    void deveConsultarDreUtilizandoSnapshotExistente() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        DreDiario snapshot = new DreDiario();
        snapshot.setDataReferencia(data);
        snapshot.setFilial(filial);
        snapshot.setReceitaTotal(new BigDecimal("10000.00"));
        snapshot.setReceitaLiquida(new BigDecimal("9000.00"));
        snapshot.setMercadorias(new BigDecimal("2000.00"));
        snapshot.setPercMercadorias(new BigDecimal("0.222222"));
        snapshot.setResultado(new BigDecimal("3000.00"));

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of(snapshot));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        assertEquals(data, resultado.getDataReferencia());
        assertEquals("SNAPSHOT", resultado.getOrigem());
        assertEquals(1, resultado.getLinhas().size());

        assertEquals(1, resultado.getLinhas().get(0).getIdFilial());
        assertEquals("Paris 6", resultado.getLinhas().get(0).getEmpresaRelatorio());
        assertEquals(10000.00, resultado.getLinhas().get(0).getReceitaTotal());

        verify(dreDiarioRepository)
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1);

        verifyNoInteractions(operacaoRepository);
    }

    @Test
    void deveConsultarDreAoVivoQuandoNaoExistirSnapshot() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao recebimento = new Operacao();
        recebimento.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        recebimento.setContaBancaria(conta);
        recebimento.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        recebimento.setValorOperacao(10000.00);
        recebimento.setCategoria("Vendas");

        Operacao pagamento = new Operacao();
        pagamento.setDtHora(LocalDateTime.of(2026, 11, 15, 10, 0));
        pagamento.setContaBancaria(conta);
        pagamento.setTipoOperacao(TipoOperacao.PAGAMENTO);
        pagamento.setValorOperacao(2000.00);
        pagamento.setCategoria("Alimentos");

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(recebimento, pagamento));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        assertEquals(data, resultado.getDataReferencia());
        assertEquals("AO_VIVO", resultado.getOrigem());
        assertEquals(1, resultado.getLinhas().size());

        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(1, linha.getIdFilial());
        assertEquals("Paris 6", linha.getEmpresaRelatorio());
        assertEquals(10000.00, linha.getReceitaTotal(), 0.001);
        assertEquals(8700.00, linha.getReceitaLiquida(), 0.001);
        assertEquals(2000.00, linha.getMercadorias(), 0.001);
        assertEquals(0.229885, linha.getPercMercadorias(), 0.000001);
        assertEquals(6700.00, linha.getResultado(), 0.001);

        verify(operacaoRepository).findAllWithContaAndFilial();
    }

    @Test
    void deveIgnorarOperacoesDeTransferenciaNoCalculoDaDre() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao transferencia = new Operacao();
        transferencia.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        transferencia.setContaBancaria(conta);
        transferencia.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        transferencia.setValorOperacao(5000.00);
        transferencia.setCategoria("Transferência entre contas");

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(transferencia));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(0.00, linha.getReceitaTotal(), 0.001);
        assertEquals(0.00, linha.getReceitaLiquida(), 0.001);
        assertEquals(0.00, linha.getResultado(), 0.001);
        assertNull(linha.getPercMercadorias());
    }

    @Test
    void deveIgnorarOperacoesForaDoPeriodoConsultado() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao operacaoAntesDoPeriodo = new Operacao();
        operacaoAntesDoPeriodo.setDtHora(LocalDateTime.of(2026, 10, 31, 23, 59));
        operacaoAntesDoPeriodo.setContaBancaria(conta);
        operacaoAntesDoPeriodo.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        operacaoAntesDoPeriodo.setValorOperacao(5000.00);

        Operacao operacaoDepoisDoPeriodo = new Operacao();
        operacaoDepoisDoPeriodo.setDtHora(LocalDateTime.of(2026, 12, 1, 0, 0));
        operacaoDepoisDoPeriodo.setContaBancaria(conta);
        operacaoDepoisDoPeriodo.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        operacaoDepoisDoPeriodo.setValorOperacao(3000.00);

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(operacaoAntesDoPeriodo, operacaoDepoisDoPeriodo));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(0.00, linha.getReceitaTotal(), 0.001);
        assertEquals(0.00, linha.getReceitaLiquida(), 0.001);
        assertEquals(0.00, linha.getResultado(), 0.001);
        assertNull(linha.getPercMercadorias());
    }

    @Test
    void deveIgnorarOperacoesComDadosNulos() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        Operacao semData = new Operacao();
        semData.setContaBancaria(new ContaBancaria());
        semData.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        semData.setValorOperacao(1000.00);

        Operacao semConta = new Operacao();
        semConta.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        semConta.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        semConta.setValorOperacao(2000.00);

        Operacao semFilial = new Operacao();
        semFilial.setDtHora(LocalDateTime.of(2026, 11, 15, 10, 0));
        semFilial.setContaBancaria(new ContaBancaria());
        semFilial.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        semFilial.setValorOperacao(3000.00);

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(semData, semConta, semFilial));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(0.00, linha.getReceitaTotal(), 0.001);
        assertEquals(0.00, linha.getReceitaLiquida(), 0.001);
        assertEquals(0.00, linha.getResultado(), 0.001);
        assertNull(linha.getPercMercadorias());
    }

    @Test
    void deveIgnorarOperacoesDeOutrasFiliais() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filialConsultada = new Filial();
        filialConsultada.setIdFilial(1);
        filialConsultada.setRazaoSocial("Paris 6");

        Filial outraFilial = new Filial();
        outraFilial.setIdFilial(2);
        outraFilial.setRazaoSocial("Paris 6 Classique");

        ContaBancaria contaOutraFilial = new ContaBancaria();
        contaOutraFilial.setFilial(outraFilial);

        Operacao recebimentoOutraFilial = new Operacao();
        recebimentoOutraFilial.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        recebimentoOutraFilial.setContaBancaria(contaOutraFilial);
        recebimentoOutraFilial.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        recebimentoOutraFilial.setValorOperacao(5000.00);

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filialConsultada));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(recebimentoOutraFilial));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        assertEquals(1, resultado.getLinhas().size());

        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(1, linha.getIdFilial());
        assertEquals(0.00, linha.getReceitaTotal(), 0.001);
        assertEquals(0.00, linha.getResultado(), 0.001);

        verify(filialRepository).findById(1);
    }

    @Test
    void deveConsiderarValorNuloComoZero() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao operacao = new Operacao();
        operacao.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        operacao.setContaBancaria(conta);
        operacao.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        operacao.setValorOperacao(null);
        operacao.setCategoria("Vendas");

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(operacao));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(0.00, linha.getReceitaTotal(), 0.001);
        assertEquals(0.00, linha.getReceitaLiquida(), 0.001);
        assertEquals(0.00, linha.getMercadorias(), 0.001);
        assertEquals(0.00, linha.getResultado(), 0.001);
        assertNull(linha.getPercMercadorias());
    }

    @Test
    void deveIgnorarTransferenciaIdentificadaPelaRazaoSocial() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao transferencia = new Operacao();
        transferencia.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        transferencia.setContaBancaria(conta);
        transferencia.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        transferencia.setValorOperacao(5000.00);
        transferencia.setRazaoSocial("Transferência interna");

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(transferencia));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(0.00, linha.getReceitaTotal(), 0.001);
        assertEquals(0.00, linha.getResultado(), 0.001);
        assertNull(linha.getPercMercadorias());
    }

    @Test
    void deveConsultarTodasAsFiliaisAoVivoQuandoNaoExistiremSnapshots() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial1 = new Filial();
        filial1.setIdFilial(1);
        filial1.setRazaoSocial("Paris 6 Vaudeville");

        Filial filial2 = new Filial();
        filial2.setIdFilial(2);
        filial2.setRazaoSocial("Paris 6 Classique");

        when(dreDiarioRepository.findByDataReferenciaOrderByFilial_IdFilialAsc(data))
                .thenReturn(List.of());

        when(filialRepository.findAll())
                .thenReturn(List.of(filial1, filial2));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of());

        // Act
        DreRelatorioDto resultado = service.consultar(data, null);

        // Assert
        assertEquals("AO_VIVO", resultado.getOrigem());
        assertEquals(2, resultado.getLinhas().size());

        assertEquals("A3 - VAUDEVILLE", resultado.getLinhas().get(0).getEmpresaRelatorio());
        assertEquals("B3 - CLASSIQUE", resultado.getLinhas().get(1).getEmpresaRelatorio());

        verify(filialRepository).findAll();
        verify(operacaoRepository).findAllWithContaAndFilial();
    }

    @Test
    void deveLancarExcecaoQuandoFilialNaoForEncontradaNaConsulta() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 99))
                .thenReturn(List.of());

        when(filialRepository.findById(99))
                .thenReturn(Optional.empty());

        // Act + Assert
        assertThrows(
                FilialNaoEncontradaException.class,
                () -> service.consultar(data, 99)
        );

        verify(filialRepository).findById(99);
        verifyNoInteractions(operacaoRepository);
    }

    @Test
    void deveRetornarHistoricoVazioQuandoNaoExistiremRegistros() {
        // Arrange
        when(dreDiarioRepository.findAllByOrderByDataReferenciaDesc())
                .thenReturn(List.of());

        // Act
        List<DreHistoricoItemDto> resultado = service.historico(null);

        // Assert
        assertNotNull(resultado);
        assertTrue(resultado.isEmpty());

        verify(dreDiarioRepository).findAllByOrderByDataReferenciaDesc();
    }

    @Test
    void deveBuscarHistoricoDeUmaFilialEspecifica() {
        // Arrange
        Integer idFilial = 1;

        when(dreDiarioRepository
                .findByFilial_IdFilialOrderByDataReferenciaDesc(idFilial))
                .thenReturn(List.of());

        // Act
        List<DreHistoricoItemDto> resultado = service.historico(idFilial);

        // Assert
        assertNotNull(resultado);
        assertTrue(resultado.isEmpty());

        verify(dreDiarioRepository)
                .findByFilial_IdFilialOrderByDataReferenciaDesc(idFilial);

        verify(dreDiarioRepository, never())
                .findAllByOrderByDataReferenciaDesc();
    }

    @Test
    void deveAgruparSnapshotsComMesmaDataNoHistorico() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial1 = new Filial();
        filial1.setIdFilial(1);
        filial1.setRazaoSocial("Paris 6 Vaudeville");

        Filial filial2 = new Filial();
        filial2.setIdFilial(2);
        filial2.setRazaoSocial("Paris 6 Classique");

        DreDiario snapshot1 = new DreDiario();
        snapshot1.setDataReferencia(data);
        snapshot1.setFilial(filial1);
        snapshot1.setReceitaTotal(new BigDecimal("10000.00"));
        snapshot1.setReceitaLiquida(new BigDecimal("8700.00"));
        snapshot1.setMercadorias(new BigDecimal("2000.00"));
        snapshot1.setPercMercadorias(new BigDecimal("0.229885"));
        snapshot1.setResultado(new BigDecimal("6700.00"));

        DreDiario snapshot2 = new DreDiario();
        snapshot2.setDataReferencia(data);
        snapshot2.setFilial(filial2);
        snapshot2.setReceitaTotal(new BigDecimal("5000.00"));
        snapshot2.setReceitaLiquida(new BigDecimal("4350.00"));
        snapshot2.setMercadorias(new BigDecimal("1000.00"));
        snapshot2.setPercMercadorias(new BigDecimal("0.229885"));
        snapshot2.setResultado(new BigDecimal("3350.00"));

        when(dreDiarioRepository.findAllByOrderByDataReferenciaDesc())
                .thenReturn(List.of(snapshot1, snapshot2));

        // Act
        List<DreHistoricoItemDto> resultado = service.historico(null);

        // Assert
        assertEquals(1, resultado.size());

        DreHistoricoItemDto item = resultado.get(0);

        assertEquals(data, item.getDataReferencia());
        assertEquals(15000.00, item.getReceitaTotal(), 0.001);
        assertEquals(13050.00, item.getReceitaLiquida(), 0.001);
        assertEquals(3000.00, item.getMercadorias(), 0.001);
        assertEquals(0.229885, item.getPercMercadorias(), 0.000001);
        assertEquals(10050.00, item.getResultado(), 0.001);
    }

    @Test
    void deveSelecionarDataDeGeracaoMaisRecenteNoHistorico() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        DreDiario snapshotAntigo = new DreDiario();
        snapshotAntigo.setDataReferencia(data);
        snapshotAntigo.setFilial(filial);
        snapshotAntigo.setGeradoEm(LocalDateTime.of(2026, 12, 1, 10, 0));

        DreDiario snapshotRecente = new DreDiario();
        snapshotRecente.setDataReferencia(data);
        snapshotRecente.setFilial(filial);
        snapshotRecente.setGeradoEm(LocalDateTime.of(2026, 12, 2, 15, 30));

        when(dreDiarioRepository.findAllByOrderByDataReferenciaDesc())
                .thenReturn(List.of(snapshotAntigo, snapshotRecente));

        // Act
        List<DreHistoricoItemDto> resultado = service.historico(null);

        // Assert
        assertEquals(1, resultado.size());

        assertEquals(
                LocalDateTime.of(2026, 12, 2, 15, 30),
                resultado.get(0).getGeradoEm()
        );
    }

    @Test
    void deveRetornarGeradoEmNuloQuandoTodosSnapshotsForemNulos() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        DreDiario snapshot1 = new DreDiario();
        snapshot1.setDataReferencia(data);
        snapshot1.setFilial(filial);
        snapshot1.setGeradoEm(null);

        DreDiario snapshot2 = new DreDiario();
        snapshot2.setDataReferencia(data);
        snapshot2.setFilial(filial);
        snapshot2.setGeradoEm(null);

        when(dreDiarioRepository.findAllByOrderByDataReferenciaDesc())
                .thenReturn(List.of(snapshot1, snapshot2));

        // Act
        List<DreHistoricoItemDto> resultado = service.historico(null);

        // Assert
        assertEquals(1, resultado.size());
        assertNull(resultado.get(0).getGeradoEm());
    }

    @Test
    void deveGerarDreESalvarNovoSnapshot() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        DreGerarRequestDto request = new DreGerarRequestDto();
        request.setData(data);
        request.setIdFilial(1);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao recebimento = new Operacao();
        recebimento.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        recebimento.setContaBancaria(conta);
        recebimento.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        recebimento.setValorOperacao(10000.00);
        recebimento.setCategoria("Vendas");

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(recebimento));

        when(dreDiarioRepository.findByDataReferenciaAndFilial_IdFilial(data, 1))
                .thenReturn(Optional.empty());

        // Act
        DreRelatorioDto resultado = service.gerar(request);

        // Assert
        assertEquals(data, resultado.getDataReferencia());
        assertEquals("SNAPSHOT", resultado.getOrigem());
        assertEquals(1, resultado.getLinhas().size());

        verify(dreDiarioRepository).save(any(DreDiario.class));
    }

    @Test
    void deveAtualizarSnapshotExistente() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        DreGerarRequestDto request = new DreGerarRequestDto();
        request.setData(data);
        request.setIdFilial(1);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        DreDiario snapshotExistente = new DreDiario();
        snapshotExistente.setDataReferencia(data);
        snapshotExistente.setFilial(filial);
        snapshotExistente.setReceitaTotal(new BigDecimal("5000.00"));

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of());

        when(dreDiarioRepository.findByDataReferenciaAndFilial_IdFilial(data, 1))
                .thenReturn(Optional.of(snapshotExistente));

        // Act
        DreRelatorioDto resultado = service.gerar(request);

        // Assert
        assertEquals("SNAPSHOT", resultado.getOrigem());
        assertEquals(data, resultado.getDataReferencia());

        assertEquals(BigDecimal.ZERO.setScale(2),
                snapshotExistente.getReceitaTotal());

        verify(dreDiarioRepository).save(snapshotExistente);
    }

    @Test
    void deveLancarExcecaoAoGerarDreParaFilialInexistente() {
        // Arrange
        DreGerarRequestDto request = new DreGerarRequestDto();
        request.setData(LocalDate.of(2026, 11, 30));
        request.setIdFilial(99);

        when(filialRepository.findById(99))
                .thenReturn(Optional.empty());

        // Act + Assert
        assertThrows(
                FilialNaoEncontradaException.class,
                () -> service.gerar(request)
        );

        verify(filialRepository).findById(99);
        verifyNoInteractions(operacaoRepository);
        verify(dreDiarioRepository, never()).save(any(DreDiario.class));
    }

    @Test
    void deveGerarDreComDataPadraoQuandoRequestForNulo() {
        // Arrange
        LocalDate dataEsperada = service.dataPadrao();

        when(filialRepository.findAll())
                .thenReturn(List.of());

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of());

        // Act
        DreRelatorioDto resultado = service.gerar(null);

        // Assert
        assertEquals(dataEsperada, resultado.getDataReferencia());
        assertEquals("SNAPSHOT", resultado.getOrigem());
        assertTrue(resultado.getLinhas().isEmpty());

        verify(filialRepository).findAll();
        verify(operacaoRepository).findAllWithContaAndFilial();
        verify(dreDiarioRepository, never()).save(any(DreDiario.class));
    }

    @Test
    void deveSalvarValoresFinanceirosCorretosNoSnapshot() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        DreGerarRequestDto request = new DreGerarRequestDto();
        request.setData(data);
        request.setIdFilial(1);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao recebimento = new Operacao();
        recebimento.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        recebimento.setContaBancaria(conta);
        recebimento.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        recebimento.setValorOperacao(10000.00);

        when(filialRepository.findById(1)).thenReturn(Optional.of(filial));
        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(recebimento));
        when(dreDiarioRepository.findByDataReferenciaAndFilial_IdFilial(data, 1))
                .thenReturn(Optional.empty());

        // Act
        service.gerar(request);

        // Assert
        ArgumentCaptor<DreDiario> captor =
                ArgumentCaptor.forClass(DreDiario.class);

        verify(dreDiarioRepository).save(captor.capture());

        DreDiario salvo = captor.getValue();

        assertEquals(data, salvo.getDataReferencia());
        assertEquals(filial, salvo.getFilial());
        assertEquals(new BigDecimal("10000.00"), salvo.getReceitaTotal());
        assertEquals(new BigDecimal("8700.00"), salvo.getReceitaLiquida());
        assertEquals(BigDecimal.ZERO.setScale(2), salvo.getMercadorias());
        assertEquals(new BigDecimal("8700.00"), salvo.getResultado());
        assertNotNull(salvo.getGeradoEm());
    }

    @Test
    void deveSalvarPercentualDeMercadoriasNoSnapshot() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        DreGerarRequestDto request = new DreGerarRequestDto();
        request.setData(data);
        request.setIdFilial(1);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao recebimento = new Operacao();
        recebimento.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        recebimento.setContaBancaria(conta);
        recebimento.setTipoOperacao(TipoOperacao.RECEBIMENTO);
        recebimento.setValorOperacao(10000.00);
        recebimento.setCategoria("Vendas");

        Operacao pagamento = new Operacao();
        pagamento.setDtHora(LocalDateTime.of(2026, 11, 15, 10, 0));
        pagamento.setContaBancaria(conta);
        pagamento.setTipoOperacao(TipoOperacao.PAGAMENTO);
        pagamento.setValorOperacao(2000.00);
        pagamento.setCategoria("Alimentos");

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(recebimento, pagamento));

        when(dreDiarioRepository.findByDataReferenciaAndFilial_IdFilial(data, 1))
                .thenReturn(Optional.empty());

        // Act
        service.gerar(request);

        // Assert
        ArgumentCaptor<DreDiario> captor =
                ArgumentCaptor.forClass(DreDiario.class);

        verify(dreDiarioRepository).save(captor.capture());

        assertEquals(
                new BigDecimal("0.229885"),
                captor.getValue().getPercMercadorias()
        );
    }

    @Test
    void naoDeveSalvarSnapshotQuandoNaoExistiremFiliais() {
        // Arrange
        DreGerarRequestDto request = new DreGerarRequestDto();
        request.setData(LocalDate.of(2026, 11, 30));

        when(filialRepository.findAll()).thenReturn(List.of());
        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of());

        // Act
        DreRelatorioDto resultado = service.gerar(request);

        // Assert
        assertTrue(resultado.getLinhas().isEmpty());

        verify(dreDiarioRepository, never()).save(any(DreDiario.class));
    }

    @Test
    void deveSalvarPercentualNuloQuandoReceitaLiquidaForZero() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        DreGerarRequestDto request = new DreGerarRequestDto();
        request.setData(data);
        request.setIdFilial(1);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        when(filialRepository.findById(1)).thenReturn(Optional.of(filial));
        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of());
        when(dreDiarioRepository.findByDataReferenciaAndFilial_IdFilial(data, 1))
                .thenReturn(Optional.empty());

        // Act
        service.gerar(request);

        // Assert
        ArgumentCaptor<DreDiario> captor =
                ArgumentCaptor.forClass(DreDiario.class);

        verify(dreDiarioRepository).save(captor.capture());

        assertNull(captor.getValue().getPercMercadorias());
    }

    @Test
    void deveIdentificarMercadoriaPelaRazaoSocial() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao pagamento = new Operacao();
        pagamento.setDtHora(LocalDateTime.of(2026, 11, 15, 10, 0));
        pagamento.setContaBancaria(conta);
        pagamento.setTipoOperacao(TipoOperacao.PAGAMENTO);
        pagamento.setValorOperacao(2000.00);
        pagamento.setCategoria("Serviços");
        pagamento.setRazaoSocial("Fornecedor de bebidas");

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(pagamento));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(2000.00, linha.getMercadorias(), 0.001);
        assertNull(linha.getPercMercadorias());
        assertEquals(-2000.00, linha.getResultado(), 0.001);
    }

    @Test
    void deveIgnorarOperacaoComTipoNulo() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao operacao = new Operacao();
        operacao.setDtHora(LocalDateTime.of(2026, 11, 10, 10, 0));
        operacao.setContaBancaria(conta);
        operacao.setTipoOperacao(null);
        operacao.setValorOperacao(1000.00);

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(operacao));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(0.00, linha.getReceitaTotal(), 0.001);
        assertEquals(0.00, linha.getResultado(), 0.001);
        assertNull(linha.getPercMercadorias());
    }

    @Test
    void deveConsultarDreComDataPadraoQuandoDataForNula() {
        // Arrange
        LocalDate dataEsperada = service.dataPadrao();

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(dataEsperada, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of());

        // Act
        DreRelatorioDto resultado = service.consultar(null, 1);

        // Assert
        assertEquals(dataEsperada, resultado.getDataReferencia());
        assertEquals("AO_VIVO", resultado.getOrigem());

        verify(dreDiarioRepository)
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(dataEsperada, 1);
    }

    @Test
    void deveGerarDreComDataPadraoQuandoDataDaRequestForNula() {
        // Arrange
        DreGerarRequestDto request = new DreGerarRequestDto();
        request.setData(null);
        request.setIdFilial(1);

        LocalDate dataEsperada = service.dataPadrao();

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of());

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilial(dataEsperada, 1))
                .thenReturn(Optional.empty());

        // Act
        DreRelatorioDto resultado = service.gerar(request);

        // Assert
        assertEquals(dataEsperada, resultado.getDataReferencia());
        assertEquals("SNAPSHOT", resultado.getOrigem());

        verify(dreDiarioRepository).save(any(DreDiario.class));
    }

    @Test
    void deveLancarDataInvalidaExceptionQuandoValidarDataReceberNulo() throws Exception {
        // Arrange
        var metodo = DreService.class.getDeclaredMethod(
                "validarData",
                LocalDate.class
        );

        metodo.setAccessible(true);

        // Act
        InvocationTargetException excecao = assertThrows(
                InvocationTargetException.class,
                () -> metodo.invoke(service, (Object) null)
        );

        // Assert
        assertInstanceOf(DataInvalidaException.class, excecao.getCause());
    }

    @Test
    void deveRetornarValorOriginalQuandoMetodoNReceberValorValido() throws Exception {
        // Arrange
        var metodo = DreService.class.getDeclaredMethod("n", Double.class);
        metodo.setAccessible(true);

        // Act
        Double resultado = (Double) metodo.invoke(null, 150.50);

        // Assert
        assertEquals(150.50, resultado, 0.001);
    }

    @Test
    void deveRetornarZeroQuandoMetodoNReceberValorNulo() throws Exception {
        var metodo = DreService.class.getDeclaredMethod("n", Double.class);
        metodo.setAccessible(true);

        Double resultado = (Double) metodo.invoke(null, (Object) null);

        assertEquals(0.0, resultado, 0.001);
    }

    @Test
    void deveIgnorarPagamentoQuandoCategoriaERazaoSocialNaoForemMercadorias() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 11, 30);

        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");

        ContaBancaria conta = new ContaBancaria();
        conta.setFilial(filial);

        Operacao pagamento = new Operacao();
        pagamento.setDtHora(LocalDateTime.of(2026, 11, 15, 10, 0));
        pagamento.setContaBancaria(conta);
        pagamento.setTipoOperacao(TipoOperacao.PAGAMENTO);
        pagamento.setValorOperacao(2000.00);
        pagamento.setCategoria("Serviços");
        pagamento.setRazaoSocial("Cliente comum");

        when(dreDiarioRepository
                .findByDataReferenciaAndFilial_IdFilialOrderByFilial_IdFilialAsc(data, 1))
                .thenReturn(List.of());

        when(filialRepository.findById(1))
                .thenReturn(Optional.of(filial));

        when(operacaoRepository.findAllWithContaAndFilial())
                .thenReturn(List.of(pagamento));

        // Act
        DreRelatorioDto resultado = service.consultar(data, 1);

        // Assert
        DreLinhaDto linha = resultado.getLinhas().get(0);

        assertEquals(0.00, linha.getMercadorias(), 0.001);
        assertEquals(-2000.00, linha.getResultado(), 0.001);
        assertNull(linha.getPercMercadorias());
    }

}