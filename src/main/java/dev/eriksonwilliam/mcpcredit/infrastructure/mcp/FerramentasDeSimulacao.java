package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito.PARCELAS_MAXIMAS;
import static dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito.TAXA_MAXIMA_PONTOS_BASE;
import static dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito.TAXA_PADRAO_PARCELADO_PONTOS_BASE;
import static dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito.TAXA_PADRAO_ROTATIVO_PONTOS_BASE;
import static dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito.VALOR_MAXIMO_CENTAVOS;

import dev.eriksonwilliam.mcpcredit.application.Respostas.CompraParceladaSimulada;
import dev.eriksonwilliam.mcpcredit.application.Respostas.PagamentoSimulado;
import dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito;
import java.util.List;

/**
 * Ferramentas de simulação da fase 2. Projetam um cenário e devolvem o impacto
 * calculado com as premissas usadas; nada é gravado.
 */
public final class FerramentasDeSimulacao {

    private static final String AVISO_NA_DESCRICAO = " Simulação com premissas fictícias: não é oferta nem aprovação "
            + "de crédito e não registra nada. Somente leitura.";

    private FerramentasDeSimulacao() {
    }

    public static List<FerramentaDeConsulta> todas(SimulacoesDeCredito simulacoes) {
        return List.of(
                new FerramentaDeConsulta(
                        "simular_compra_parcelada",
                        "Simular compra parcelada",
                        "Projeta uma compra parcelada para um cliente: cronograma de parcelas com vencimentos, total, "
                                + "juros e impacto no limite disponível, em centavos. Sem taxa informada, usa "
                                + TAXA_PADRAO_PARCELADO_PONTOS_BASE + " pontos-base (parcelado sem juros)."
                                + AVISO_NA_DESCRICAO,
                        "{\"type\":\"object\",\"properties\":{" + FerramentasDeConsulta.CLIENTE_ID + ","
                                + inteiro("valorCentavos", 1, VALOR_MAXIMO_CENTAVOS,
                                        "Valor da compra em centavos, por exemplo 120000 para R$ 1.200,00.") + ","
                                + inteiro("parcelas", 1, PARCELAS_MAXIMAS, "Quantidade de parcelas mensais.") + ","
                                + inteiro("taxaMensalPontosBase", 0, TAXA_MAXIMA_PONTOS_BASE,
                                        "Taxa de juros mensal em pontos-base (199 = 1,99% ao mês). Opcional.")
                                + "},\"required\":[\"clienteId\",\"valorCentavos\",\"parcelas\"],"
                                + "\"additionalProperties\":false}",
                        CompraParceladaSimulada.class,
                        argumentos -> simulacoes.simularCompraParcelada(argumentos.texto("clienteId"),
                                argumentos.inteiro("valorCentavos"), argumentos.inteiro("parcelas"),
                                argumentos.inteiro("taxaMensalPontosBase"))),
                new FerramentaDeConsulta(
                        "simular_pagamento_fatura",
                        "Simular pagamento de fatura",
                        "Projeta o pagamento, total ou parcial, da fatura fechada de um cliente: se quita, quanto vai "
                                + "para o rotativo, juros de um ciclo, saldo na próxima fatura e limite liberado, em "
                                + "centavos. Sem taxa informada, usa " + TAXA_PADRAO_ROTATIVO_PONTOS_BASE
                                + " pontos-base (9,99% ao mês) no rotativo." + AVISO_NA_DESCRICAO,
                        "{\"type\":\"object\",\"properties\":{" + FerramentasDeConsulta.CLIENTE_ID + ","
                                + inteiro("valorPagamentoCentavos", 1, VALOR_MAXIMO_CENTAVOS,
                                        "Valor a pagar em centavos. Não pode passar do total da fatura fechada.") + ","
                                + inteiro("taxaRotativoMensalPontosBase", 0, TAXA_MAXIMA_PONTOS_BASE,
                                        "Taxa mensal do rotativo em pontos-base (999 = 9,99% ao mês). Opcional.")
                                + "},\"required\":[\"clienteId\",\"valorPagamentoCentavos\"],"
                                + "\"additionalProperties\":false}",
                        PagamentoSimulado.class,
                        argumentos -> simulacoes.simularPagamento(argumentos.texto("clienteId"),
                                argumentos.inteiro("valorPagamentoCentavos"),
                                argumentos.inteiro("taxaRotativoMensalPontosBase"))));
    }

    private static String inteiro(String nome, int minimo, int maximo, String descricao) {
        return "\"" + nome + "\":{\"type\":\"integer\",\"minimum\":" + minimo + ",\"maximum\":" + maximo
                + ",\"description\":\"" + descricao + "\"}";
    }
}
