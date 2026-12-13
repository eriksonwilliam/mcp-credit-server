package dev.eriksonwilliam.mcpcredit.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PoliticasDeCreditoTest {

    private final String texto = PoliticasDeCredito.limites();

    @Test
    void numerosSaemDasConstantesDoCalculo() {
        assertThat(texto)
                .startsWith("# Políticas fictícias de limite e simulação")
                .contains("A fatura fecha 7 dias antes do vencimento.")
                .contains("Valor de 1 a 10.000.000 centavos, de 1 a 24 parcelas e taxa de 0 a 1.500 pontos-base ao mês.")
                .contains("Taxa padrão da compra parcelada: 0 pontos-base (0,00% ao mês).")
                .contains("Taxa padrão do rotativo: 999 pontos-base (9,99% ao mês).")
                .contains(SimulacoesDeCredito.ARREDONDAMENTO)
                .doesNotContain("%s", "%d");
    }

    @Test
    void trazTodasAsRegrasDasSimulacoesEOQueOServidorNaoFaz() {
        List<String> regras = new ArrayList<>(SimulacoesDeCredito.REGRAS_DA_COMPRA);
        regras.addAll(SimulacoesDeCredito.REGRAS_DO_PAGAMENTO);

        assertThat(regras).allSatisfy(regra -> assertThat(texto).contains("- " + regra));
        assertThat(texto)
                .contains("Não reproduzem regra de nenhuma instituição real.")
                .contains("Não grava, contrata, paga, parcela de verdade nem altera limite")
                .contains("Qualquer ação sensível exige aprovação humana explícita, fora do agente.");
    }
}
