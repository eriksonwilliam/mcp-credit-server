package dev.eriksonwilliam.mcpcredit.domain.simulacao;

import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import java.util.List;

/**
 * Resultado projetado de uma compra parcelada. Se a compra não cabe no
 * disponível, o limite projetado não muda e o excedente diz quanto falta.
 */
public record SimulacaoDeCompra(
        Centavos valor,
        TaxaMensal taxa,
        List<Parcela> cronograma,
        Centavos disponivelAntes,
        boolean cabeNoLimite,
        Centavos disponivelDepois,
        Centavos excedente) {

    public SimulacaoDeCompra {
        cronograma = List.copyOf(cronograma);
    }

    public Centavos total() {
        return cronograma.stream().map(Parcela::valor).reduce(Centavos.ZERO, Centavos::mais);
    }

    public Centavos juros() {
        return total().menos(valor);
    }
}
