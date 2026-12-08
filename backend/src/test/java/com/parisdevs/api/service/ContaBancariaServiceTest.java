
package com.parisdevs.api.service;

import com.parisdevs.api.repository.ContaBancariaRepository;
import com.parisdevs.api.repository.FilialRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.parisdevs.api.dto.ContaBancariaRequestDto;
import com.parisdevs.api.dto.ContaBancariaResponseDto;
import com.parisdevs.api.entity.Filial;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.parisdevs.api.entity.ContaBancaria;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class ContaBancariaServiceTest {

    @Mock
    private ContaBancariaRepository contaBancariaRepository;

    @Mock
    private FilialRepository filialRepository;

    @InjectMocks
    private ContaBancariaService service;

    @Test
    void deveRetornarTodasAsContasBancarias() {
        // Arrange
        ContaBancaria conta1 = new ContaBancaria();
        conta1.setIdContaBancaria(1L);

        ContaBancaria conta2 = new ContaBancaria();
        conta2.setIdContaBancaria(2L);

        List<ContaBancaria> contasEsperadas = List.of(conta1, conta2);

        when(contaBancariaRepository.findAll()).thenReturn(contasEsperadas);

        // Act
        List<ContaBancaria> resultado = service.listarContas();

        // Assert
        assertEquals(contasEsperadas, resultado);
        verify(contaBancariaRepository).findAll();
    }

    @Test
    void deveRetornarListaVaziaQuandoNaoExistiremContas() {
        // Arrange
        when(contaBancariaRepository.findAll()).thenReturn(List.of());

        // Act
        List<ContaBancaria> resultado = service.listarContas();

        // Assert
        assertTrue(resultado.isEmpty());
        verify(contaBancariaRepository).findAll();
    }

    @Test
    void deveRetornarContasDeUmaFilial() {
        // Arrange
        Integer idFilial = 1;

        ContaBancaria conta1 = new ContaBancaria();
        conta1.setIdContaBancaria(1L);

        ContaBancaria conta2 = new ContaBancaria();
        conta2.setIdContaBancaria(2L);

        List<ContaBancaria> contasEsperadas = List.of(conta1, conta2);

        when(contaBancariaRepository.findByFilial_IdFilial(idFilial))
                .thenReturn(contasEsperadas);

        // Act
        List<ContaBancaria> resultado = service.listarContasPorFilial(idFilial);

        // Assert
        assertEquals(contasEsperadas, resultado);
        verify(contaBancariaRepository).findByFilial_IdFilial(idFilial);
    }

    @Test
    void deveRetornarListaVaziaQuandoFilialNaoPossuirContas() {
        // Arrange
        Integer idFilial = 99;

        when(contaBancariaRepository.findByFilial_IdFilial(idFilial))
                .thenReturn(List.of());

        // Act
        List<ContaBancaria> resultado = service.listarContasPorFilial(idFilial);

        // Assert
        assertTrue(resultado.isEmpty());
        verify(contaBancariaRepository).findByFilial_IdFilial(idFilial);
    }

    private Filial criarFilialValida() {
        Filial filial = new Filial();
        filial.setIdFilial(1);
        filial.setRazaoSocial("Paris 6");
        return filial;
    }

    @Test
    void deveCadastrarContaBancariaComSucesso() {
        // Arrange
        Filial filial = criarFilialValida();

        ContaBancariaRequestDto dto = new ContaBancariaRequestDto();
        dto.setFkFilial(1);
        dto.setCodigoBanco("341");
        dto.setNomeInstituicao("Itaú");
        dto.setAgencia("1234");
        dto.setAgenciaDigito("5");
        dto.setNumeroConta("123456");
        dto.setTipoConta("Corrente");
        dto.setCpfCnpjTitular("12345678900");
        dto.setNomeTitular("Titular Teste");
        dto.setAtivo(true);

        when(filialRepository.findById(1))
                .thenReturn(java.util.Optional.of(filial));

        when(contaBancariaRepository.save(any(ContaBancaria.class)))
                .thenAnswer(invocacao -> {
                    ContaBancaria conta = invocacao.getArgument(0);
                    conta.setIdContaBancaria(10L);
                    conta.setSaldo(new java.math.BigDecimal("1500.00"));
                    return conta;
                });

        // Act
        ContaBancariaResponseDto resultado = service.cadastrar(dto);

        // Assert
        assertNotNull(resultado);
        assertEquals(10L, resultado.getIdContaBancaria());
        assertEquals("341", resultado.getCodigoBanco());
        assertEquals("Itaú", resultado.getNomeInstituicao());
        assertEquals("1234", resultado.getAgencia());
        assertEquals("123456", resultado.getNumeroConta());
        assertEquals("Corrente", resultado.getTipoConta());
        assertEquals("Titular Teste", resultado.getNomeTitular());
        assertTrue(resultado.getAtivo());
        assertEquals(new java.math.BigDecimal("1500.00"), resultado.getSaldo());
        assertNotNull(resultado.getFilial());
        assertEquals(1, resultado.getFilial().getIdFilial());

        verify(filialRepository).findById(1);
        verify(contaBancariaRepository).save(any(ContaBancaria.class));
    }

    @Test
    void deveLancarExcecaoQuandoFilialNaoExistirNoCadastro() {
        // Arrange
        ContaBancariaRequestDto dto = new ContaBancariaRequestDto();
        dto.setFkFilial(99);

        when(filialRepository.findById(99))
                .thenReturn(java.util.Optional.empty());

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> service.cadastrar(dto)
        );

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, excecao.getStatusCode());

        verify(filialRepository).findById(99);
        verify(contaBancariaRepository, never()).save(any(ContaBancaria.class));
    }

    @Test
    void deveAtualizarContaBancariaComSucesso() {
        // Arrange
        ContaBancaria contaExistente = new ContaBancaria();
        contaExistente.setIdContaBancaria(10L);
        contaExistente.setCodigoBanco("001");
        contaExistente.setNomeInstituicao("Banco do Brasil");
        contaExistente.setSaldo(new java.math.BigDecimal("2000.00"));

        Filial filial = criarFilialValida();

        ContaBancariaRequestDto dto = new ContaBancariaRequestDto();
        dto.setFkFilial(1);
        dto.setCodigoBanco("341");
        dto.setNomeInstituicao("Itaú");
        dto.setAgencia("1234");
        dto.setAgenciaDigito("5");
        dto.setNumeroConta("123456");
        dto.setTipoConta("Corrente");
        dto.setCpfCnpjTitular("12345678900");
        dto.setNomeTitular("Titular Teste");
        dto.setAtivo(true);

        when(contaBancariaRepository.findById(10L))
                .thenReturn(java.util.Optional.of(contaExistente));

        when(filialRepository.findById(1))
                .thenReturn(java.util.Optional.of(filial));

        when(contaBancariaRepository.save(any(ContaBancaria.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));

        // Act
        ContaBancariaResponseDto resultado = service.atualizar(10L, dto);

        // Assert
        assertNotNull(resultado);
        assertEquals(10L, resultado.getIdContaBancaria());
        assertEquals("341", resultado.getCodigoBanco());
        assertEquals("Itaú", resultado.getNomeInstituicao());
        assertEquals("1234", resultado.getAgencia());
        assertEquals("123456", resultado.getNumeroConta());
        assertEquals("Corrente", resultado.getTipoConta());
        assertEquals("Titular Teste", resultado.getNomeTitular());
        assertTrue(resultado.getAtivo());
        assertEquals(new java.math.BigDecimal("2000.00"), resultado.getSaldo());
        assertEquals(1, resultado.getFilial().getIdFilial());

        verify(contaBancariaRepository).findById(10L);
        verify(filialRepository).findById(1);
        verify(contaBancariaRepository).save(contaExistente);
    }

    @Test
    void deveLancarExcecaoQuandoContaNaoExistirNaAtualizacao() {
        // Arrange
        Long idConta = 99L;

        ContaBancariaRequestDto dto = new ContaBancariaRequestDto();
        dto.setFkFilial(1);

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(java.util.Optional.empty());

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> service.atualizar(idConta, dto)
        );

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, excecao.getStatusCode());

        verify(contaBancariaRepository).findById(idConta);
        verify(filialRepository, never()).findById(anyInt());
        verify(contaBancariaRepository, never()).save(any(ContaBancaria.class));
    }

    @Test
    void deveLancarExcecaoQuandoFilialNaoExistirNaAtualizacao() {
        // Arrange
        Long idConta = 10L;

        ContaBancaria contaExistente = new ContaBancaria();
        contaExistente.setIdContaBancaria(idConta);

        ContaBancariaRequestDto dto = new ContaBancariaRequestDto();
        dto.setFkFilial(99);

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(java.util.Optional.of(contaExistente));

        when(filialRepository.findById(99))
                .thenReturn(java.util.Optional.empty());

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> service.atualizar(idConta, dto)
        );

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, excecao.getStatusCode());

        verify(contaBancariaRepository).findById(idConta);
        verify(filialRepository).findById(99);
        verify(contaBancariaRepository, never()).save(any(ContaBancaria.class));
    }

    @Test
    void deveDeletarContaBancariaComSucesso() {
        // Arrange
        Long idConta = 10L;

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(idConta);

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(java.util.Optional.of(conta));

        // Act
        service.deletar(idConta);

        // Assert
        verify(contaBancariaRepository).findById(idConta);
        verify(contaBancariaRepository).delete(conta);
    }

    @Test
    void deveLancarExcecaoQuandoContaNaoExistirNaDelecao() {
        // Arrange
        Long idConta = 99L;

        when(contaBancariaRepository.findById(idConta))
                .thenReturn(java.util.Optional.empty());

        // Act
        ResponseStatusException excecao = assertThrows(
                ResponseStatusException.class,
                () -> service.deletar(idConta)
        );

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, excecao.getStatusCode());

        verify(contaBancariaRepository).findById(idConta);
        verify(contaBancariaRepository, never()).delete(any(ContaBancaria.class));
    }

}
