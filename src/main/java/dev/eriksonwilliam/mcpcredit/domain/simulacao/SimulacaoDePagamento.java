package dev.eriksonwilliam.mcpcredit.domain.simulacao;

import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import dev.eriksonwilliam.mcpcredit.domain.Fatura;

/** Resultado projetado de pagar parte ou o total de uma fatura fechada. */
public record SimulacaoDePagamento(
        Fatura fatura,
        Centavos pagamento,
        TaxaMensal taxaRotativo,
        Centavos saldoRotativo,
        Centavos jurosRotativo,
        Centavos disponivelAntes,
        Centavos disponivelDepois) {

    public boolean quitada() {
        return saldoRotativo.equals(Centavos.ZERO);
    }

    /** O que sobra para a próxima fatura: saldo não pago mais os juros de um ciclo. */
    public Centavos saldoProximaFatura() {
        return saldoRotativo.mais(jurosRotativo);
    }
}
