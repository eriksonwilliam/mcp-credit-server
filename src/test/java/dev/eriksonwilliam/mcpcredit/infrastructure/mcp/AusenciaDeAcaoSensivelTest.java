package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.eriksonwilliam.mcpcredit.application.Respostas.CompraParceladaSimulada;
import dev.eriksonwilliam.mcpcredit.application.Respostas.PagamentoSimulado;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * ADR-004: não existe ação sensível no servidor, então não há o que aprovar.
 * Estes testes caem se alguém acrescentar uma ferramenta de escrita ou fizer
 * uma simulação parecer uma ação executada.
 */
class AusenciaDeAcaoSensivelTest {

    /** Verbos de consulta e simulação: qualquer outro verbo é ação e precisa de aprovação humana. */
    private static final Pattern VERBO_SOMENTE_LEITURA =
            Pattern.compile("^(listar|consultar|extrato|resumo|simular)_[a-z_]+$");
    private static final Pattern CAMPO_DE_EFETIVACAO =
            Pattern.compile("(?i).*(aprovad|efetivad|protocolo|confirmad|executad|autorizad|contratad).*");

    private final List<FerramentaDeConsulta> ferramentas = new ArrayList<>();

    {
        ferramentas.addAll(FerramentasDeConsulta.todas(null));
        ferramentas.addAll(FerramentasDeSimulacao.todas(null));
    }

    @Test
    void todaFerramentaTemVerboDeConsultaOuSimulacao() {
        assertThat(ferramentas).hasSize(7).allSatisfy(ferramenta -> {
            assertThat(ferramenta.nome()).matches(VERBO_SOMENTE_LEITURA);
            assertThat(ferramenta.descricao()).contains("Somente leitura");
        });
    }

    @Test
    void ferramentasDeSimulacaoSoDevolvemProjecao() {
        assertThat(ferramentas.stream().filter(f -> f.nome().startsWith("simular_")))
                .extracting(FerramentaDeConsulta::tipoDeSaida)
                .containsExactly(CompraParceladaSimulada.class, PagamentoSimulado.class);
    }

    @Test
    void respostaDeSimulacaoNaoTemCampoDeEfetivacao() {
        for (Class<?> tipo : List.of(CompraParceladaSimulada.class, PagamentoSimulado.class)) {
            List<String> campos = Arrays.stream(tipo.getRecordComponents()).map(RecordComponent::getName).toList();

            assertThat(campos).contains("natureza", "aviso", "premissas");
            assertThat(campos).noneMatch(campo -> CAMPO_DE_EFETIVACAO.matcher(campo).matches());
        }
    }
}
