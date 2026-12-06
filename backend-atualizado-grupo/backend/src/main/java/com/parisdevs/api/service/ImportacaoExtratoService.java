package com.parisdevs.api.service;

import com.parisdevs.api.domain.DreRegras;
import com.parisdevs.api.dto.ImportacaoExtratoResponse;
import com.parisdevs.api.dto.TransacaoOfxDTO;
import com.parisdevs.api.entity.ContaBancaria;
import com.parisdevs.api.entity.Operacao;
import com.parisdevs.api.entity.Usuario;
import com.parisdevs.api.enums.OrigemDados;
import com.parisdevs.api.enums.TipoOperacao;
import com.parisdevs.api.parser.OfxParser;
import com.parisdevs.api.repository.ContaBancariaRepository;
import com.parisdevs.api.repository.OperacaoRepository;
import com.webcohesion.ofx4j.io.OFXParseException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ImportacaoExtratoService {

    private static final String CATEGORIA_EXTRATO = "Extrato";
    private static final String CATEGORIA_TRANSFERENCIA = "Transferência";
    private static final int LIMITE_DESCRICAO = 255;
    private static final int LIMITE_ID_EXTERNO = 255;

    private final OfxParser ofxParser;
    private final AuthUsuario authUsuario;
    private final ContaBancariaRepository contaBancariaRepository;
    private final OperacaoRepository operacaoRepository;

    public ImportacaoExtratoService(
            OfxParser ofxParser,
            AuthUsuario authUsuario,
            ContaBancariaRepository contaBancariaRepository,
            OperacaoRepository operacaoRepository) {
        this.ofxParser = ofxParser;
        this.authUsuario = authUsuario;
        this.contaBancariaRepository = contaBancariaRepository;
        this.operacaoRepository = operacaoRepository;
    }

    /**
     * Lê o OFX e devolve a prévia sem gravar nada. Também informa quantas
     * transações seriam importadas e quantas já existem na conta.
     */
    @Transactional(readOnly = true)
    public ImportacaoExtratoResponse previsualizar(
            MultipartFile arquivo,
            Long idContaBancaria)
            throws IOException, OFXParseException {
        return processar(arquivo, idContaBancaria, false);
    }

    @Transactional
    public ImportacaoExtratoResponse importar(
            MultipartFile arquivo,
            Long idContaBancaria)
            throws IOException, OFXParseException {
        return processar(arquivo, idContaBancaria, true);
    }

    private ImportacaoExtratoResponse processar(
            MultipartFile arquivo,
            Long idContaBancaria,
            boolean persistir)
            throws IOException, OFXParseException {

        Usuario usuario = authUsuario.obrigatorio();

        if (usuario.getFilial() == null || usuario.getFilial().getIdFilial() == null) {
            throw new IllegalArgumentException(
                    "O usuário autenticado não está vinculado a uma filial.");
        }

        ImportacaoExtratoResponse extrato =
                ofxParser.parse(arquivo.getInputStream());

        ContaBancaria conta = buscarConta(
                usuario.getFilial().getIdFilial(),
                extrato.conta() == null ? null : extrato.conta().numeroConta(),
                extrato.conta() == null ? null : extrato.conta().bancoId(),
                idContaBancaria
        );

        int importadas = 0;
        int duplicadas = 0;
        int ignoradas = 0;
        Set<String> fitidsDoArquivo = new HashSet<>();
        List<TransacaoOfxDTO> consideradas = new ArrayList<>();

        for (TransacaoOfxDTO transacao : extrato.transacoes()) {
            // Valor zero não gera lançamento: entra só na contagem de ignoradas
            // para não travar a importação inteira nem criar operação inútil.
            if (transacao.valor() != null && transacao.valor().signum() == 0) {
                ignoradas++;
                continue;
            }

            validarTransacao(transacao);
            consideradas.add(transacao);

            String fitid = transacao.identificador().trim();
            boolean repetidaNoArquivo = !fitidsDoArquivo.add(fitid);

            if (persistir) {
                if (repetidaNoArquivo || !salvarTransacao(conta, transacao)) {
                    duplicadas++;
                } else {
                    importadas++;
                }
            } else if (repetidaNoArquivo || jaImportada(conta, fitid)) {
                duplicadas++;
            } else {
                importadas++;
            }
        }

        if (persistir) {
            // O saldo informado no OFX representa o saldo final da conta.
            // Não somamos as transações novamente para evitar duplicidade.
            BigDecimal saldoInformado = extrato.conta() == null
                    ? null
                    : extrato.conta().saldo();

            if (saldoInformado != null) {
                conta.setSaldo(saldoInformado);
                contaBancariaRepository.save(conta);
            }
        }

        return new ImportacaoExtratoResponse(
                extrato.conta(),
                extrato.periodoInicio(),
                extrato.periodoFim(),
                consideradas,
                conta.getIdContaBancaria(),
                conta.getNumeroConta(),
                conta.getNomeInstituicao(),
                importadas,
                duplicadas,
                ignoradas
        );
    }

    private ContaBancaria buscarConta(
            Integer idFilial,
            String numeroContaOfx,
            String bancoIdOfx,
            Long idContaSelecionada) {

        if (idContaSelecionada != null) {
            return validarContaSelecionada(
                    idFilial, numeroContaOfx, bancoIdOfx, idContaSelecionada);
        }

        if (numeroContaOfx == null || numeroContaOfx.isBlank()) {
            throw new IllegalArgumentException(
                    "O arquivo OFX não informa o número da conta.");
        }

        List<ContaBancaria> contasEncontradas =
                contasDaFilialPorNumero(idFilial, numeroContaOfx);

        if (contasEncontradas.isEmpty()) {
            throw new IllegalArgumentException(
                    "Nenhuma conta bancária ativa da filial corresponde à conta informada no OFX.");
        }

        if (contasEncontradas.size() == 1) {
            return contasEncontradas.get(0);
        }

        // Número repetido na filial: usa o banco do OFX só como desempate.
        List<ContaBancaria> porBanco =
                filtrarPorBanco(contasEncontradas, bancoIdOfx);

        if (porBanco.size() == 1) {
            return porBanco.get(0);
        }

        if (porBanco.isEmpty()) {
            throw new IllegalArgumentException(
                    "Mais de uma conta bancária usa o número informado no OFX e nenhuma é do banco indicado no arquivo. Selecione a conta de referência.");
        }

        throw new IllegalArgumentException(
                "Mais de uma conta bancária corresponde ao número informado no OFX. Selecione a conta de referência.");
    }

    private ContaBancaria validarContaSelecionada(
            Integer idFilial,
            String numeroContaOfx,
            String bancoIdOfx,
            Long idContaSelecionada) {

        ContaBancaria conta = contaBancariaRepository
                .findById(idContaSelecionada)
                .orElseThrow(() -> new IllegalArgumentException(
                        "A conta bancária selecionada não foi encontrada."));

        if (conta.getFilial() == null
                || !idFilial.equals(conta.getFilial().getIdFilial())) {
            throw new IllegalArgumentException(
                    "A conta bancária selecionada não pertence à filial do usuário.");
        }

        if (!Boolean.TRUE.equals(conta.getAtivo())) {
            throw new IllegalArgumentException(
                    "A conta bancária selecionada está inativa.");
        }

        if (numeroContaOfx != null && !numeroContaOfx.isBlank()
                && !normalizarNumeroConta(conta.getNumeroConta())
                        .equals(normalizarNumeroConta(numeroContaOfx))) {
            throw new IllegalArgumentException(
                    "A conta selecionada não corresponde à conta informada no OFX.");
        }

        // Só compara banco quando o número sozinho é ambíguo na filial: se o
        // número identifica uma única conta, arquivos sem banco confiável
        // continuam aceitos.
        if (numeroContaOfx != null && !numeroContaOfx.isBlank()) {
            List<ContaBancaria> candidatas =
                    contasDaFilialPorNumero(idFilial, numeroContaOfx);

            if (candidatas.size() > 1) {
                List<ContaBancaria> porBanco =
                        filtrarPorBanco(candidatas, bancoIdOfx);
                boolean selecionadaNoBanco = porBanco.stream()
                        .anyMatch(c -> c.getIdContaBancaria()
                                .equals(conta.getIdContaBancaria()));

                if (!porBanco.isEmpty() && !selecionadaNoBanco) {
                    throw new IllegalArgumentException(
                            "A conta selecionada não corresponde ao banco informado no OFX.");
                }
            }
        }

        return conta;
    }

    private List<ContaBancaria> contasDaFilialPorNumero(
            Integer idFilial,
            String numeroContaOfx) {

        String numeroNormalizado = normalizarNumeroConta(numeroContaOfx);

        return contaBancariaRepository.findByFilial_IdFilial(idFilial)
                .stream()
                .filter(conta -> Boolean.TRUE.equals(conta.getAtivo()))
                .filter(conta -> conta.getNumeroConta() != null)
                .filter(conta -> normalizarNumeroConta(conta.getNumeroConta())
                        .equals(numeroNormalizado))
                .toList();
    }

    private List<ContaBancaria> filtrarPorBanco(
            List<ContaBancaria> contas,
            String bancoIdOfx) {

        String banco = normalizarCodigoBanco(bancoIdOfx);

        if (banco.isBlank()) {
            return List.of();
        }

        return contas.stream()
                .filter(conta -> normalizarCodigoBanco(conta.getCodigoBanco())
                        .equals(banco))
                .toList();
    }

    private boolean salvarTransacao(ContaBancaria conta, TransacaoOfxDTO transacao) {

        String fitid = transacao.identificador().trim();

        if (jaImportada(conta, fitid)) {
            return false;
        }

        String descricao = texto(transacao.descricao());
        if (descricao.isBlank()) {
            descricao = texto(transacao.observacao());
        }

        Operacao operacao = new Operacao();
        operacao.setContaBancaria(conta);
        operacao.setOrigem(OrigemDados.IMPORTACAO);
        operacao.setIdExterno(limitar(fitid, LIMITE_ID_EXTERNO));
        operacao.setTipoOperacao(converterTipoOperacao(
                transacao.tipo(), transacao.valor()));
        operacao.setValorOperacao(transacao.valor().abs().doubleValue());
        operacao.setDtHora(transacao.data());
        operacao.setRazaoSocial(limitar(descricao.isBlank()
                ? "Movimentação OFX"
                : descricao, LIMITE_DESCRICAO));
        operacao.setCategoria(ehTransferencia(transacao, descricao)
                ? CATEGORIA_TRANSFERENCIA
                : CATEGORIA_EXTRATO);

        operacaoRepository.save(operacao);
        return true;
    }

    private void validarTransacao(TransacaoOfxDTO transacao) {
        if (transacao.identificador() == null || transacao.identificador().isBlank()) {
            throw new IllegalArgumentException(
                    "Uma transação do OFX não possui identificador FITID.");
        }
        if (transacao.valor() == null) {
            throw new IllegalArgumentException(
                    "Uma transação do OFX não possui valor.");
        }
        if (transacao.data() == null) {
            throw new IllegalArgumentException(
                    "Uma transação do OFX não possui data.");
        }
    }

    private boolean jaImportada(ContaBancaria conta, String fitid) {
        if (fitid == null || fitid.isBlank()) {
            return false;
        }

        String id = limitar(fitid.trim(), LIMITE_ID_EXTERNO);

        // IMPORTACAO é a origem nova. XP permanece na verificação para não
        // duplicar arquivos que já tinham sido importados pela versão anterior.
        return operacaoRepository
                .existsByContaBancaria_IdContaBancariaAndOrigemAndIdExterno(
                        conta.getIdContaBancaria(),
                        OrigemDados.IMPORTACAO,
                        id)
                || operacaoRepository
                .existsByContaBancaria_IdContaBancariaAndOrigemAndIdExterno(
                        conta.getIdContaBancaria(),
                        OrigemDados.XP,
                        id);
    }

    private boolean ehTransferencia(
            TransacaoOfxDTO transacao,
            String descricao) {

        String tipo = transacao.tipo() == null
                ? ""
                : transacao.tipo().trim().toUpperCase(Locale.ROOT);

        return "XFER".equals(tipo)
                || DreRegras.isTransferencia(descricao)
                || DreRegras.isTransferencia(texto(transacao.observacao()));
    }

    private TipoOperacao converterTipoOperacao(String tipo, BigDecimal valor) {
        if (tipo != null) {
            String codigo = tipo.trim().toUpperCase(Locale.ROOT);

            switch (codigo) {
                case "CREDIT":
                case "DIRECTDEP":
                case "INT":
                case "DIV":
                case "DEP":
                case "IN":
                    return TipoOperacao.RECEBIMENTO;

                case "DEBIT":
                case "PAYMENT":
                case "CHECK":
                case "FEE":
                case "SRVCHG":
                case "ATM":
                case "POS":
                case "DIRECTDEBIT":
                case "REPEATPMT":
                case "CASH":
                case "OUT":
                    return TipoOperacao.PAGAMENTO;

                case "XFER":
                case "OTHER":
                case "HOLD":
                    break;

                default:
                    throw new IllegalArgumentException(
                            "Tipo de transação OFX não suportado: " + tipo);
            }
        }

        if (valor.signum() > 0) {
            return TipoOperacao.RECEBIMENTO;
        }
        if (valor.signum() < 0) {
            return TipoOperacao.PAGAMENTO;
        }

        throw new IllegalArgumentException(
                "Não foi possível determinar o tipo de uma transação OFX com valor zero.");
    }

    private String normalizarNumeroConta(String numero) {
        if (numero == null) {
            return "";
        }
        return numero.replaceAll("[^A-Za-z0-9]", "")
                .toUpperCase(Locale.ROOT);
    }

    private String normalizarCodigoBanco(String codigo) {
        if (codigo == null) {
            return "";
        }

        String limpo = codigo.replaceAll("[^A-Za-z0-9]", "")
                .toUpperCase(Locale.ROOT);

        // "0123" e "123" representam o mesmo banco em arquivos diferentes.
        int inicio = 0;
        while (inicio < limpo.length() - 1 && limpo.charAt(inicio) == '0') {
            inicio++;
        }

        return limpo.substring(inicio);
    }

    private String limitar(String valor, int limite) {
        if (valor == null || valor.length() <= limite) {
            return valor;
        }
        return valor.substring(0, limite);
    }

    private String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
