package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TokensDeAcessoTest {

    private static final String TOKEN_A = "a".repeat(32);
    private static final String TOKEN_B = "Zb9._~+/=-".repeat(4);

    @Test
    void cadaTokenIdentificaSeuCliente() {
        TokensDeAcesso tokens = TokensDeAcesso.de(" agente-a=" + TOKEN_A + " , agente-b=" + TOKEN_B);

        assertThat(tokens.cliente(TOKEN_A)).contains("agente-a");
        assertThat(tokens.cliente(TOKEN_B)).contains("agente-b");
        assertThat(tokens.cliente("b".repeat(32))).isEmpty();
        assertThat(tokens.cliente("")).isEmpty();
        assertThat(tokens.clientes()).containsExactlyInAnyOrder("agente-a", "agente-b");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void semTokenOServidorNaoSobe(String bruto) {
        assertThatThrownBy(() -> TokensDeAcesso.de(bruto))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TokensDeAcesso.VARIAVEL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sem-separador", "=tokensemnome0000000000000000000000", "Maiusculo=", "a b=x"})
    void nomeInvalidoEhRecusadoSemRepetirAEntrada(String entrada) {
        assertThatThrownBy(() -> TokensDeAcesso.de(entrada))
                .hasMessageStartingWith("Entrada 1 de " + TokensDeAcesso.VARIAVEL + ": o nome do cliente")
                .hasMessageNotContaining("tokensemnome");
    }

    @Test
    void tokenCurtoOuComCaractereProibidoEhRecusadoSemRepetirOToken() {
        String curto = "segredo-curto";
        String comEspaco = "x".repeat(20) + " " + "y".repeat(20);

        assertThatThrownBy(() -> TokensDeAcesso.de("ok=" + TOKEN_A + ",agente=" + curto))
                .hasMessageStartingWith("Entrada 2 de ")
                .hasMessageContaining("de 32 a 512 caracteres")
                .hasMessageNotContaining(curto);
        assertThatThrownBy(() -> TokensDeAcesso.de("agente=" + comEspaco)).hasMessageNotContaining("xxxx");
    }

    @Test
    void nomeOuTokenRepetidoEhRecusado() {
        assertThatThrownBy(() -> TokensDeAcesso.de("a=" + TOKEN_A + ",a=" + TOKEN_B))
                .hasMessageContaining("repetido").hasMessageNotContaining(TOKEN_B);
        assertThatThrownBy(() -> TokensDeAcesso.de("a=" + TOKEN_A + ",b=" + TOKEN_A))
                .hasMessageContaining("repetido").hasMessageNotContaining(TOKEN_A);
    }

    @Test
    void algoritmoIndisponivelImpedeAAutenticacao() {
        assertThat(TokensDeAcesso.resumo(TokensDeAcesso.ALGORITMO, "x")).hasSize(32);
        assertThatThrownBy(() -> TokensDeAcesso.resumo("ALGORITMO-INEXISTENTE", "x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("ALGORITMO-INEXISTENTE indisponível na JVM");
    }
}
