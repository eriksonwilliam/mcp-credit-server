package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import java.util.function.Function;

/**
 * Definição de uma ferramenta somente leitura: o contrato que o agente vê
 * (nome, descrição, schema de entrada e tipo de saída) e a consulta que ela faz.
 */
public record FerramentaDeConsulta(
        String nome,
        String titulo,
        String descricao,
        String schemaDeEntrada,
        Class<?> tipoDeSaida,
        Function<Argumentos, Object> consulta) {
}
