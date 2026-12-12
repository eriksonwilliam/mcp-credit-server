package dev.eriksonwilliam.mcpcredit.domain;

/** Cliente sintético de crédito rotativo. Nenhum campo representa pessoa real. */
public record Cliente(ClienteId id, String nome, Centavos limiteTotal, int diaVencimento) {

    public Cliente {
        if (limiteTotal.valor() <= 0) {
            throw new IllegalArgumentException("limite total deve ser positivo");
        }
        if (diaVencimento < 1 || diaVencimento > 28) {
            throw new IllegalArgumentException("dia de vencimento deve estar entre 1 e 28");
        }
    }
}
