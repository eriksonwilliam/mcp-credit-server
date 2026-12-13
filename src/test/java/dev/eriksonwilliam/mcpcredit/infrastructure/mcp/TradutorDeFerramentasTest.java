package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.TrilhaEmMemoria;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class TradutorDeFerramentasTest {

    record Saida(String clienteId, long valorCentavos) {
    }

    private final TrilhaEmMemoria trilha = new TrilhaEmMemoria();
    private final TradutorDeFerramentas tradutor =
            new TradutorDeFerramentas(McpJsonDefaults.getMapper(), trilha.instrumentacao(), 10_000);

    @Test
    void especificacaoDeclaraSomenteLeituraESchemas() {
        SyncToolSpecification especificacao = tradutor.especificacao(ferramenta(argumentos -> new Saida("CLI-001", 1)));

        var tool = especificacao.tool();
        assertThat(tool.name()).isEqualTo("teste");
        assertThat(tool.annotations().readOnlyHint()).isTrue();
        assertThat(tool.annotations().destructiveHint()).isFalse();
        assertThat(tool.annotations().idempotentHint()).isTrue();
        assertThat(tool.annotations().openWorldHint()).isFalse();
        assertThat(tool.inputSchema()).containsEntry("type", "object");
        assertThat(tool.outputSchema()).containsKey("properties");
    }

    @Test
    void sucessoDevolveConteudoEstruturadoETextoComOMesmoJson() {
        SyncToolSpecification especificacao = tradutor.especificacao(new FerramentaDeConsulta("teste", "Teste",
                "Ferramenta de teste.", "{\"type\":\"object\",\"properties\":{\"clienteId\":{\"type\":\"string\"}}}",
                Saida.class, argumentos -> new Saida(argumentos.texto("clienteId"), 1234)));

        CallToolResult resultado = especificacao.callHandler().apply(null,
                CallToolRequest.builder().name("teste").arguments(Map.of("clienteId", "CLI-001")).build());

        assertThat(resultado.isError()).isFalse();
        assertThat(resultado.structuredContent()).isEqualTo(Map.of("clienteId", "CLI-001", "valorCentavos", 1234L));
        assertThat(texto(resultado)).isEqualTo("{\"clienteId\":\"CLI-001\",\"valorCentavos\":1234}");
    }

    @Test
    void erroDeDominioChegaAoAgenteComAMensagemDoDominio() {
        CallToolResult resultado = tradutor.executar(ferramenta(argumentos -> {
            throw new NaoEncontradoException("Cliente CLI-404 não encontrado.");
        }), Map.of(), Chamador.STDIO);

        assertThat(resultado.isError()).isTrue();
        assertThat(texto(resultado)).isEqualTo("Cliente CLI-404 não encontrado.");
        assertThat(resultado.structuredContent()).isNull();
    }

    @Test
    void campoDesconhecidoEhRecusadoMesmoSemAValidacaoDoSdk() {
        // executar() é chamado direto: prova a segunda barreira, independente do schema no SDK.
        CallToolResult resultado = tradutor.executar(ferramenta(argumentos -> new Saida("CLI-001", 1)),
                Map.of("campoInjetado", "x"), Chamador.STDIO);

        assertThat(resultado.isError()).isTrue();
        assertThat(texto(resultado)).isEqualTo("Esta ferramenta não aceita argumentos.");
    }

    @Test
    void ferramentaRealListaOsCamposDoProprioSchemaAoRecusarUmCampoDesconhecido() {
        FerramentaDeConsulta compra = FerramentasDeSimulacao.todas(null).getFirst();

        CallToolResult resultado = tradutor.executar(compra,
                Map.of("clienteId", "CLI-002", "valorCentavos", 100, "parcelas", 3, "cupom", "segredo"),
                Chamador.STDIO);

        assertThat(resultado.isError()).isTrue();
        assertThat(texto(resultado)).isEqualTo(
                "Há argumentos não reconhecidos. Aceitos: clienteId, parcelas, taxaMensalPontosBase, valorCentavos.");
    }

    @Test
    void falhaInesperadaNuncaExpoeMensagemInternaNemStackTrace() {
        CallToolResult resultado = tradutor.executar(ferramenta(argumentos -> {
            throw new IllegalStateException("senha=hunter2 em dev.eriksonwilliam.Interno",
                    new RuntimeException("causa com CLI-007 de outro cliente"));
        }), Map.of(), Chamador.STDIO);

        assertThat(resultado.isError()).isTrue();
        assertThat(texto(resultado))
                .isEqualTo(TradutorDeFerramentas.MENSAGEM_DE_ERRO_INTERNO)
                .doesNotContain("hunter2", "CLI-007", "Exception", "dev.eriksonwilliam", "at ");
    }

    private static FerramentaDeConsulta ferramenta(Function<Argumentos, Object> consulta) {
        return new FerramentaDeConsulta("teste", "Teste", "Ferramenta de teste.",
                FerramentasDeConsulta.SEM_ARGUMENTOS, Saida.class, consulta);
    }

    static String texto(CallToolResult resultado) {
        return ((TextContent) resultado.content().getFirst()).text();
    }
}
