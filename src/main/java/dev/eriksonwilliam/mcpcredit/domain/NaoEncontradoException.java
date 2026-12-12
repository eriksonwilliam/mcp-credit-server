package dev.eriksonwilliam.mcpcredit.domain;

/** O recurso pedido não existe na carteira fictícia. */
public final class NaoEncontradoException extends ErroDeDominio {

    public NaoEncontradoException(String mensagem) {
        super(mensagem);
    }
}
