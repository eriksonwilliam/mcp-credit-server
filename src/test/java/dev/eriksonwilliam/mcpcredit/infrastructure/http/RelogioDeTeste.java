package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Relógio controlado pelo teste: só anda quando mandam. */
public final class RelogioDeTeste extends Clock {

    private volatile Instant agora = Instant.parse("2026-12-13T10:00:00Z");

    public void avancar(Duration quanto) {
        agora = agora.plus(quanto);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        return this;
    }

    @Override
    public Instant instant() {
        return agora;
    }
}
