package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.ServletInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class CorpoEmMemoriaTest {

    private final byte[] original = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);

    @Test
    void corpoPodeSerLidoPorByteEmBlocoEPeloReader() throws IOException {
        CorpoEmMemoria requisicao = new CorpoEmMemoria(new MockHttpServletRequest(), original);
        original[0] = 'X';

        ServletInputStream entrada = requisicao.getInputStream();
        assertThat(entrada.isReady()).isTrue();
        assertThat(entrada.isFinished()).isFalse();
        assertThat(entrada.read()).isEqualTo('{');
        byte[] resto = new byte[10];
        assertThat(entrada.read(resto, 0, 10)).isEqualTo(6);
        assertThat(entrada.isFinished()).isTrue();
        assertThat(requisicao.getReader().readLine()).as("cópia defensiva do corpo").isEqualTo("{\"a\":1}");
    }

    @Test
    void leituraAssincronaNaoEhSuportada() {
        CorpoEmMemoria requisicao = new CorpoEmMemoria(new MockHttpServletRequest(), original);

        assertThatThrownBy(() -> requisicao.getInputStream().setReadListener(null))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
