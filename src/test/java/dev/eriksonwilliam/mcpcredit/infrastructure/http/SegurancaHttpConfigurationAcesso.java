package dev.eriksonwilliam.mcpcredit.infrastructure.http;

/** Acesso de teste à porta {@link Ambiente} padrão, que os testes de integração substituem. */
public final class SegurancaHttpConfigurationAcesso {

    private SegurancaHttpConfigurationAcesso() {
    }

    public static Ambiente ambientePadrao() {
        return new SegurancaHttpConfiguration().ambiente();
    }
}
