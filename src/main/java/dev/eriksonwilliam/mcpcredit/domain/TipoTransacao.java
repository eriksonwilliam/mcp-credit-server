package dev.eriksonwilliam.mcpcredit.domain;

public enum TipoTransacao {
    /** Compra no crédito rotativo: consome limite e entra na fatura do ciclo. */
    COMPRA,
    /** Pagamento integral de uma fatura no vencimento: devolve o limite. */
    PAGAMENTO
}
