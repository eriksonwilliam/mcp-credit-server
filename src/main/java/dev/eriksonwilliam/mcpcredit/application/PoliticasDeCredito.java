package dev.eriksonwilliam.mcpcredit.application;

import dev.eriksonwilliam.mcpcredit.domain.GeradorDeCarteira;
import dev.eriksonwilliam.mcpcredit.domain.simulacao.TaxaMensal;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * As regras fictícias de limite, ciclo e simulação num texto para o agente ler.
 * Os números e as regras saem das mesmas constantes que o cálculo usa, para o
 * texto não divergir do comportamento.
 */
public final class PoliticasDeCredito {

    private PoliticasDeCredito() {
    }

    public static String limites() {
        return """
                # Políticas fictícias de limite e simulação

                Regras inventadas para este projeto, sobre uma carteira de clientes sintéticos. \
                Não reproduzem regra de nenhuma instituição real.

                ## Limite

                - **Utilizado** é a soma das faturas ainda não pagas (`ABERTA` e `FECHADA`).
                - **Disponível** é o limite total menos o utilizado.
                - O percentual utilizado tem duas casas decimais, truncado.
                - Valores em centavos, como número inteiro.

                ## Ciclo da fatura

                - A fatura fecha %d dias antes do vencimento.
                - O ciclo vai do dia seguinte ao fechamento anterior até o fechamento da própria fatura.
                - Status: `ABERTA` (ciclo em curso), `FECHADA` (fechou e ainda não venceu), `PAGA` (venceu).
                - Toda fatura vencida foi paga integralmente no vencimento.

                ## Simulações

                - Valor de 1 a %s centavos, de 1 a %d parcelas e taxa de 0 a %s pontos-base ao mês.
                - Taxa padrão da compra parcelada: %s. Taxa padrão do rotativo: %s.
                - %s

                ### Compra parcelada

                %s

                ### Pagamento de fatura e rotativo

                %s

                ## O que este servidor não faz

                - Não grava, contrata, paga, parcela de verdade nem altera limite: só consulta e simula.
                - Simulação não é oferta, proposta nem aprovação de crédito.
                - Qualquer ação sensível exige aprovação humana explícita, fora do agente.
                """.formatted(
                GeradorDeCarteira.DIAS_ENTRE_FECHAMENTO_E_VENCIMENTO,
                milhar(SimulacoesDeCredito.VALOR_MAXIMO_CENTAVOS),
                SimulacoesDeCredito.PARCELAS_MAXIMAS,
                milhar(SimulacoesDeCredito.TAXA_MAXIMA_PONTOS_BASE),
                taxa(SimulacoesDeCredito.TAXA_PADRAO_PARCELADO_PONTOS_BASE),
                taxa(SimulacoesDeCredito.TAXA_PADRAO_ROTATIVO_PONTOS_BASE),
                SimulacoesDeCredito.ARREDONDAMENTO,
                lista(SimulacoesDeCredito.REGRAS_DA_COMPRA),
                lista(SimulacoesDeCredito.REGRAS_DO_PAGAMENTO));
    }

    private static String taxa(int pontosBase) {
        return pontosBase + " pontos-base (" + new TaxaMensal(pontosBase).percentual().toPlainString().replace('.', ',')
                + "% ao mês)";
    }

    private static String milhar(int valor) {
        return String.format(Locale.ROOT, "%,d", valor).replace(',', '.');
    }

    private static String lista(List<String> regras) {
        return regras.stream().map(regra -> "- " + regra).collect(Collectors.joining("\n"));
    }
}
