package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import java.util.Map;

/**
 * Leitura tipada dos argumentos de uma chamada de ferramenta. O SDK já valida
 * a entrada contra o schema; isto é a segunda barreira, e as mensagens nunca
 * ecoam o valor recebido.
 */
public final class Argumentos {

    private final Map<String, Object> valores;

    public Argumentos(Map<String, Object> valores) {
        this.valores = valores == null ? Map.of() : valores;
    }

    /** Texto opcional: ausente vira {@code null}. */
    public String texto(String nome) {
        Object valor = valores.get(nome);
        if (valor == null || valor instanceof String) {
            return (String) valor;
        }
        throw new ValidacaoException(nome + " deve ser texto.");
    }

    /** Inteiro opcional: ausente vira {@code null}. */
    public Integer inteiro(String nome) {
        Object valor = valores.get(nome);
        if (valor == null || valor instanceof Integer) {
            return (Integer) valor;
        }
        if (valor instanceof Long longo && longo >= Integer.MIN_VALUE && longo <= Integer.MAX_VALUE) {
            return longo.intValue();
        }
        throw new ValidacaoException(nome + " deve ser um número inteiro.");
    }
}
