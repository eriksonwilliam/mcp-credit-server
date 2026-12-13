package dev.eriksonwilliam.mcpcredit.application;

import dev.eriksonwilliam.mcpcredit.application.Respostas.CompraParceladaSimulada;
import dev.eriksonwilliam.mcpcredit.application.Respostas.PagamentoSimulado;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ParcelaSimulada;
import dev.eriksonwilliam.mcpcredit.application.Respostas.PremissasDaSimulacao;
import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import dev.eriksonwilliam.mcpcredit.domain.simulacao.SimulacaoDeCompra;
import dev.eriksonwilliam.mcpcredit.domain.simulacao.SimulacaoDePagamento;
import dev.eriksonwilliam.mcpcredit.domain.simulacao.Simulador;
import dev.eriksonwilliam.mcpcredit.domain.simulacao.TaxaMensal;
import java.util.List;

/**
 * Simulações sobre a carteira fictícia. Nada é gravado: o resultado é uma
 * projeção devolvida ao chamador, com as premissas que a produziram.
 */
public final class SimulacoesDeCredito {

    public static final String NATUREZA = "SIMULACAO";
    public static final String AVISO = "Simulação com premissas fictícias sobre dados sintéticos. Não é oferta, "
            + "proposta nem aprovação de crédito, e nada foi registrado ou movimentado.";

    public static final int VALOR_MAXIMO_CENTAVOS = 10_000_000;
    public static final int PARCELAS_MAXIMAS = 24;
    public static final int TAXA_MAXIMA_PONTOS_BASE = 1_500;
    public static final int TAXA_PADRAO_PARCELADO_PONTOS_BASE = 0;
    public static final int TAXA_PADRAO_ROTATIVO_PONTOS_BASE = 999;

    public static final String ARREDONDAMENTO = "Valores em centavos. Parcelas da tabela Price e juros do rotativo "
            + "são arredondados ao centavo mais próximo, com meio centavo para cima (HALF_UP).";

    public static final List<String> REGRAS_DA_COMPRA = List.of(
            "Taxa zero: valor dividido igualmente entre as parcelas, com o resto da divisão na última; "
                    + "o total é igual ao valor, que precisa ser de ao menos 1 centavo por parcela.",
            "Taxa maior que zero: tabela Price, juros compostos mensais e parcelas iguais.",
            "Cada parcela vale no mínimo 1 centavo; na tabela Price, se o arredondamento deixar o total "
                    + "abaixo do valor, a diferença vai na última parcela.",
            "A primeira parcela cai na fatura aberta; as demais, nas competências seguintes.",
            "A compra consome do limite o valor total à vista; se não couber, o limite projetado não muda.");

    public static final List<String> REGRAS_DO_PAGAMENTO = List.of(
            "O pagamento é aplicado à fatura fechada que ainda não venceu.",
            "O valor pago libera limite na mesma quantia.",
            "O saldo não pago vai para o rotativo e paga juros de um ciclo pela taxa informada.",
            "Nenhum outro encargo é considerado: sem multa, mora ou tributos.");

    private final CarteiraConsulta carteira;

    public SimulacoesDeCredito(CarteiraConsulta carteira) {
        this.carteira = carteira;
    }

    public CompraParceladaSimulada simularCompraParcelada(
            String clienteId, Integer valorCentavos, Integer parcelas, Integer taxaMensalPontosBase) {
        Cliente cliente = BuscaDeCliente.buscar(carteira, clienteId);
        int valor = naFaixa("valorCentavos", obrigatorio("valorCentavos", valorCentavos), 1, VALOR_MAXIMO_CENTAVOS);
        int prazo = naFaixa("parcelas", obrigatorio("parcelas", parcelas), 1, PARCELAS_MAXIMAS);
        TaxaMensal taxa = taxa("taxaMensalPontosBase", taxaMensalPontosBase, TAXA_PADRAO_PARCELADO_PONTOS_BASE);

        SimulacaoDeCompra simulacao = Simulador.compraParcelada(
                cliente, carteira.faturas(cliente.id()), Centavos.de(valor), prazo, taxa);

        return new CompraParceladaSimulada(NATUREZA, AVISO, cliente.id().valor(), valor, prazo,
                simulacao.cronograma().stream()
                        .map(parcela -> new ParcelaSimulada(parcela.numero(), parcela.competencia().toString(),
                                parcela.vencimento().toString(), parcela.valor().valor()))
                        .toList(),
                simulacao.total().valor(), simulacao.juros().valor(),
                simulacao.disponivelAntes().valor(), simulacao.cabeNoLimite(),
                simulacao.disponivelDepois().valor(), simulacao.excedente().valor(),
                premissas(taxa, taxaMensalPontosBase == null, prazo, REGRAS_DA_COMPRA));
    }

    public PagamentoSimulado simularPagamento(
            String clienteId, Integer valorPagamentoCentavos, Integer taxaRotativoMensalPontosBase) {
        Cliente cliente = BuscaDeCliente.buscar(carteira, clienteId);
        int valor = naFaixa("valorPagamentoCentavos",
                obrigatorio("valorPagamentoCentavos", valorPagamentoCentavos), 1, VALOR_MAXIMO_CENTAVOS);
        TaxaMensal taxa = taxa("taxaRotativoMensalPontosBase", taxaRotativoMensalPontosBase,
                TAXA_PADRAO_ROTATIVO_PONTOS_BASE);

        SimulacaoDePagamento simulacao = Simulador.pagamento(
                cliente, carteira.faturas(cliente.id()), Centavos.de(valor), taxa);

        return new PagamentoSimulado(NATUREZA, AVISO, cliente.id().valor(),
                simulacao.fatura().competencia().toString(), simulacao.fatura().vencimento().toString(),
                simulacao.fatura().total().valor(), valor, simulacao.quitada(),
                simulacao.saldoRotativo().valor(), simulacao.jurosRotativo().valor(),
                simulacao.saldoProximaFatura().valor(),
                simulacao.disponivelAntes().valor(), simulacao.disponivelDepois().valor(),
                premissas(taxa, taxaRotativoMensalPontosBase == null, 1, REGRAS_DO_PAGAMENTO));
    }

    private static TaxaMensal taxa(String campo, Integer informada, int padrao) {
        return new TaxaMensal(informada == null ? padrao : naFaixa(campo, informada, 0, TAXA_MAXIMA_PONTOS_BASE));
    }

    private static int obrigatorio(String campo, Integer valor) {
        if (valor == null) {
            throw new ValidacaoException(campo + " é obrigatório.");
        }
        return valor;
    }

    private static int naFaixa(String campo, int valor, int minimo, int maximo) {
        if (valor < minimo || valor > maximo) {
            throw new ValidacaoException(campo + " deve estar entre " + minimo + " e " + maximo + ".");
        }
        return valor;
    }

    private static PremissasDaSimulacao premissas(TaxaMensal taxa, boolean taxaPadrao, int prazo, List<String> regras) {
        return new PremissasDaSimulacao(true, taxa.pontosBase(), taxa.percentual(), taxaPadrao, prazo,
                ARREDONDAMENTO, regras);
    }
}
