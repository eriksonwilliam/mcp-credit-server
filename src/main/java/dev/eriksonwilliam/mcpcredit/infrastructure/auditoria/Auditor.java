package dev.eriksonwilliam.mcpcredit.infrastructure.auditoria;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria;
import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria.Resultado;
import dev.eriksonwilliam.mcpcredit.application.TrilhaDeAuditoria;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;

/**
 * Monta as linhas da trilha com o relógio injetado. Dos argumentos recebidos,
 * só os nomes que o contrato aceita entram no registro; os outros viram uma
 * contagem, porque o nome de um campo inventado também é entrada não confiável.
 */
public final class Auditor {

    private final TrilhaDeAuditoria trilha;
    private final Clock relogio;

    public Auditor(TrilhaDeAuditoria trilha, Clock relogio) {
        this.trilha = trilha;
        this.relogio = relogio;
    }

    public Instant agora() {
        return relogio.instant();
    }

    public void registrar(Instant inicio, String cliente, String canal, String tipo, String alvo,
            Collection<String> recebidos, Set<String> aceitos, Resultado resultado, String traceId) {
        Instant fim = relogio.instant();
        int naoReconhecidos = (int) recebidos.stream().filter(nome -> !aceitos.contains(nome)).count();
        trilha.registrar(new RegistroDeAuditoria(fim.toString(), cliente, canal, tipo, alvo,
                recebidos.stream().filter(aceitos::contains).sorted().toList(), naoReconhecidos, resultado,
                Duration.between(inicio, fim).toMillis(), traceId));
    }
}
