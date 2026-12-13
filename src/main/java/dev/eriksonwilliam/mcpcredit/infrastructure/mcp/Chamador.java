package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import io.modelcontextprotocol.server.McpSyncServerExchange;

/**
 * Quem fez a chamada. No HTTP, o filtro de segurança põe o cliente autenticado
 * no contexto do transporte; no stdio não há contexto e o chamador é o
 * processo local que iniciou o servidor.
 */
public record Chamador(String cliente, String canal) {

    public static final String CHAVE_DO_CLIENTE = "mcp-credit.cliente";
    public static final Chamador STDIO = new Chamador("stdio-local", "stdio");

    public static Chamador de(McpSyncServerExchange exchange) {
        Object cliente = exchange == null ? null : exchange.transportContext().get(CHAVE_DO_CLIENTE);
        return cliente instanceof String nome ? new Chamador(nome, "http") : STDIO;
    }
}
