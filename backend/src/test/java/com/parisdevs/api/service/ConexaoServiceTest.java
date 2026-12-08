package com.parisdevs.api.service;

import com.parisdevs.api.dto.ConexaoResponseDto;
import com.parisdevs.api.entity.ConexaoBancaria;
import com.parisdevs.api.entity.ContaBancaria;
import com.parisdevs.api.entity.Filial;
import com.parisdevs.api.enums.AmbienteConexao;
import com.parisdevs.api.enums.ProvedorBancario;
import com.parisdevs.api.enums.StatusConexao;
import com.parisdevs.api.exception.ConexaoNaoEncontradaException;
import com.parisdevs.api.integration.XpDataAccessClient;
import com.parisdevs.api.repository.ConexaoBancariaRepository;
import com.parisdevs.api.repository.ContaBancariaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.parisdevs.api.dto.ConexaoRequestDto;
import org.springframework.web.server.ResponseStatusException;
import com.parisdevs.api.exception.ContaBancariaNaoEncontradaException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConexaoServiceTest {

    @Mock
    private ConexaoBancariaRepository conexaoRepository;

    @Mock
    private ContaBancariaRepository contaRepository;

    @Mock
    private ProvedorCredencialService credenciais;

    @Mock
    private XpDataAccessClient xp;

    private ConexaoService service;

    @BeforeEach
    void setUp() {
        service = new ConexaoService(
                conexaoRepository,
                contaRepository,
                credenciais,
                xp,
                false,
                false
        );
    }


    @Test
    void deveRetornarListaVaziaQuandoNaoExistiremConexoes() {
        // Arrange
        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of());

        // Act
        var resultado = service.listar();

        // Assert
        assertNotNull(resultado);
        assertTrue(resultado.isEmpty());

        verify(conexaoRepository).findAllWithConta();
    }


    @Test
    void deveRetornarConexoesConvertidasEmDto() {
        // Arrange
        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setNomeInstituicao("Banco Itaú");
        conta.setAgencia("1234");
        conta.setNumeroConta("123456-7");
        conta.setSaldo(new BigDecimal("1500.00"));

        Filial filial = new Filial();
        filial.setRazaoSocial("Paris 6");

        conta.setFilial(filial);

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(10L);
        conexao.setContaBancaria(conta);
        conexao.setProvedor(ProvedorBancario.ITAU);
        conexao.setAmbiente(AmbienteConexao.SANDBOX);
        conexao.setStatus(StatusConexao.DESCONECTADA);

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao));

        when(credenciais.configurado(ProvedorBancario.ITAU))
                .thenReturn(true);

        // Act
        var resultado = service.listar();

        // Assert
        assertEquals(1, resultado.size());
        assertEquals(10L, resultado.get(0).idConexao());
        assertEquals(1L, resultado.get(0).idContaBancaria());
        assertEquals("Banco Itaú", resultado.get(0).nomeInstituicao());
        assertEquals("Paris 6", resultado.get(0).filial());
        assertEquals("ITAU", resultado.get(0).provedor());
        assertEquals("SANDBOX", resultado.get(0).ambiente());
        assertEquals("DESCONECTADA", resultado.get(0).status());
        assertTrue(resultado.get(0).credencialConfigurada());

        verify(conexaoRepository).findAllWithConta();
        verify(credenciais).configurado(ProvedorBancario.ITAU);
        verify(xp, never()).pendencias(any());
    }

    @Test
    void deveUtilizarTipoDaContaQuandoInformadoEstiverEmBranco() {
        ContaBancaria conta = criarContaValida();
        conta.setTipoConta("POUPANCA");

        String resultado = ConexaoService.tipoItau("   ", conta);

        assertEquals("savings_account", resultado);
    }

    @Test
    void deveRetornarConexaoQuandoIdExistir() {
        // Arrange
        Long id = 10L;

        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(id);

        when(conexaoRepository.findById(id))
                .thenReturn(Optional.of(conexao));

        // Act
        ConexaoBancaria resultado = service.buscar(id);

        // Assert
        assertNotNull(resultado);
        assertEquals(id, resultado.getIdConexao());

        verify(conexaoRepository).findById(id);
    }

    @Test
    void deveIdentificarPoupancaPeloTermoSavingInformado() {
        ContaBancaria conta = criarContaValida();

        String resultado = ConexaoService.tipoItau("saving", conta);

        assertEquals("savings_account", resultado);
    }


    @Test
    void deveLancarExcecaoQuandoConexaoNaoExistir() {
        // Arrange
        Long id = 99L;

        when(conexaoRepository.findById(id))
                .thenReturn(Optional.empty());

        // Act e Assert
        assertThrows(
                ConexaoNaoEncontradaException.class,
                () -> service.buscar(id)
        );

        verify(conexaoRepository).findById(id);
    }

    @Test
    void deveLancarBadRequestQuandoDtoForNulo() {
        // Act
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.criar(null)
        );

        // Assert
        assertEquals(400, ex.getStatusCode().value());

        verify(conexaoRepository, never())
                .save(any(ConexaoBancaria.class));
    }

    @Test
    void deveLancarBadRequestQuandoIdContaNaoForInformado() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                null, "ITAU", "SANDBOX",
                null, null, null, null, false
        );

        // Act
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.criar(dto)
        );

        // Assert
        assertEquals(400, ex.getStatusCode().value());

        verify(conexaoRepository, never())
                .save(any(ConexaoBancaria.class));
    }

    @Test
    void deveLancarBadRequestQuandoProvedorForNulo() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, null, "SANDBOX",
                null, null, null, null, false
        );

        // Act
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.criar(dto)
        );

        // Assert
        assertEquals(400, ex.getStatusCode().value());

        verify(conexaoRepository, never())
                .save(any(ConexaoBancaria.class));
    }

    @Test
    void deveLancarBadRequestQuandoProvedorForInvalido() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "BANCO_INVALIDO", "SANDBOX",
                null, null, null, null, false
        );

        // Act
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.criar(dto)
        );

        // Assert
        assertEquals(400, ex.getStatusCode().value());

        verify(conexaoRepository, never())
                .save(any(ConexaoBancaria.class));
    }

    @Test
    void deveLancarBadRequestQuandoAmbienteForInvalido() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "AMBIENTE_INVALIDO",
                null, null, null, null, false
        );

        // Act
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.criar(dto)
        );

        // Assert
        assertEquals(400, ex.getStatusCode().value());

        verify(conexaoRepository, never())
                .save(any(ConexaoBancaria.class));
    }

    @Test
    void deveLancarConflictQuandoContaJaPossuirConexao() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "SANDBOX",
                null, null, null, null, false
        );

        ConexaoBancaria conexaoExistente = new ConexaoBancaria();

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.of(conexaoExistente));

        // Act
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.criar(dto)
        );

        // Assert
        assertEquals(409, ex.getStatusCode().value());

        verify(conexaoRepository, never())
                .save(any(ConexaoBancaria.class));

        verifyNoInteractions(contaRepository);
    }

    @Test
    void deveLancarExcecaoQuandoContaBancariaNaoExistir() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "SANDBOX",
                null, null, null, null, false
        );

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());

        when(contaRepository.findById(1L))
                .thenReturn(Optional.empty());

        // Act e Assert
        assertThrows(
                ContaBancariaNaoEncontradaException.class,
                () -> service.criar(dto)
        );

        verify(conexaoRepository, never())
                .save(any(ConexaoBancaria.class));
    }

    @Test
    void deveCriarConexaoItauComStatusDesconectada() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "SANDBOX",
                "7", null, null, null, false
        );

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setAgencia("1234");
        conta.setNumeroConta("123456");

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L))
                .thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocation -> {
                    ConexaoBancaria conexao = invocation.getArgument(0);
                    conexao.setIdConexao(10L);
                    return conexao;
                });
        when(credenciais.configurado(ProvedorBancario.ITAU))
                .thenReturn(true);

        // Act
        var resultado = service.criar(dto);

        // Assert
        assertEquals("ITAU", resultado.provedor());
        assertEquals("DESCONECTADA", resultado.status());
        assertNotNull(resultado.statementId());

        verify(conexaoRepository).save(any(ConexaoBancaria.class));
    }

    @Test
    void deveCriarConexaoXpComStatusAguardandoAutorizacao() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "XP", "SANDBOX",
                null, null, null, null, false
        );

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L))
                .thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocation -> {
                    ConexaoBancaria conexao = invocation.getArgument(0);
                    conexao.setIdConexao(10L);
                    return conexao;
                });
        when(credenciais.configurado(ProvedorBancario.XP))
                .thenReturn(true);
        when(xp.pendencias(any(ConexaoBancaria.class)))
                .thenReturn(List.of("Pendência de teste"));

        // Act
        var resultado = service.criar(dto);

        // Assert
        assertEquals("XP", resultado.provedor());
        assertEquals("AGUARDANDO_AUTORIZACAO", resultado.status());
        assertEquals(List.of("Pendência de teste"), resultado.faltas());

        verify(conexaoRepository).save(any(ConexaoBancaria.class));
        verify(xp).pendencias(any(ConexaoBancaria.class));
    }

    @Test
    void deveCriarConexaoPluggyComStatusDesconectada() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "PLUGGY", "SANDBOX",
                null, null, null, null, false
        );

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L))
                .thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocation -> {
                    ConexaoBancaria conexao = invocation.getArgument(0);
                    conexao.setIdConexao(10L);
                    return conexao;
                });
        when(credenciais.configurado(ProvedorBancario.PLUGGY))
                .thenReturn(false);

        // Act
        var resultado = service.criar(dto);

        // Assert
        assertEquals("PLUGGY", resultado.provedor());
        assertEquals("DESCONECTADA", resultado.status());

        verify(conexaoRepository).save(any(ConexaoBancaria.class));
        verify(xp, never()).pendencias(any());
    }

    @Test
    void deveAceitarProvedorComLetrasMinusculasEEspacos() {
        // Arrange
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, " pluggy ", "SANDBOX",
                null, null, null, null, false
        );

        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L))
                .thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(credenciais.configurado(ProvedorBancario.PLUGGY))
                .thenReturn(false);

        // Act
        var resultado = service.criar(dto);

        // Assert
        assertEquals("PLUGGY", resultado.provedor());
        assertEquals("SANDBOX", resultado.ambiente());
    }

    @Test
    void devePermitirProducaoParaItauQuandoHabilitado() {
        ConexaoService serviceProducao = new ConexaoService(
                conexaoRepository,
                contaRepository,
                credenciais,
                xp,
                true,
                false
        );

        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "PRODUCAO", "7",
                null, null, null, false
        );

        ContaBancaria conta = criarContaValida();

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L)).thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));
        when(credenciais.configurado(ProvedorBancario.ITAU)).thenReturn(true);

        ConexaoResponseDto resposta = serviceProducao.criar(dto);

        assertEquals("PRODUCAO", resposta.ambiente());
        assertEquals("ITAU", resposta.provedor());
    }

    @Test
    void deveBloquearProducaoParaItauQuandoDesabilitado() {
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "PRODUCAO", "7",
                null, null, null, false
        );

        assertThrows(ResponseStatusException.class,
                () -> service.criar(dto));

        verify(conexaoRepository, never()).save(any());
    }

    @Test
    void devePermitirProducaoParaPluggyQuandoHabilitado() {
        ConexaoService serviceProducao = new ConexaoService(
                conexaoRepository,
                contaRepository,
                credenciais,
                xp,
                false,
                true
        );

        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "PLUGGY", "PRODUCAO", null,
                null, null, null, false
        );

        ContaBancaria conta = criarContaValida();

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L)).thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));
        when(credenciais.configurado(ProvedorBancario.PLUGGY)).thenReturn(true);

        ConexaoResponseDto resposta = serviceProducao.criar(dto);

        assertEquals("PRODUCAO", resposta.ambiente());
        assertEquals("PLUGGY", resposta.provedor());
    }

    @Test
    void deveBloquearProducaoParaPluggyQuandoDesabilitado() {
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "PLUGGY", "PRODUCAO", null,
                null, null, null, false
        );

        assertThrows(ResponseStatusException.class,
                () -> service.criar(dto));

        verify(conexaoRepository, never()).save(any());
    }

    @Test
    void deveBloquearProducaoParaXpMesmoComFlagsHabilitadas() {
        ConexaoService serviceProducao = new ConexaoService(
                conexaoRepository,
                contaRepository,
                credenciais,
                xp,
                true,
                true
        );

        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "XP", "PRODUCAO", null,
                null, null, null, false
        );

        assertThrows(ResponseStatusException.class,
                () -> serviceProducao.criar(dto));

        verify(conexaoRepository, never()).save(any());
    }

    @Test
    void deveRemoverEspacosDosCamposDeTextoAoCriarConexao() {
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "PLUGGY", "SANDBOX", " 7 ",
                null, "  meu-cname  ", " 127.0.0.1 ", true
        );

        ContaBancaria conta = criarContaValida();

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L)).thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));
        when(credenciais.configurado(ProvedorBancario.PLUGGY)).thenReturn(true);

        ConexaoResponseDto resposta = service.criar(dto);

        ArgumentCaptor<ConexaoBancaria> captor =
                ArgumentCaptor.forClass(ConexaoBancaria.class);

        verify(conexaoRepository).save(captor.capture());

        ConexaoBancaria salva = captor.getValue();

        assertEquals("7", salva.getDigitoVerificador());
        assertEquals("meu-cname", salva.getCname());
        assertEquals("127.0.0.1", salva.getIps());
    }

    @Test
    void deveSubstituirCamposDeTextoNulosPorVazio() {
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "PLUGGY", "SANDBOX", null,
                null, null, null, null
        );

        ContaBancaria conta = criarContaValida();

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L)).thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));
        when(credenciais.configurado(ProvedorBancario.PLUGGY)).thenReturn(true);

        service.criar(dto);

        ArgumentCaptor<ConexaoBancaria> captor =
                ArgumentCaptor.forClass(ConexaoBancaria.class);

        verify(conexaoRepository).save(captor.capture());

        ConexaoBancaria salva = captor.getValue();

        assertEquals("", salva.getDigitoVerificador());
        assertEquals("", salva.getCname());
        assertEquals("", salva.getIps());
        assertFalse(salva.getAvaliacaoSolicitada());
    }

    @Test
    void deveIdentificarContaItauComoPoupancaPeloTipoInformado() {
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "SANDBOX", "7",
                "Poupança", null, null, false
        );

        ContaBancaria conta = criarContaValida();

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L)).thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));
        when(credenciais.configurado(ProvedorBancario.ITAU)).thenReturn(true);

        service.criar(dto);

        ArgumentCaptor<ConexaoBancaria> captor =
                ArgumentCaptor.forClass(ConexaoBancaria.class);

        verify(conexaoRepository).save(captor.capture());

        assertEquals("savings_account",
                captor.getValue().getTipoContaItau());
    }

    @Test
    void deveIdentificarContaItauComoCorrentePeloTipoDaContaBancaria() {
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "SANDBOX", "7",
                null, null, null, false
        );

        ContaBancaria conta = criarContaValida();
        conta.setTipoConta("CORRENTE");

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L)).thenReturn(Optional.of(conta));
        when(conexaoRepository.save(any(ConexaoBancaria.class)))
                .thenAnswer(invocacao -> invocacao.getArgument(0));
        when(credenciais.configurado(ProvedorBancario.ITAU)).thenReturn(true);

        service.criar(dto);

        ArgumentCaptor<ConexaoBancaria> captor =
                ArgumentCaptor.forClass(ConexaoBancaria.class);

        verify(conexaoRepository).save(captor.capture());

        assertEquals("current_account",
                captor.getValue().getTipoContaItau());
    }

    @Test
    void deveIdentificarPoupancaPeloTipoCadastradoNaConta() {
        ContaBancaria conta = criarContaValida();
        conta.setTipoConta("POUPANCA");

        String resultado = ConexaoService.tipoItau(null, conta);

        assertEquals("savings_account", resultado);
    }

    @Test
    void deveIdentificarContaItauComoCorrentePeloTipoInformado() {
        ContaBancaria conta = criarContaValida();

        String resultado = ConexaoService.tipoItau("corrente", conta);

        assertEquals("current_account", resultado);
    }

    @Test
    void deveLancarBadRequestQuandoStatementItauForInvalido() {
        ConexaoRequestDto dto = new ConexaoRequestDto(
                1L, "ITAU", "SANDBOX", "7",
                null, null, null, false
        );

        ContaBancaria conta = criarContaValida();
        conta.setAgencia("12");
        conta.setNumeroConta("123");

        when(conexaoRepository.findByContaBancaria_IdContaBancaria(1L))
                .thenReturn(Optional.empty());
        when(contaRepository.findById(1L)).thenReturn(Optional.of(conta));

        assertThrows(ResponseStatusException.class,
                () -> service.criar(dto));

        verify(conexaoRepository, never()).save(any());
    }

    @Test
    void deveRemoverConexaoQuandoIdExistir() {
        ConexaoBancaria conexao = new ConexaoBancaria();

        when(conexaoRepository.findById(1L))
                .thenReturn(Optional.of(conexao));

        service.remover(1L);

        verify(conexaoRepository).delete(conexao);
    }

    @Test
    void deveLancarExcecaoAoRemoverConexaoInexistente() {
        when(conexaoRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(ConexaoNaoEncontradaException.class,
                () -> service.remover(1L));

        verify(conexaoRepository, never()).delete(any());
    }

    @Test
    void deveRetornarPendenciasQuandoProvedorForXp() {
        ConexaoBancaria conexao = new ConexaoBancaria();
        conexao.setIdConexao(1L);
        conexao.setProvedor(ProvedorBancario.XP);
        conexao.setAmbiente(AmbienteConexao.SANDBOX);
        conexao.setStatus(StatusConexao.AGUARDANDO_AUTORIZACAO);

        ContaBancaria conta = criarContaValida();
        conexao.setContaBancaria(conta);

        List<String> pendencias = List.of(
                "Credencial não configurada",
                "Autorização pendente"
        );

        when(conexaoRepository.findAllWithConta())
                .thenReturn(List.of(conexao));
        when(xp.pendencias(conexao)).thenReturn(pendencias);
        when(credenciais.configurado(ProvedorBancario.XP)).thenReturn(false);

        ConexaoResponseDto resposta = service.listar().get(0);

        assertEquals(pendencias, resposta.faltas());
        verify(xp).pendencias(conexao);
    }

    private ContaBancaria criarContaValida() {
        ContaBancaria conta = new ContaBancaria();
        conta.setIdContaBancaria(1L);
        conta.setAgencia("1234");
        conta.setNumeroConta("123456");
        conta.setTipoConta("CORRENTE");

        return conta;
    }
}
