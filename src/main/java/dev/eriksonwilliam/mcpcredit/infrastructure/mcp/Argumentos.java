package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Leitura tipada dos argumentos de uma chamada de ferramenta. O SDK já valida
 * a entrada contra o schema; isto é a segunda barreira, e as mensagens nunca
 * ecoam o valor nem o nome de campo recebido.
 */
public final class Argumentos {

    /** Nenhum texto do contrato passa disto; o schema declara o mesmo {@code maxLength}. */
    public static final int TAMANHO_MAXIMO_DE_TEXTO = 64;

    private final Map<String, Object> valores;

    /**
     * @param aceitos campos que a ferramenta declara no schema de entrada;
     *                qualquer outro campo é recusado.
     */
    public Argumentos(Map<String, Object> valores, Set<String> aceitos) {
        this.valores = valores == null ? Map.of() : valores;
        if (!aceitos.containsAll(this.valores.keySet())) {
            throw new ValidacaoException(aceitos.isEmpty()
                    ? "Esta ferramenta não aceita argumentos."
                    : "Há argumentos não reconhecidos. Aceitos: " + String.join(", ", new TreeSet<>(aceitos)) + ".");
        }
    }

    /** Texto opcional: ausente vira {@code null}. */
    public String texto(String nome) {
        Object valor = valores.get(nome);
        if (valor != null && !(valor instanceof String)) {
            throw new ValidacaoException(nome + " deve ser texto.");
        }
        String texto = (String) valor;
        if (texto != null && texto.length() > TAMANHO_MAXIMO_DE_TEXTO) {
            throw new ValidacaoException(nome + " deve ter no máximo " + TAMANHO_MAXIMO_DE_TEXTO + " caracteres.");
        }
        return texto;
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
