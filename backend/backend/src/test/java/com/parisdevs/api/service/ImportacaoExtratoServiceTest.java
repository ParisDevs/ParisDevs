package com.parisdevs.api.service;

import com.parisdevs.api.dto.ContaOfxDTO;
import com.parisdevs.api.dto.ImportacaoExtratoResponse;
import com.parisdevs.api.dto.TransacaoOfxDTO;
import com.parisdevs.api.entity.ContaBancaria;
import com.parisdevs.api.entity.Filial;
import com.parisdevs.api.entity.Operacao;
import com.parisdevs.api.entity.Usuario;
import com.parisdevs.api.enums.OrigemDados;
import com.parisdevs.api.enums.TipoOperacao;
import com.parisdevs.api.parser.OfxParser;
import com.parisdevs.api.repository.ContaBancariaRepository;
import com.parisdevs.api.repository.OperacaoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImportacaoExtratoServiceTest {

    @Mock
    private OfxParser ofxParser;

    @Mock
    private AuthUsuario authUsuario;

    @Mock
    private ContaBancariaRepository contaBancariaRepository;

    @Mock
    private OperacaoRepository operacaoRepository;

    @Mock
    private MultipartFile arquivo;

    private ImportacaoExtratoService service;
    private ContaBancaria conta;

    @BeforeEach
    void preparar() throws Exception {
        service = new ImportacaoExtratoService(
                ofxParser,
                authUsuario,
                contaBancariaRepository,
                operacaoRepository
        );

        Filial filial = new Filial();
        filial.setIdFilial(1);

        Usuario usuario = new Usuario();
        usuario.setFilial(filial);

        conta = new ContaBancaria();
        conta.setIdContaBancaria(10L);
        conta.setFilial(filial);
        conta.setCodigoBanco("341");
        conta.setNumeroConta("12345-6");
        conta.setNomeInstituicao("Banco Teste");
        conta.setAtivo(true);
        conta.setSaldo(new BigDecimal("100.00"));

        when(authUsuario.obrigatorio()).thenReturn(usuario);
        when(arquivo.getInputStream()).thenReturn(InputStream.nullInputStream());
    }

    @Test
    void importaComOrigemImportacaoEContaSelecionada() throws Exception {
        when(contaBancariaRepository.findById(10L)).thenReturn(Optional.of(conta));
        when(ofxParser.parse(any())).thenReturn(extrato(
                new TransacaoOfxDTO(
                        "FIT1",
                        "CREDIT",
                        LocalDateTime.of(2026, 11, 5, 12, 0),
                        new BigDecimal("100.00"),
                        "Recebimento cliente",
                        null
                ),
                new BigDecimal("500.00")
        ));

        ImportacaoExtratoResponse resultado = service.importar(arquivo, 10L);

        assertEquals(1, resultado.importadas());
        assertEquals(0, resultado.duplicadas());
        assertEquals(10L, resultado.idContaBancaria());
        assertEquals("12345-6", resultado.numeroContaVinculada());
        assertEquals(new BigDecimal("500.00"), conta.getSaldo());

        ArgumentCaptor<Operacao> captor = ArgumentCaptor.forClass(Operacao.class);
        verify(operacaoRepository).save(captor.capture());

        Operacao operacao = captor.getValue();
        assertEquals(OrigemDados.IMPORTACAO, operacao.getOrigem());
        assertEquals("FIT1", operacao.getIdExterno());
        assertEquals(TipoOperacao.RECEBIMENTO, operacao.getTipoOperacao());
        assertEquals(100.0, operacao.getValorOperacao());
        assertEquals("Extrato", operacao.getCategoria());
        assertEquals("Recebimento cliente", operacao.getRazaoSocial());
    }

    @Test
    void xferViraTransferenciaForaDoResultado() throws Exception {
        when(contaBancariaRepository.findById(10L)).thenReturn(Optional.of(conta));
        when(ofxParser.parse(any())).thenReturn(extrato(
                new TransacaoOfxDTO(
                        "FIT-XFER",
                        "XFER",
                        LocalDateTime.of(2026, 11, 6, 9, 0),
                        new BigDecimal("-50.00"),
                        "Envio para outra conta",
                        null
                ),
                null
        ));

        service.importar(arquivo, 10L);

        ArgumentCaptor<Operacao> captor = ArgumentCaptor.forClass(Operacao.class);
        verify(operacaoRepository).save(captor.capture());

        Operacao operacao = captor.getValue();
        assertEquals(TipoOperacao.PAGAMENTO, operacao.getTipoOperacao());
        assertEquals("Transferência", operacao.getCategoria());
        assertEquals(50.0, operacao.getValorOperacao());
    }

    @Test
    void transacaoJaImportadaNaoGravaDeNovo() throws Exception {
        when(contaBancariaRepository.findById(10L)).thenReturn(Optional.of(conta));
        when(operacaoRepository
                .existsByContaBancaria_IdContaBancariaAndOrigemAndIdExterno(
                        10L, OrigemDados.IMPORTACAO, "FIT1"))
                .thenReturn(true);
        when(ofxParser.parse(any())).thenReturn(extrato(
                new TransacaoOfxDTO(
                        "FIT1",
                        "CREDIT",
                        LocalDateTime.of(2026, 11, 5, 12, 0),
                        new BigDecimal("100.00"),
                        "Recebimento cliente",
                        null
                ),
                new BigDecimal("500.00")
        ));

        ImportacaoExtratoResponse resultado = service.importar(arquivo, 10L);

        assertEquals(0, resultado.importadas());
        assertEquals(1, resultado.duplicadas());
        verify(operacaoRepository, never()).save(any());
    }

    @Test
    void previaNaoGravaNemAlteraSaldo() throws Exception {
        when(contaBancariaRepository.findById(10L)).thenReturn(Optional.of(conta));
        when(ofxParser.parse(any())).thenReturn(extrato(
                new TransacaoOfxDTO(
                        "FIT1",
                        "CREDIT",
                        LocalDateTime.of(2026, 11, 5, 12, 0),
                        new BigDecimal("100.00"),
                        "Recebimento cliente",
                        null
                ),
                new BigDecimal("500.00")
        ));

        ImportacaoExtratoResponse resultado = service.previsualizar(arquivo, 10L);

        assertEquals(1, resultado.importadas());
        assertEquals(0, resultado.duplicadas());
        assertEquals(new BigDecimal("100.00"), conta.getSaldo());
        verify(operacaoRepository, never()).save(any());
        verify(contaBancariaRepository, never()).save(any());
    }

    @Test
    void rejeitaContaSelecionadaQueNaoCorrespondeAoOfx() throws Exception {
        when(contaBancariaRepository.findById(10L)).thenReturn(Optional.of(conta));
        when(ofxParser.parse(any())).thenReturn(extrato(
                new TransacaoOfxDTO(
                        "FIT1",
                        "CREDIT",
                        LocalDateTime.of(2026, 11, 5, 12, 0),
                        new BigDecimal("100.00"),
                        "Recebimento cliente",
                        null
                ),
                null,
                "999999"
        ));

        IllegalArgumentException erro = assertThrows(
                IllegalArgumentException.class,
                () -> service.previsualizar(arquivo, 10L)
        );

        assertEquals(
                "A conta selecionada não corresponde à conta informada no OFX.",
                erro.getMessage()
        );
    }

    @Test
    void ignoraTransacaoComValorZero() throws Exception {
        when(contaBancariaRepository.findById(10L)).thenReturn(Optional.of(conta));
        when(ofxParser.parse(any())).thenReturn(extratoDe(
                List.of(
                        new TransacaoOfxDTO("FIT-ZERO", "DEBIT",
                                LocalDateTime.of(2026, 11, 7, 8, 0),
                                new BigDecimal("0.00"),
                                "Ajuste sem valor",
                                null),
                        new TransacaoOfxDTO("FIT1", "CREDIT",
                                LocalDateTime.of(2026, 11, 5, 12, 0),
                                new BigDecimal("100.00"),
                                "Recebimento cliente",
                                null)
                ),
                new BigDecimal("500.00"),
                "123456",
                "0123"
        ));

        ImportacaoExtratoResponse resultado = service.importar(arquivo, 10L);

        assertEquals(1, resultado.importadas());
        assertEquals(0, resultado.duplicadas());
        assertEquals(1, resultado.ignoradas());
        assertEquals(1, resultado.transacoes().size());
        assertEquals("FIT1", resultado.transacoes().get(0).identificador());
        verify(operacaoRepository).save(any());
    }

    @Test
    void limitaDescricaoEFitidAoLimiteDaColuna() throws Exception {
        String descricaoLonga = "X".repeat(400);
        String fitidLongo = "F".repeat(400);

        when(contaBancariaRepository.findById(10L)).thenReturn(Optional.of(conta));
        when(ofxParser.parse(any())).thenReturn(extratoDe(
                List.of(new TransacaoOfxDTO(
                        fitidLongo,
                        "CREDIT",
                        LocalDateTime.of(2026, 11, 5, 12, 0),
                        new BigDecimal("100.00"),
                        descricaoLonga,
                        null
                )),
                new BigDecimal("500.00"),
                "123456",
                "0123"
        ));

        service.importar(arquivo, 10L);

        ArgumentCaptor<Operacao> captor = ArgumentCaptor.forClass(Operacao.class);
        verify(operacaoRepository).save(captor.capture());

        assertEquals(255, captor.getValue().getRazaoSocial().length());
        assertEquals(255, captor.getValue().getIdExterno().length());
    }

    @Test
    void desempataContaPeloBancoDoOfx() throws Exception {
        Filial filial = conta.getFilial();

        ContaBancaria outra = new ContaBancaria();
        outra.setIdContaBancaria(11L);
        outra.setFilial(filial);
        outra.setCodigoBanco("237");
        outra.setNumeroConta("123456");
        outra.setAtivo(true);

        when(contaBancariaRepository.findByFilial_IdFilial(1))
                .thenReturn(List.of(conta, outra));
        when(ofxParser.parse(any())).thenReturn(extratoDe(
                List.of(new TransacaoOfxDTO(
                        "FIT1",
                        "CREDIT",
                        LocalDateTime.of(2026, 11, 5, 12, 0),
                        new BigDecimal("100.00"),
                        "Recebimento cliente",
                        null
                )),
                null,
                "123456",
                "0237"
        ));

        ImportacaoExtratoResponse resultado = service.previsualizar(arquivo, null);

        assertEquals(11L, resultado.idContaBancaria());
    }

    @Test
    void rejeitaNumeroDeContaAmbiguoSemBancoNoOfx() throws Exception {
        Filial filial = conta.getFilial();

        ContaBancaria outra = new ContaBancaria();
        outra.setIdContaBancaria(11L);
        outra.setFilial(filial);
        outra.setCodigoBanco("237");
        outra.setNumeroConta("123456");
        outra.setAtivo(true);

        when(contaBancariaRepository.findByFilial_IdFilial(1))
                .thenReturn(List.of(conta, outra));
        when(ofxParser.parse(any())).thenReturn(extratoDe(
                List.of(new TransacaoOfxDTO(
                        "FIT1",
                        "CREDIT",
                        LocalDateTime.of(2026, 11, 5, 12, 0),
                        new BigDecimal("100.00"),
                        "Recebimento cliente",
                        null
                )),
                null,
                "123456",
                null
        ));

        IllegalArgumentException erro = assertThrows(
                IllegalArgumentException.class,
                () -> service.previsualizar(arquivo, null)
        );

        assertEquals(
                "Mais de uma conta bancária usa o número informado no OFX e nenhuma é do banco indicado no arquivo. Selecione a conta de referência.",
                erro.getMessage()
        );
    }

    @Test
    void rejeitaContaSelecionadaDeOutroBancoQuandoNumeroEAmbiguo() throws Exception {
        Filial filial = conta.getFilial();

        ContaBancaria outra = new ContaBancaria();
        outra.setIdContaBancaria(11L);
        outra.setFilial(filial);
        outra.setCodigoBanco("237");
        outra.setNumeroConta("123456");
        outra.setAtivo(true);

        when(contaBancariaRepository.findById(10L)).thenReturn(Optional.of(conta));
        when(contaBancariaRepository.findByFilial_IdFilial(1))
                .thenReturn(List.of(conta, outra));
        when(ofxParser.parse(any())).thenReturn(extratoDe(
                List.of(new TransacaoOfxDTO(
                        "FIT1",
                        "CREDIT",
                        LocalDateTime.of(2026, 11, 5, 12, 0),
                        new BigDecimal("100.00"),
                        "Recebimento cliente",
                        null
                )),
                null,
                "123456",
                "0237"
        ));

        IllegalArgumentException erro = assertThrows(
                IllegalArgumentException.class,
                () -> service.previsualizar(arquivo, 10L)
        );

        assertEquals(
                "A conta selecionada não corresponde ao banco informado no OFX.",
                erro.getMessage()
        );
    }

    private ImportacaoExtratoResponse extrato(
            TransacaoOfxDTO transacao,
            BigDecimal saldo) {

        return extrato(transacao, saldo, "123456");
    }

    private ImportacaoExtratoResponse extrato(
            TransacaoOfxDTO transacao,
            BigDecimal saldo,
            String numeroContaOfx) {

        return extratoDe(
                List.of(transacao),
                saldo,
                numeroContaOfx,
                "0123"
        );
    }

    private ImportacaoExtratoResponse extratoDe(
            List<TransacaoOfxDTO> transacoes,
            BigDecimal saldo,
            String numeroContaOfx,
            String bancoId) {

        return new ImportacaoExtratoResponse(
                new ContaOfxDTO(
                        bancoId,
                        numeroContaOfx,
                        "CHECKING",
                        "BRL",
                        saldo,
                        LocalDateTime.of(2026, 11, 30, 23, 59)
                ),
                LocalDateTime.of(2026, 11, 1, 0, 0),
                LocalDateTime.of(2026, 11, 30, 23, 59),
                transacoes
        );
    }
}
