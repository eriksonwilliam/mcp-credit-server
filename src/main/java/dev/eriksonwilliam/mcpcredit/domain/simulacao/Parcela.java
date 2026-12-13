package dev.eriksonwilliam.mcpcredit.domain.simulacao;

import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import java.time.LocalDate;
import java.time.YearMonth;

public record Parcela(int numero, YearMonth competencia, LocalDate vencimento, Centavos valor) {
}
