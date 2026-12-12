package dev.eriksonwilliam.mcpcredit.domain;

import java.time.LocalDate;

/** Lançamento fictício. O valor é sempre positivo; o tipo diz o sentido. */
public record Transacao(LocalDate data, String descricao, Centavos valor, TipoTransacao tipo) {

    public Transacao {
        if (data == null || tipo == null || valor == null) {
            throw new IllegalArgumentException("transação exige data, valor e tipo");
        }
        if (descricao == null || descricao.isBlank()) {
            throw new IllegalArgumentException("transação exige descrição");
        }
        if (valor.valor() == 0) {
            throw new IllegalArgumentException("valor da transação deve ser positivo");
        }
    }
}
