package dev.eriksonwilliam.mcpcredit.domain;

/**
 * Erro previsto pelo domínio. A mensagem é escrita para quem chamou a consulta
 * (inclusive um agente) e nunca carrega dado interno: no máximo ecoa um
 * identificador que o próprio chamador informou e que já foi validado.
 */
public abstract sealed class ErroDeDominio extends RuntimeException
        permits ValidacaoException, NaoEncontradoException {

    protected ErroDeDominio(String mensagem) {
        // Sem stack trace: o erro é resposta de negócio, não falha do sistema.
        super(mensagem, null, false, false);
    }
}
