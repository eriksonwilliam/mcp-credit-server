package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class PropriedadesDeSegurancaHttpTest {

    @Test
    void listaDeHostsVaziaOuAusenteImpedeOServidorDeSubir() {
        assertThatThrownBy(() -> new PropriedadesDeSegurancaHttp(null, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PropriedadesDeSegurancaHttp(List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void origensAusentesViramListaVazia() {
        PropriedadesDeSegurancaHttp propriedades = new PropriedadesDeSegurancaHttp(List.of("localhost:*"), null);

        assertThat(propriedades.origensPermitidas()).isEmpty();
        assertThat(propriedades.hostsPermitidos()).containsExactly("localhost:*");
    }
}
