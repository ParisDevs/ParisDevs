package com.parisdevs.api.service;

import com.parisdevs.api.repository.DashboardRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.parisdevs.api.dto.DashboardKpiDto;
import com.parisdevs.api.enums.TipoOperacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private DashboardRepository dashboardRepository;

    @InjectMocks
    private DashboardService service;

    @Test
    void deveRetornarKpisCorretamente() {
        // Arrange
        LocalDate inicio = LocalDate.of(2026, 1, 1);
        LocalDate fim = LocalDate.of(2026, 1, 31);
        Integer idFilial = 1;

        when(dashboardRepository.saldoConsolidado(idFilial))
                .thenReturn(new BigDecimal("25000.00"));

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.RECEBIMENTO),
                eq(idFilial)
        )).thenReturn(18000.00);

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.PAGAMENTO),
                eq(idFilial)
        )).thenReturn(9200.00);

        // Act
        DashboardKpiDto resultado = service.buscarKpis(inicio, fim, idFilial);

        // Assert
        assertNotNull(resultado);
        assertEquals(new BigDecimal("25000.00"), resultado.saldoConsolidado());
        assertEquals(new BigDecimal("18000.00"), resultado.entradas());
        assertEquals(new BigDecimal("9200.00"), resultado.saidas());
        assertEquals(new BigDecimal("8800.00"), resultado.resultado());

        verify(dashboardRepository).saldoConsolidado(idFilial);
        verify(dashboardRepository).somaOperacoes(
                inicio.atStartOfDay(),
                fim.atStartOfDay(),
                TipoOperacao.RECEBIMENTO,
                idFilial
        );
        verify(dashboardRepository).somaOperacoes(
                inicio.atStartOfDay(),
                fim.atStartOfDay(),
                TipoOperacao.PAGAMENTO,
                idFilial
        );
    }

    @Test
    void deveLancarExcecaoQuandoDataInicialForNula() {
        // Arrange
        LocalDate fim = LocalDate.of(2026, 1, 31);

        // Act
        IllegalArgumentException excecao = assertThrows(
                IllegalArgumentException.class,
                () -> service.buscarKpis(null, fim, 1)
        );

        // Assert
        assertEquals("O período informado é inválido.", excecao.getMessage());

        verifyNoInteractions(dashboardRepository);
    }

    @Test
    void deveLancarExcecaoQuandoDataFinalForNula() {
        // Arrange
        LocalDate inicio = LocalDate.of(2026, 1, 1);

        // Act
        IllegalArgumentException excecao = assertThrows(
                IllegalArgumentException.class,
                () -> service.buscarKpis(inicio, null, 1)
        );

        // Assert
        assertEquals("O período informado é inválido.", excecao.getMessage());

        verifyNoInteractions(dashboardRepository);
    }

    @Test
    void deveLancarExcecaoQuandoDatasForemIguais() {
        // Arrange
        LocalDate data = LocalDate.of(2026, 1, 15);

        // Act
        IllegalArgumentException excecao = assertThrows(
                IllegalArgumentException.class,
                () -> service.buscarKpis(data, data, 1)
        );

        // Assert
        assertEquals("O período informado é inválido.", excecao.getMessage());

        verifyNoInteractions(dashboardRepository);
    }

    @Test
    void deveLancarExcecaoQuandoDataInicialForPosteriorADataFinal() {
        // Arrange
        LocalDate inicio = LocalDate.of(2026, 1, 31);
        LocalDate fim = LocalDate.of(2026, 1, 1);

        // Act
        IllegalArgumentException excecao = assertThrows(
                IllegalArgumentException.class,
                () -> service.buscarKpis(inicio, fim, 1)
        );

        // Assert
        assertEquals("O período informado é inválido.", excecao.getMessage());

        verifyNoInteractions(dashboardRepository);
    }

    @Test
    void deveConverterValoresNulosParaZero() {
        // Arrange
        LocalDate inicio = LocalDate.of(2026, 1, 1);
        LocalDate fim = LocalDate.of(2026, 1, 31);

        when(dashboardRepository.saldoConsolidado(null))
                .thenReturn(null);

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.RECEBIMENTO),
                isNull()
        )).thenReturn(null);

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.PAGAMENTO),
                isNull()
        )).thenReturn(null);

        // Act
        DashboardKpiDto resultado = service.buscarKpis(inicio, fim, null);

        // Assert
        assertEquals(BigDecimal.ZERO, resultado.saldoConsolidado());
        assertEquals(BigDecimal.ZERO, resultado.entradas());
        assertEquals(BigDecimal.ZERO, resultado.saidas());
        assertEquals(BigDecimal.ZERO, resultado.resultado());

        // Verify
        verify(dashboardRepository).saldoConsolidado(null);

        verify(dashboardRepository).somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.RECEBIMENTO),
                isNull()
        );

        verify(dashboardRepository).somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.PAGAMENTO),
                isNull()
        );
    }

    @Test
    void deveArredondarValoresBigDecimalParaDuasCasas() {
        // Arrange
        LocalDate inicio = LocalDate.of(2026, 1, 1);
        LocalDate fim = LocalDate.of(2026, 1, 31);

        when(dashboardRepository.saldoConsolidado(1))
                .thenReturn(new BigDecimal("1500.456"));

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.RECEBIMENTO),
                eq(1)
        )).thenReturn(1000.00);

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.PAGAMENTO),
                eq(1)
        )).thenReturn(500.00);

        // Act
        DashboardKpiDto resultado = service.buscarKpis(inicio, fim, 1);

        // Assert
        assertEquals(new BigDecimal("1500.46"), resultado.saldoConsolidado());
    }

    @Test
    void deveConverterDoubleParaBigDecimalComDuasCasas() {
        // Arrange
        LocalDate inicio = LocalDate.of(2026, 1, 1);
        LocalDate fim = LocalDate.of(2026, 1, 31);

        when(dashboardRepository.saldoConsolidado(1))
                .thenReturn(new BigDecimal("1000.00"));

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.RECEBIMENTO),
                eq(1)
        )).thenReturn(1500.456);

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.PAGAMENTO),
                eq(1)
        )).thenReturn(500.00);

        // Act
        DashboardKpiDto resultado = service.buscarKpis(inicio, fim, 1);

        // Assert
        assertEquals(new BigDecimal("1500.46"), resultado.entradas());
        assertEquals(new BigDecimal("500.00"), resultado.saidas());
        assertEquals(new BigDecimal("1000.46"), resultado.resultado());
    }

    @Test
    void deveRetornarResultadoNegativoQuandoSaidasForemMaioresQueEntradas() {
        // Arrange
        LocalDate inicio = LocalDate.of(2026, 1, 1);
        LocalDate fim = LocalDate.of(2026, 1, 31);

        when(dashboardRepository.saldoConsolidado(1))
                .thenReturn(new BigDecimal("1000.00"));

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.RECEBIMENTO),
                eq(1)
        )).thenReturn(500.00);

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.PAGAMENTO),
                eq(1)
        )).thenReturn(800.00);

        // Act
        DashboardKpiDto resultado = service.buscarKpis(inicio, fim, 1);

        // Assert
        assertEquals(new BigDecimal("-300.00"), resultado.resultado());
    }

    @Test
    void deveRetornarResultadoZeroQuandoEntradasForemIguaisAsSaidas() {
        // Arrange
        LocalDate inicio = LocalDate.of(2026, 1, 1);
        LocalDate fim = LocalDate.of(2026, 1, 31);

        when(dashboardRepository.saldoConsolidado(1))
                .thenReturn(new BigDecimal("1000.00"));

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.RECEBIMENTO),
                eq(1)
        )).thenReturn(1000.00);

        when(dashboardRepository.somaOperacoes(
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                eq(TipoOperacao.PAGAMENTO),
                eq(1)
        )).thenReturn(1000.00);

        // Act
        DashboardKpiDto resultado = service.buscarKpis(inicio, fim, 1);

        // Assert
        assertEquals(new BigDecimal("0.00"), resultado.resultado());
    }

}