package dev.eriksonwilliam.mcpcredit.domain;

import java.math.BigDecimal;
import java.util.List;

/** Limite do crédito rotativo: o utilizado é o que ainda não foi pago. */
public record Limite(Centavos total, Centavos utilizado) {

    public Limite {
        if (total.valor() <= 0) {
            throw new IllegalArgumentException("limite total deve ser positivo");
        }
        if (utilizado.compareTo(total) > 0) {
            throw new IllegalArgumentException("utilizado não pode exceder o total");
        }
    }

    public static Limite de(Cliente cliente, List<Fatura> faturas) {
        Centavos utilizado = faturas.stream()
                .filter(fatura -> fatura.status() != StatusFatura.PAGA)
                .map(Fatura::total)
                .reduce(Centavos.ZERO, Centavos::mais);
        return new Limite(cliente.limiteTotal(), utilizado);
    }

    public Centavos disponivel() {
        return total.menos(utilizado);
    }

    /** Percentual utilizado com duas casas, truncado. Aritmética inteira até o fim. */
    public BigDecimal utilizacaoPercentual() {
        return BigDecimal.valueOf(utilizado.valor() * 10_000 / total.valor(), 2);
    }
}
