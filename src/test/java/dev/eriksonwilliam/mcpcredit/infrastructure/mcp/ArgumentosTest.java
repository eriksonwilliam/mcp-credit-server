package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ArgumentosTest {

    private static final Set<String> TODOS = Set.of("clienteId", "quantidade", "grande", "fracao", "acima", "abaixo");

    @Test
    void semArgumentosTudoEhAusente() {
        Argumentos argumentos = new Argumentos(null, Set.of("clienteId", "quantidade"));

        assertThat(argumentos.texto("clienteId")).isNull();
        assertThat(argumentos.inteiro("quantidade")).isNull();
    }

    @Test
    void leTextoEInteiro() {
        Argumentos argumentos = new Argumentos(Map.of("clienteId", "CLI-001", "quantidade", 5, "grande", 7L), TODOS);

        assertThat(argumentos.texto("clienteId")).isEqualTo("CLI-001");
        assertThat(argumentos.inteiro("quantidade")).isEqualTo(5);
        assertThat(argumentos.inteiro("grande")).isEqualTo(7);
    }

    @Test
    void tipoErradoViraValidacaoSemEcoarOValor() {
        Argumentos argumentos = new Argumentos(Map.of(
                "clienteId", 123,
                "quantidade", "segredo",
                "fracao", 1.5,
                "acima", Long.MAX_VALUE,
                "abaixo", Long.MIN_VALUE), TODOS);

        assertThatThrownBy(() -> argumentos.texto("clienteId"))
                .isInstanceOf(ValidacaoException.class).hasMessage("clienteId deve ser texto.");
        assertThatThrownBy(() -> argumentos.inteiro("quantidade"))
                .isInstanceOf(ValidacaoException.class).hasMessage("quantidade deve ser um número inteiro.");
        assertThatThrownBy(() -> argumentos.inteiro("fracao")).isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> argumentos.inteiro("acima")).isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> argumentos.inteiro("abaixo")).isInstanceOf(ValidacaoException.class);
    }

    @Test
    void campoDesconhecidoEhRecusadoListandoSoOsCamposDoSchema() {
        Map<String, Object> comExtra = Map.of("clienteId", "CLI-001", "segredoInjetado", "x");

        assertThatThrownBy(() -> new Argumentos(comExtra, Set.of("quantidade", "clienteId")))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("Há argumentos não reconhecidos. Aceitos: clienteId, quantidade.")
                .message().doesNotContain("segredoInjetado");
    }

    @Test
    void ferramentaSemArgumentosRecusaQualquerCampo() {
        assertThatThrownBy(() -> new Argumentos(Map.of("extra", true), Set.of()))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("Esta ferramenta não aceita argumentos.");
        assertThat(new Argumentos(Map.of(), Set.of()).texto("qualquer")).isNull();
    }
}
