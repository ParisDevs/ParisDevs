package com.parisdevs.api.parser;

import com.parisdevs.api.dto.ContaOfxDTO;
import com.parisdevs.api.dto.ImportacaoExtratoResponse;
import com.parisdevs.api.dto.TransacaoOfxDTO;
import com.webcohesion.ofx4j.domain.data.MessageSetType;
import com.webcohesion.ofx4j.domain.data.ResponseEnvelope;
import com.webcohesion.ofx4j.domain.data.ResponseMessageSet;
import com.webcohesion.ofx4j.domain.data.banking.BankAccountDetails;
import com.webcohesion.ofx4j.domain.data.banking.BankStatementResponse;
import com.webcohesion.ofx4j.domain.data.banking.BankingResponseMessageSet;
import com.webcohesion.ofx4j.domain.data.common.BalanceInfo;
import com.webcohesion.ofx4j.domain.data.common.Transaction;
import com.webcohesion.ofx4j.domain.data.common.TransactionList;
import com.webcohesion.ofx4j.io.AggregateUnmarshaller;
import com.webcohesion.ofx4j.io.OFXParseException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Component
public class OfxParser {

    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");

    public ImportacaoExtratoResponse parse(InputStream arquivo)
            throws IOException, OFXParseException {

        // O segundo argumento define o fuso padrão quando o OFX não traz o
        // deslocamento entre colchetes. Extratos brasileiros costumam omitir
        // o fuso, então tratamos a data como horário de Brasília.
        AggregateUnmarshaller<ResponseEnvelope> unmarshaller =
                new AggregateUnmarshaller<>(ResponseEnvelope.class, FUSO_BRASIL.getId());

        ResponseEnvelope envelope = unmarshaller.unmarshal(arquivo);

        if (envelope == null) {
            throw new IllegalArgumentException(
                    "O arquivo OFX não contém informações bancárias."
            );
        }

        ResponseMessageSet conjunto = envelope.getMessageSet(MessageSetType.banking);

        if (!(conjunto instanceof BankingResponseMessageSet banco)
                || banco.getStatementResponses() == null
                || banco.getStatementResponses().isEmpty()) {
            throw new IllegalArgumentException(
                    "O arquivo OFX não contém informações bancárias."
            );
        }

        // A aplicação vincula o arquivo a uma única conta, então usamos o
        // primeiro extrato encontrado.
        BankStatementResponse extrato =
                banco.getStatementResponses().get(0).getMessage();

        if (extrato == null) {
            throw new IllegalArgumentException(
                    "O arquivo OFX não contém um extrato bancário válido."
            );
        }

        ContaOfxDTO conta = converterConta(extrato);
        List<TransacaoOfxDTO> transacoes = converterTransacoes(extrato);

        TransactionList periodo = extrato.getTransactionList();

        LocalDateTime periodoInicio = periodo == null
                ? null
                : converterData(periodo.getStart());

        LocalDateTime periodoFim = periodo == null
                ? null
                : converterData(periodo.getEnd());

        return new ImportacaoExtratoResponse(
                conta,
                periodoInicio,
                periodoFim,
                transacoes
        );
    }

    private ContaOfxDTO converterConta(BankStatementResponse extrato) {

        BankAccountDetails conta = extrato.getAccount();
        BalanceInfo saldo = extrato.getLedgerBalance();

        return new ContaOfxDTO(
                conta == null ? null : conta.getBankId(),
                conta == null ? null : conta.getAccountNumber(),
                conta == null || conta.getAccountType() == null
                        ? null
                        : conta.getAccountType().name(),
                extrato.getCurrencyCode(),
                saldo == null ? null : saldo.getBigDecimalAmount(),
                saldo == null ? null : converterData(saldo.getAsOfDate())
        );
    }

    private List<TransacaoOfxDTO> converterTransacoes(
            BankStatementResponse extrato) {

        TransactionList lista = extrato.getTransactionList();

        if (lista == null || lista.getTransactions() == null) {
            return List.of();
        }

        List<TransacaoOfxDTO> transacoes = new ArrayList<>();

        for (Transaction transacao : lista.getTransactions()) {
            BigDecimal valor = transacao.getBigDecimalAmount();
            if (valor == null && transacao.getAmount() != null) {
                valor = BigDecimal.valueOf(transacao.getAmount());
            }

            transacoes.add(new TransacaoOfxDTO(
                    transacao.getId(),
                    transacao.getTransactionType() == null
                            ? null
                            : transacao.getTransactionType().name(),
                    converterData(transacao.getDatePosted()),
                    valor,
                    transacao.getName(),
                    transacao.getMemo()
            ));
        }

        return transacoes;
    }

    private LocalDateTime converterData(Date data) {
        if (data == null) {
            return null;
        }

        // O ofx4j devolve um instante; normalizamos para o fuso da aplicação.
        return data.toInstant()
                .atZone(FUSO_BRASIL)
                .toLocalDateTime();
    }
}
