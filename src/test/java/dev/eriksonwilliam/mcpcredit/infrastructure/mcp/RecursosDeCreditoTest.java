package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.application.PoliticasDeCredito;
import dev.eriksonwilliam.mcpcredit.domain.GeradorDeCarteira;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.TrilhaEmMemoria;
import dev.eriksonwilliam.mcpcredit.infrastructure.carteira.CarteiraEmMemoria;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceTemplateSpecification;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.ErrorCodes;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceRequest;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceResult;
import io.modelcontextprotocol.spec.McpSchema.Resource;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RecursosDeCreditoTest {

    private static final McpJsonMapper JSON = McpJsonDefaults.getMapper();

    private final ConsultasDeCredito consultas = new ConsultasDeCredito(new CarteiraEmMemoria(
            new GeradorDeCarteira().gerar(42, 20, LocalDate.of(2026, 11, 30))));
    private final TrilhaEmMemoria trilha = new TrilhaEmMemoria();
    private final ErrosDoProtocolo erros = new ErrosDoProtocolo(trilha.instrumentacao());
    private final RecursosDeCredito recursos = new RecursosDeCredito(consultas, JSON, erros);

    @Test
    void recursosFixosTemUriEstavelMimeTypeEDescricao() {
        List<Resource> fixos = recursos.estaticos().stream().map(SyncResourceSpecification::resource).toList();

        assertThat(fixos).extracting(Resource::uri)
                .containsExactly("credit://clientes", "credit://politicas/limites");
        assertThat(fixos).extracting(Resource::mimeType).containsExactly("application/json", "text/markdown");
        assertThat(fixos).allSatisfy(recurso -> {
            assertThat(recurso.name()).isNotBlank();
            assertThat(recurso.title()).isNotBlank();
            assertThat(recurso.description()).contains("Somente leitura");
        });
    }

    @Test
    void modeloDoResumoTemUriEstavelMimeTypeEDescricao() {
        var modelo = recursos.modelos().getFirst().resourceTemplate();

        assertThat(recursos.modelos()).hasSize(1);
        assertThat(modelo.uriTemplate()).isEqualTo("credit://clientes/{clienteId}/resumo");
        assertThat(modelo.mimeType()).isEqualTo("application/json");
        assertThat(modelo.description()).contains("CLI-NNN", "Somente leitura");
        assertThat(RecursosDeCredito.uriDoResumo("CLI-007")).isEqualTo("credit://clientes/CLI-007/resumo");
    }

    @Test
    void leituraDosFixosDevolveOMesmoConteudoDasConsultas() throws IOException {
        TextResourceContents clientes = ler(recursos.estaticos().get(0), "credit://clientes");
        TextResourceContents politicas = ler(recursos.estaticos().get(1), "credit://politicas/limites");

        assertThat(clientes.mimeType()).isEqualTo("application/json");
        assertThat(JSON.readValue(clientes.text(), new TypeRef<Map<String, Object>>() {
        })).containsEntry("quantidade", 20);
        assertThat(politicas.mimeType()).isEqualTo("text/markdown");
        assertThat(politicas.text()).isEqualTo(PoliticasDeCredito.limites());
    }

    @Test
    void leituraDoResumoExtraiOClienteDaUri() throws IOException {
        TextResourceContents resumo = ler(recursos.modelos().getFirst(), "credit://clientes/CLI-002/resumo");

        assertThat(resumo.uri()).isEqualTo("credit://clientes/CLI-002/resumo");
        assertThat(JSON.readValue(resumo.text(), new TypeRef<Map<String, Object>>() {
        })).containsEntry("clienteId", "CLI-002").containsEntry("ficticio", true).containsKey("faturas");
    }

    @Test
    void clienteInexistenteEhRecursoNaoEncontradoComAMensagemDasFerramentas() {
        McpError erro = falha(recursos.modelos().getFirst(), "credit://clientes/CLI-999/resumo");

        assertThat(erro.getJsonRpcError().code()).isEqualTo(ErrorCodes.RESOURCE_NOT_FOUND);
        assertThat(erro.getJsonRpcError().message())
                .isEqualTo("Cliente CLI-999 não encontrado. Use listar_clientes para ver os clientes disponíveis.");
        assertThat(erro.getJsonRpcError().data()).isNull();
    }

    @Test
    void idMalFormadoNaUriEhParametroInvalidoSemEcoarOValor() {
        McpError erro = falha(recursos.modelos().getFirst(), "credit://clientes/segredo';--/resumo");

        assertThat(erro.getJsonRpcError().code()).isEqualTo(ErrorCodes.INVALID_PARAMS);
        assertThat(erro.getJsonRpcError().message())
                .isEqualTo("clienteId deve seguir o formato CLI-NNN, por exemplo CLI-001.")
                .doesNotContain("segredo");
    }

    @Test
    void falhaAoSerializarViraErroInternoGenerico() {
        McpJsonMapper quebrado = (McpJsonMapper) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {McpJsonMapper.class}, (proxy, metodo, argumentos) -> {
                    throw new IOException("detalhe interno com CLI-013");
                });
        RecursosDeCredito comFalha = new RecursosDeCredito(consultas, quebrado, erros);

        McpError erro = falha(comFalha.estaticos().getFirst(), "credit://clientes");

        assertThat(erro.getJsonRpcError().code()).isEqualTo(ErrorCodes.INTERNAL_ERROR);
        assertThat(erro.getJsonRpcError().message())
                .isEqualTo(ErrosDoProtocolo.MENSAGEM_DE_ERRO_INTERNO)
                .doesNotContain("CLI-013", "IOException");
        assertThat(erro.getJsonRpcError().data()).isNull();
    }

    private static TextResourceContents ler(SyncResourceSpecification especificacao, String uri) {
        return primeiro(especificacao.readHandler().apply(null, ReadResourceRequest.builder(uri).build()));
    }

    private static TextResourceContents ler(SyncResourceTemplateSpecification especificacao, String uri) {
        return primeiro(especificacao.readHandler().apply(null, ReadResourceRequest.builder(uri).build()));
    }

    private static TextResourceContents primeiro(ReadResourceResult resultado) {
        assertThat(resultado.contents()).hasSize(1);
        return (TextResourceContents) resultado.contents().getFirst();
    }

    private static McpError falha(SyncResourceSpecification especificacao, String uri) {
        return catchThrowableOfType(McpError.class,
                () -> especificacao.readHandler().apply(null, ReadResourceRequest.builder(uri).build()));
    }

    private static McpError falha(SyncResourceTemplateSpecification especificacao, String uri) {
        return catchThrowableOfType(McpError.class,
                () -> especificacao.readHandler().apply(null, ReadResourceRequest.builder(uri).build()));
    }
}
