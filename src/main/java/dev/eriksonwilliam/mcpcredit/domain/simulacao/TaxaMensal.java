package dev.eriksonwilliam.mcpcredit.domain.simulacao;

import java.math.BigDecimal;

/**
 * Taxa de juros mensal em pontos-base (1 ponto-base = 0,01%). Inteiro de
 * propósito: a taxa nunca passa por {@code double}.
 */
public record TaxaMensal(int pontosBase) {

    public TaxaMensal {
        if (pontosBase < 0) {
            throw new IllegalArgumentException("taxa não pode ser negativa");
        }
    }

    public boolean ehZero() {
        return pontosBase == 0;
    }

    /** Taxa como fração exata: 999 pontos-base viram 0.0999. */
    public BigDecimal fracao() {
        return BigDecimal.valueOf(pontosBase, 4);
    }

    /** Taxa em percentual com duas casas: 999 pontos-base viram 9.99. */
    public BigDecimal percentual() {
        return BigDecimal.valueOf(pontosBase, 2);
    }
}
