package dev.eriksonwilliam.mcpcredit.infrastructure.auditoria;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria;
import dev.eriksonwilliam.mcpcredit.application.TrilhaDeAuditoria;
import io.modelcontextprotocol.json.McpJsonMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.Consumer;

/** Uma linha JSON por registro, entregue ao destino configurado (log ou stderr). */
public final class AuditoriaEmJson implements TrilhaDeAuditoria {

    private final McpJsonMapper json;
    private final Consumer<String> destino;

    public AuditoriaEmJson(McpJsonMapper json, Consumer<String> destino) {
        this.json = json;
        this.destino = destino;
    }

    @Override
    public void registrar(RegistroDeAuditoria registro) {
        try {
            destino.accept(json.writeValueAsString(registro));
        } catch (IOException falha) {
            throw new UncheckedIOException(falha);
        }
    }
}
