package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Balde de fichas por cliente, só com aritmética inteira. Uma ficha vale
 * 60.000 unidades; a cada milissegundo o balde ganha {@code requisicoesPorMinuto}
 * unidades, até a capacidade da rajada.
 */
public final class LimitadorDeRequisicoes {

    private static final long UNIDADES_POR_FICHA = 60_000;

    private final Clock relogio;
    private final long reposicaoPorMilissegundo;
    private final long capacidade;
    private final Map<String, Balde> baldes = new ConcurrentHashMap<>();

    public LimitadorDeRequisicoes(Clock relogio, PropriedadesDosLimites limites) {
        this.relogio = relogio;
        this.reposicaoPorMilissegundo = limites.requisicoesPorMinuto();
        this.capacidade = limites.rajada() * UNIDADES_POR_FICHA;
    }

    /** Segundos até a próxima requisição ser aceita; zero quando esta foi aceita. */
    public long consumir(String cliente) {
        long agora = relogio.millis();
        Balde balde = baldes.compute(cliente, (nome, anterior) -> {
            long unidades = anterior == null
                    ? capacidade
                    : Math.min(capacidade, anterior.unidades() + Math.max(0, agora - anterior.instante()) * reposicaoPorMilissegundo);
            return new Balde(unidades >= UNIDADES_POR_FICHA ? unidades - UNIDADES_POR_FICHA : unidades, agora,
                    unidades >= UNIDADES_POR_FICHA);
        });
        if (balde.aceita()) {
            return 0;
        }
        long faltamMilissegundos = Math.ceilDiv(UNIDADES_POR_FICHA - balde.unidades(), reposicaoPorMilissegundo);
        return Math.ceilDiv(faltamMilissegundos, 1_000);
    }

    private record Balde(long unidades, long instante, boolean aceita) {
    }
}
