
package com.parisdevs.api.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ImportacaoExtratoResponse(
        ContaOfxDTO conta,
        LocalDateTime periodoInicio,
        LocalDateTime periodoFim,
        List<TransacaoOfxDTO> transacoes,
        Long idContaBancaria,
        String numeroContaVinculada,
        String nomeInstituicao,
        int importadas,
        int duplicadas,
        int ignoradas
) {
    public ImportacaoExtratoResponse {
        transacoes = transacoes == null ? List.of() : List.copyOf(transacoes);
    }

    /** Construtor usado pelo parser, antes de vincular a conta e gravar. */
    public ImportacaoExtratoResponse(
            ContaOfxDTO conta,
            LocalDateTime periodoInicio,
            LocalDateTime periodoFim,
            List<TransacaoOfxDTO> transacoes
    ) {
        this(conta, periodoInicio, periodoFim, transacoes, null, null, null, 0, 0, 0);
    }
}
