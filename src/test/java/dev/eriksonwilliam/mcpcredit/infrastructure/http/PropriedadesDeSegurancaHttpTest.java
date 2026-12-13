package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class PropriedadesDeSegurancaHttpTest {

    private static final Duration MINUTO = Duration.ofMinutes(1);

    @Test
    void listaDeHostsVaziaOuAusenteImpedeOServidorDeSubir() {
        assertThatThrownBy(() -> new PropriedadesDeSegurancaHttp(null, List.of(), 1, MINUTO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PropriedadesDeSegurancaHttp(List.of(), List.of(), 1, MINUTO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tamanhoDaRequisicaoESessaoOciosaPrecisamSerPositivos() {
        List<String> hosts = List.of("localhost:*");

        assertThatThrownBy(() -> new PropriedadesDeSegurancaHttp(hosts, null, 0, MINUTO))
                .hasMessageContaining("tamanho-maximo-da-requisicao-bytes");
        assertThatThrownBy(() -> new PropriedadesDeSegurancaHttp(hosts, null, 1, null))
                .hasMessageContaining("sessao-ociosa");
        assertThatThrownBy(() -> new PropriedadesDeSegurancaHttp(hosts, null, 1, Duration.ZERO))
                .hasMessageContaining("sessao-ociosa");
        assertThatThrownBy(() -> new PropriedadesDeSegurancaHttp(hosts, null, 1, Duration.ofSeconds(-1)))
                .hasMessageContaining("sessao-ociosa");
    }

    @Test
    void limitesDeUsoPrecisamSerPositivos() {
        assertThatThrownBy(() -> new PropriedadesDosLimites(0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PropriedadesDosLimites(1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new PropriedadesDosLimites(120, 20).rajada()).isEqualTo(20);
    }

    @Test
    void origensAusentesViramListaVazia() {
        PropriedadesDeSegurancaHttp propriedades = new PropriedadesDeSegurancaHttp(List.of("localhost:*"), null, 1, MINUTO);

        assertThat(propriedades.origensPermitidas()).isEmpty();
        assertThat(propriedades.hostsPermitidos()).containsExactly("localhost:*");
    }
}
