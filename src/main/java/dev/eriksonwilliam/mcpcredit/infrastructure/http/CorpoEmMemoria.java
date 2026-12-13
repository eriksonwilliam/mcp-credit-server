package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Requisição com o corpo já lido e limitado, para o filtro olhar e o transporte ler de novo. */
final class CorpoEmMemoria extends HttpServletRequestWrapper {

    private final byte[] corpo;

    CorpoEmMemoria(HttpServletRequest requisicao, byte[] corpo) {
        super(requisicao);
        this.corpo = corpo.clone();
    }

    @Override
    public ServletInputStream getInputStream() {
        ByteArrayInputStream bytes = new ByteArrayInputStream(corpo);
        return new ServletInputStream() {
            @Override
            public int read() {
                return bytes.read();
            }

            @Override
            public int read(byte[] destino, int inicio, int tamanho) {
                return bytes.read(destino, inicio, tamanho);
            }

            @Override
            public boolean isFinished() {
                return bytes.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener ouvinte) {
                throw new UnsupportedOperationException("leitura assíncrona não é usada pelo transporte MCP");
            }
        };
    }

    @Override
    public BufferedReader getReader() {
        return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
    }
}
