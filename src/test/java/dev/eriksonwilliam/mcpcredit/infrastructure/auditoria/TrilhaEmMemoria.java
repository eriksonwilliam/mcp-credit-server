package dev.eriksonwilliam.mcpcredit.infrastructure.auditoria;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria;
import dev.eriksonwilliam.mcpcredit.application.TrilhaDeAuditoria;
import dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade.Instrumentacao;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Tracer;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** Trilha de teste: guarda os registros em memória, com relógio fixo. */
public final class TrilhaEmMemoria implements TrilhaDeAuditoria {

    public static final Instant INSTANTE = Instant.parse("2026-12-13T10:00:00Z");

    private final List<RegistroDeAuditoria> registros = new ArrayList<>();

    @Override
    public void registrar(RegistroDeAuditoria registro) {
        registros.add(registro);
    }

    public List<RegistroDeAuditoria> registros() {
        return List.copyOf(registros);
    }

    public RegistroDeAuditoria ultimo() {
        return registros.getLast();
    }

    public Auditor auditor() {
        return new Auditor(this, Clock.fixed(INSTANTE, ZoneOffset.UTC));
    }

    /** Instrumentação que só audita de verdade: span no-op e métricas descartáveis. */
    public Instrumentacao instrumentacao() {
        return new Instrumentacao(auditor(), Tracer.NOOP, new SimpleMeterRegistry());
    }
}
