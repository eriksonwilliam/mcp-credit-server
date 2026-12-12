package dev.eriksonwilliam.mcpcredit.domain;

import java.time.LocalDate;

/** Lançamento fictício. O valor é sempre positivo; o tipo diz o sentido. */
public record Transacao(LocalDate data, String descricao, Centavos valor, TipoTransacao tipo) {
}
