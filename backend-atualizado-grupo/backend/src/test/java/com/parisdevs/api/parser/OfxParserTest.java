package com.parisdevs.api.parser;

import com.parisdevs.api.dto.ImportacaoExtratoResponse;
import com.parisdevs.api.dto.TransacaoOfxDTO;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OfxParserTest {

    private final OfxParser parser = new OfxParser();

    @Test
    void leExtratoDeExemploDaRaizDoBackend() throws Exception {
        try (InputStream entrada = Files.newInputStream(Path.of("extrato-teste.ofx"))) {
            ImportacaoExtratoResponse extrato = parser.parse(entrada);

            assertEquals("123456", extrato.conta().numeroConta());
            assertEquals(new BigDecimal("1249.50"), extrato.conta().saldo());
            assertEquals(2, extrato.transacoes().size());

            TransacaoOfxDTO credito = extrato.transacoes().get(0);
            assertEquals("TRANS001", credito.identificador());
            assertEquals("CREDIT", credito.tipo());
            assertEquals(new BigDecimal("1500.00"), credito.valor());
            assertEquals(LocalDateTime.of(2026, 11, 5, 12, 0), credito.data());
            assertEquals("RECEBIMENTO CLIENTE", credito.descricao());

            TransacaoOfxDTO debito = extrato.transacoes().get(1);
            assertEquals(new BigDecimal("-250.50"), debito.valor());
        }
    }

    @Test
    void converteDataComFusoDoBancoParaSaoPaulo() throws Exception {
        ImportacaoExtratoResponse extrato = parser.parse(
                entrada(ofxComData("20261105120000[-4:AMT]")));

        assertEquals(
                LocalDateTime.of(2026, 11, 5, 13, 0),
                extrato.transacoes().get(0).data()
        );
    }

    @Test
    void dataNoFusoDeBrasiliaPermaneceIgual() throws Exception {
        ImportacaoExtratoResponse extrato = parser.parse(
                entrada(ofxComData("20261105120000[-3:BRT]")));

        assertEquals(
                LocalDateTime.of(2026, 11, 5, 12, 0),
                extrato.transacoes().get(0).data()
        );
    }

    @Test
    void dataSemFusoEPreservadaComoHorarioLocal() throws Exception {
        ImportacaoExtratoResponse extrato = parser.parse(
                entrada(ofxComData("20261105120000")));

        assertEquals(
                LocalDateTime.of(2026, 11, 5, 12, 0),
                extrato.transacoes().get(0).data()
        );
    }

    @Test
    void rejeitaArquivoSemExtratoBancario() {
        String semExtrato = """
                OFXHEADER:100
                DATA:OFXSGML
                VERSION:102

                <OFX>
                <SIGNONMSGSRSV1>
                <SONRS>
                <STATUS><CODE>0<SEVERITY>INFO</STATUS>
                </SONRS>
                </SIGNONMSGSRSV1>
                </OFX>
                """;

        assertThrows(IllegalArgumentException.class, () ->
                parser.parse(entrada(semExtrato)));
    }

    private InputStream entrada(String conteudo) {
        return new ByteArrayInputStream(conteudo.getBytes(StandardCharsets.UTF_8));
    }

    private String ofxComData(String data) {
        return """
                OFXHEADER:100
                DATA:OFXSGML
                VERSION:102

                <OFX>
                <BANKMSGSRSV1>
                <STMTTRNRS>
                <TRNUID>1
                <STATUS><CODE>0<SEVERITY>INFO</STATUS>
                <STMTRS>
                <CURDEF>BRL
                <BANKACCTFROM>
                <BANKID>0123
                <ACCTID>123456
                <ACCTTYPE>CHECKING
                </BANKACCTFROM>
                <BANKTRANLIST>
                <DTSTART>20261101000000
                <DTEND>20261130235959
                <STMTTRN>
                <TRNTYPE>CREDIT
                <DTPOSTED>%s
                <TRNAMT>100.00
                <FITID>TESTE001
                <NAME>TESTE
                </STMTTRN>
                </BANKTRANLIST>
                <LEDGERBAL>
                <BALAMT>100.00
                <DTASOF>20261130235959
                </LEDGERBAL>
                </STMTRS>
                </STMTTRNRS>
                </BANKMSGSRSV1>
                </OFX>
                """.formatted(data);
    }
}
