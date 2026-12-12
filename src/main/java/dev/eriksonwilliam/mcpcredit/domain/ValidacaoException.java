package dev.eriksonwilliam.mcpcredit.domain;

/** Entrada fora do formato ou da faixa aceita. */
public final class ValidacaoException extends ErroDeDominio {

    public ValidacaoException(String mensagem) {
        super(mensagem);
    }
}
