package dev.eriksonwilliam.mcpcredit.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Fatura de uma competência. O total é sempre a soma das compras do ciclo,
 * por construção, para que não exista fatura inconsistente.
 */
public record Fatura(
        YearMonth competencia,
        LocalDate fechamento,
        LocalDate vencimento,
        StatusFatura status,
        List<Transacao> compras) {

    public Fatura {
        if (!vencimento.isAfter(fechamento)) {
            throw new IllegalArgumentException("vencimento deve ser posterior ao fechamento");
        }
        if (compras.stream().anyMatch(transacao -> transacao.tipo() != TipoTransacao.COMPRA)) {
            throw new IllegalArgumentException("fatura só contém compras");
        }
        compras = List.copyOf(compras);
    }

    public Centavos total() {
        return compras.stream().map(Transacao::valor).reduce(Centavos.ZERO, Centavos::mais);
    }
}
