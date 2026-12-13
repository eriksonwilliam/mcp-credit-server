package dev.eriksonwilliam.mcpcredit.domain;

import java.util.regex.Pattern;

/** Identificador sintético de cliente, no formato {@code CLI-NNN}. */
public record ClienteId(String valor) {

    private static final Pattern FORMATO = Pattern.compile("CLI-\\d{3}");

    public ClienteId {
        if (!ehValido(valor)) {
            // A mensagem não ecoa a entrada: ela ainda não foi validada.
            throw new ValidacaoException("clienteId deve seguir o formato CLI-NNN, por exemplo CLI-001.");
        }
    }

    /** Diz se o valor tem o formato de ID sem lançar, para quem só quer saber se pode usá-lo. */
    public static boolean ehValido(String valor) {
        return valor != null && FORMATO.matcher(valor).matches();
    }

    public static ClienteId de(String valor) {
        return new ClienteId(valor);
    }

    public static ClienteId numero(int numero) {
        return new ClienteId("CLI-%03d".formatted(numero));
    }

    @Override
    public String toString() {
        return valor;
    }
}
