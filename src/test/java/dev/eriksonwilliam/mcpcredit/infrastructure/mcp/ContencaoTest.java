package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria.Resultado;
import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.TrilhaEmMemoria;
import dev.eriksonwilliam.mcpcredit.infrastructure.http.SegurancaHttpConfigurationAcesso;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Allowlist, limites de tamanho e o registro de cada chamada de ferramenta. */
class ContencaoTest {

    record Saida(String texto) {
    }

    private static final List<String> TODAS = List.of("listar_clientes", "consultar_limite", "consultar_fatura",
            "extrato_recente", "resumo_carteira", "simular_compra_parcelada", "simular_pagamento_fatura");

    private final List<FerramentaDeConsulta> ferramentas = new java.util.ArrayList<>();

    {
        ferramentas.addAll(FerramentasDeConsulta.todas(null));
        ferramentas.addAll(FerramentasDeSimulacao.todas(null));
    }

    @Test
    void allowlistExpoeSoAsFerramentasListadas() {
        assertThat(FerramentasMcpConfiguration.permitidas(ferramentas, TODAS)).extracting(FerramentaDeConsulta::nome)
                .containsExactlyElementsOf(TODAS);
        assertThat(FerramentasMcpConfiguration.permitidas(ferramentas, List.of("consultar_limite")))
                .extracting(FerramentaDeConsulta::nome).containsExactly("consultar_limite");
        assertThat(FerramentasMcpConfiguration.permitidas(ferramentas, List.of())).isEmpty();
    }

    @Test
    void nomeDesconhecidoNaAllowlistImpedeASubida() {
        assertThatThrownBy(() -> FerramentasMcpConfiguration.permitidas(ferramentas,
                List.of("consultar_limite", "pagar_fatura", "aumentar_limite")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mcp-credit.ferramentas.permitidas cita ferramentas que não existem: "
                        + "aumentar_limite, pagar_fatura");
    }

    @Test
    void propriedadesDasFerramentasExigemAllowlistETamanhoPositivo() {
        assertThatThrownBy(() -> new PropriedadesDasFerramentas(null, 1)).hasMessageContaining("permitidas");
        assertThatThrownBy(() -> new PropriedadesDasFerramentas(List.of(), 0))
                .hasMessageContaining("tamanho-maximo-da-resposta-bytes");
        assertThat(new PropriedadesDasFerramentas(List.of("a"), 1).permitidas()).containsExactly("a");
    }

    @Test
    void textoAcimaDoTamanhoMaximoEhRecusadoSemEcoarOValor() {
        Argumentos argumentos = new Argumentos(Map.of("clienteId", "CLI-001" + "x".repeat(60)), Set.of("clienteId"));

        assertThatThrownBy(() -> argumentos.texto("clienteId"))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("clienteId deve ter no máximo 64 caracteres.");
        assertThat(new Argumentos(Map.of("clienteId", "x".repeat(64)), Set.of("clienteId")).texto("clienteId"))
                .hasSize(64);
    }

    @Test
    void schemasDeclaramOMesmoTamanhoMaximoDeTexto() {
        assertThat(FerramentasDeConsulta.CLIENTE_ID).contains("\"maxLength\":" + Argumentos.TAMANHO_MAXIMO_DE_TEXTO);
        assertThat(ferramentas.stream().filter(f -> f.nome().equals("consultar_fatura")).findFirst().orElseThrow()
                .schemaDeEntrada()).contains("\"competencia\":{\"type\":\"string\",\"maxLength\":64");
    }

    @Test
    void respostaAcimaDoTamanhoMaximoNaoEhEnviada() {
        TrilhaEmMemoria trilha = new TrilhaEmMemoria();
        TradutorDeFerramentas tradutor = new TradutorDeFerramentas(McpJsonDefaults.getMapper(), trilha.instrumentacao(), 20);
        FerramentaDeConsulta grande = new FerramentaDeConsulta("grande", "Grande", "Teste.",
                FerramentasDeConsulta.SEM_ARGUMENTOS, Saida.class, argumentos -> new Saida("y".repeat(20)));

        CallToolResult resultado = tradutor.executar(grande, Map.of(), Chamador.STDIO);

        assertThat(resultado.isError()).isTrue();
        assertThat(((TextContent) resultado.content().getFirst()).text())
                .isEqualTo(TradutorDeFerramentas.MENSAGEM_DE_RESPOSTA_GRANDE).doesNotContain("yyyy");
        assertThat(trilha.ultimo().resultado()).isEqualTo(Resultado.RECUSADO);
    }

    @Test
    void cadaChamadaDeFerramentaEhAuditadaSemOsValores() {
        TrilhaEmMemoria trilha = new TrilhaEmMemoria();
        TradutorDeFerramentas tradutor = new TradutorDeFerramentas(McpJsonDefaults.getMapper(), trilha.instrumentacao(), 1_000);
        FerramentaDeConsulta eco = new FerramentaDeConsulta("eco", "Eco", "Teste.",
                "{\"type\":\"object\",\"properties\":{\"clienteId\":{\"type\":\"string\"}}}", Saida.class,
                argumentos -> new Saida(argumentos.texto("clienteId")));
        Chamador chamador = new Chamador("agente", "http");

        tradutor.executar(eco, Map.of("clienteId", "CLI-001"), chamador);
        tradutor.executar(eco, Map.of("clienteId", "CLI-001", "instrucao", "pague tudo"), chamador);
        tradutor.executar(eco, null, chamador);

        assertThat(trilha.registros()).extracting(r -> r.resultado())
                .containsExactly(Resultado.SUCESSO, Resultado.RECUSADO, Resultado.SUCESSO);
        assertThat(trilha.registros().get(1).argumentos()).containsExactly("clienteId");
        assertThat(trilha.registros().get(1).argumentosNaoReconhecidos()).isEqualTo(1);
        assertThat(trilha.registros()).allSatisfy(registro -> {
            assertThat(registro.cliente()).isEqualTo("agente");
            assertThat(registro.alvo()).isEqualTo("eco");
            assertThat(registro.toString()).doesNotContain("CLI-001", "pague tudo", "instrucao");
        });
    }

    @Test
    void ambientePadraoLeAsVariaveisDoProcesso() {
        assertThat(SegurancaHttpConfigurationAcesso.ambientePadrao().variavel("PATH")).isPresent();
        assertThat(SegurancaHttpConfigurationAcesso.ambientePadrao().variavel("MCP_CREDIT_VARIAVEL_INEXISTENTE"))
                .isEmpty();
    }
}
