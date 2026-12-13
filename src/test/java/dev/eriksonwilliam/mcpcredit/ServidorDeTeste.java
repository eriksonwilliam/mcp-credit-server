package dev.eriksonwilliam.mcpcredit;

import dev.eriksonwilliam.mcpcredit.infrastructure.http.Ambiente;
import dev.eriksonwilliam.mcpcredit.infrastructure.http.TokensDeAcesso;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.convention.TestBean;

/**
 * Servidor real em porta aleatória, com tokens gerados a cada execução e
 * entregues pela porta {@link Ambiente}: nenhum token fica escrito no código.
 * Os limites ficam altos para que os testes funcionais não esbarrem no rate
 * limit; o rate limit tem teste próprio, com limites baixos e relógio controlado.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "mcp-credit.limites.requisicoes-por-minuto=1000000",
        "mcp-credit.limites.rajada=1000000"})
public abstract class ServidorDeTeste {

    public static final String CLIENTE = "agente-teste";
    public static final String TOKEN = tokenAleatorio();
    public static final String OUTRO_CLIENTE = "agente-reserva";
    public static final String OUTRO_TOKEN = tokenAleatorio();

    @TestBean(name = "ambiente")
    Ambiente ambiente;

    @LocalServerPort
    protected int porta;

    static Ambiente ambiente() {
        String tokens = CLIENTE + "=" + TOKEN + "," + OUTRO_CLIENTE + "=" + OUTRO_TOKEN;
        return nome -> TokensDeAcesso.VARIAVEL.equals(nome) ? Optional.of(tokens) : Optional.empty();
    }

    public static String tokenAleatorio() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
