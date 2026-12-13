package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class LimitadorDeRequisicoesTest {

    private final RelogioDeTeste relogio = new RelogioDeTeste();
    // 60 por minuto = 1 ficha por segundo; rajada de 3.
    private final LimitadorDeRequisicoes limitador = new LimitadorDeRequisicoes(relogio, new PropriedadesDosLimites(60, 3));

    @Test
    void rajadaAteACapacidadeEDepoisInformaQuantoEsperar() {
        assertThat(limitador.consumir("a")).isZero();
        assertThat(limitador.consumir("a")).isZero();
        assertThat(limitador.consumir("a")).isZero();
        assertThat(limitador.consumir("a")).isEqualTo(1);
        assertThat(limitador.consumir("a")).as("recusa não consome ficha").isEqualTo(1);
    }

    @Test
    void fichaVoltaComOTempoSemPassarDaCapacidade() {
        esgotar("a");
        relogio.avancar(Duration.ofMillis(999));
        assertThat(limitador.consumir("a")).isEqualTo(1);
        relogio.avancar(Duration.ofMillis(1));
        assertThat(limitador.consumir("a")).isZero();

        relogio.avancar(Duration.ofHours(1));
        esgotar("a");
        assertThat(limitador.consumir("a")).as("uma hora parada não vira rajada maior que 3").isEqualTo(1);
    }

    @Test
    void esperaLongaEhArredondadaParaCimaEmSegundos() {
        LimitadorDeRequisicoes lento = new LimitadorDeRequisicoes(relogio, new PropriedadesDosLimites(1, 1));

        assertThat(lento.consumir("a")).isZero();
        assertThat(lento.consumir("a")).isEqualTo(60);
        relogio.avancar(Duration.ofMillis(59_001));
        assertThat(lento.consumir("a")).isEqualTo(1);
    }

    @Test
    void cadaClienteTemSeuProprioBalde() {
        esgotar("a");

        assertThat(limitador.consumir("a")).isPositive();
        assertThat(limitador.consumir("b")).isZero();
    }

    @Test
    void relogioQueVoltaNaoGeraFichas() {
        esgotar("a");
        relogio.avancar(Duration.ofSeconds(-10));

        assertThat(limitador.consumir("a")).isPositive();
    }

    private void esgotar(String cliente) {
        while (limitador.consumir(cliente) == 0) {
            // consome até a primeira recusa
        }
    }
}
