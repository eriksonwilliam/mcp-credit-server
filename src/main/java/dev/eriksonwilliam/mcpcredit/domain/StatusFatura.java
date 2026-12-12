package dev.eriksonwilliam.mcpcredit.domain;

public enum StatusFatura {
    /** Ciclo em curso: ainda recebe compras. */
    ABERTA,
    /** Ciclo encerrado, aguardando o vencimento. */
    FECHADA,
    /** Vencimento já passou e a fatura foi paga integralmente. */
    PAGA
}
