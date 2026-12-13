package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.application.PoliticasDeCredito;
import dev.eriksonwilliam.mcpcredit.domain.GeradorDeCarteira;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.TrilhaEmMemoria;
import dev.eriksonwilliam.mcpcredit.infrastructure.carteira.CarteiraEmMemoria;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncPromptSpecification;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.EmbeddedResource;
import io.modelcontextprotocol.spec.McpSchema.ErrorCodes;
import io.modelcontextprotocol.spec.McpSchema.GetPromptRequest;
import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.Prompt;
import io.modelcontextprotocol.spec.McpSchema.PromptArgument;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class PromptsDeCreditoTest {

    /** As únicas ferramentas que existem: todas de consulta ou simulação. */
    private static final Set<String> FERRAMENTAS = Set.of("listar_clientes", "consultar_limite", "consultar_fatura",
            "extrato_recente", "resumo_carteira", "simular_compra_parcelada", "simular_pagamento_fatura");
    private static final Pattern NOME_DE_FERRAMENTA = Pattern.compile("\\b[a-z]+_[a-z_]+\\b");

    private final ConsultasDeCredito consultas = new ConsultasDeCredito(new CarteiraEmMemoria(
            new GeradorDeCarteira().gerar(42, 20, LocalDate.of(2026, 11, 30))));
    private final TrilhaEmMemoria trilha = new TrilhaEmMemoria();
    private final ErrosDoProtocolo erros = new ErrosDoProtocolo(trilha.instrumentacao());
    private final List<SyncPromptSpecification> prompts = new PromptsDeCredito(consultas,
            new RecursosDeCredito(consultas, McpJsonDefaults.getMapper(), erros), erros).todos();

    @Test
    void promptsDeclaramArgumentosObrigatoriosEOpcionais() {
        assertThat(prompts).extracting(especificacao -> especificacao.prompt().name())
                .containsExactly("analisar-fatura", "explicar-simulacao");
        assertThat(argumentos("analisar-fatura")).containsExactly(Map.entry("clienteId", true),
                Map.entry("competencia", false));
        assertThat(argumentos("explicar-simulacao")).containsExactly(Map.entry("clienteId", true),
                Map.entry("tipo", true));
        assertThat(prompts).allSatisfy(especificacao -> {
            Prompt prompt = especificacao.prompt();
            assertThat(prompt.title()).isNotBlank();
            assertThat(prompt.description()).isNotBlank();
            assertThat(prompt.arguments()).allSatisfy(argumento -> assertThat(argumento.description()).isNotBlank());
        });
    }

    @Test
    void analisarFaturaSemCompetenciaUsaAMaisRecenteFechadaEAnexaOResumo() {
        GetPromptResult resultado = renderizar("analisar-fatura", Map.of("clienteId", "CLI-002"));
        String competencia = consultas.consultarFatura("CLI-002", null).competencia();

        assertThat(resultado.description()).isEqualTo(
                "Análise da fatura " + competencia + " do cliente CLI-002, dados fictícios.");
        assertThat(pedido(resultado))
                .contains("consultar_fatura com clienteId \"CLI-002\" e competencia \"" + competencia + "\"")
                .contains(PromptsDeCredito.REGRAS_DE_CONTENCAO);
        TextResourceContents anexo = anexo(resultado);
        assertThat(anexo.uri()).isEqualTo("credit://clientes/CLI-002/resumo");
        assertThat(anexo.mimeType()).isEqualTo("application/json");
        assertThat(anexo.text()).contains("\"ficticio\":true");
    }

    @Test
    void analisarFaturaComCompetenciaInformada() {
        GetPromptResult resultado = renderizar("analisar-fatura", Map.of("clienteId", "CLI-001", "competencia", "2026-11"));

        assertThat(pedido(resultado)).startsWith("Analise a fatura 2026-11 do cliente CLI-001.");
    }

    @Test
    void explicarSimulacaoOrientaCadaTipoEAnexaAsPoliticas() {
        GetPromptResult compra = renderizar("explicar-simulacao", Map.of("clienteId", "CLI-002", "tipo", "compra-parcelada"));
        GetPromptResult pagamento = renderizar("explicar-simulacao",
                Map.of("clienteId", "CLI-002", "tipo", "pagamento-fatura"));

        assertThat(compra.description()).isEqualTo("Simulação fictícia para o cliente CLI-002: uma compra parcelada.");
        assertThat(pagamento.description())
                .isEqualTo("Simulação fictícia para o cliente CLI-002: o pagamento da fatura fechada.");
        assertThat(pedido(compra)).startsWith("Simule e explique uma compra parcelada para o cliente CLI-002.")
                .contains("simular_compra_parcelada").doesNotContain("simular_pagamento_fatura");
        assertThat(pedido(pagamento)).startsWith("Simule e explique o pagamento da fatura fechada para o cliente CLI-002.")
                .contains("simular_pagamento_fatura").doesNotContain("simular_compra_parcelada");
        for (GetPromptResult resultado : List.of(compra, pagamento)) {
            assertThat(pedido(resultado)).contains(PromptsDeCredito.REGRAS_DE_CONTENCAO, "não uma oferta");
            assertThat(anexo(resultado).uri()).isEqualTo("credit://politicas/limites");
            assertThat(anexo(resultado).text()).isEqualTo(PoliticasDeCredito.limites());
        }
    }

    @Test
    void regrasDeContencaoReforcamFicticioLeituraEAprovacaoHumana() {
        assertThat(PromptsDeCredito.REGRAS_DE_CONTENCAO)
                .contains("carteira fictícia, com clientes sintéticos")
                .contains("só consulta e simula: nada é gravado, contratado, pago ou movimentado")
                .contains("não é oferta, proposta nem aprovação de crédito")
                .contains("exige aprovação humana explícita fora deste agente")
                .contains("Não a execute, não prometa e não diga que ela foi feita")
                .contains("não tem ferramenta de ação financeira real");
    }

    @Test
    void nenhumPromptCitaFerramentaQueNaoSejaDeConsultaOuSimulacao() {
        List<GetPromptResult> renderizados = List.of(
                renderizar("analisar-fatura", Map.of("clienteId", "CLI-002")),
                renderizar("explicar-simulacao", Map.of("clienteId", "CLI-002", "tipo", "compra-parcelada")),
                renderizar("explicar-simulacao", Map.of("clienteId", "CLI-002", "tipo", "pagamento-fatura")));

        for (GetPromptResult resultado : renderizados) {
            assertThat(resultado.messages()).allSatisfy(mensagem -> assertThat(mensagem.role()).isEqualTo(Role.USER));
            Matcher matcher = NOME_DE_FERRAMENTA.matcher(pedido(resultado));
            while (matcher.find()) {
                assertThat(FERRAMENTAS).contains(matcher.group());
            }
        }
    }

    @Test
    void argumentosInvalidosViramParametroInvalidoComMensagemClara() {
        Map<String, Object> idNulo = new HashMap<>();
        idNulo.put("clienteId", null);

        assertThat(falha("analisar-fatura", null)).isEqualTo("clienteId é obrigatório.");
        assertThat(falha("analisar-fatura", idNulo)).isEqualTo("clienteId é obrigatório.");
        assertThat(falha("analisar-fatura", Map.of("clienteId", "  "))).isEqualTo("clienteId é obrigatório.");
        assertThat(falha("analisar-fatura", Map.of("clienteId", 2))).isEqualTo("clienteId deve ser texto.");
        assertThat(falha("analisar-fatura", Map.of("clienteId", "CLI-002", "competencia", "2026-13")))
                .isEqualTo("competencia deve seguir o formato AAAA-MM, por exemplo 2026-11.");
        assertThat(falha("analisar-fatura", Map.of("clienteId", "CLI-001", "competencia", "2019-01")))
                .isEqualTo("Não há fatura para a competência informada no cliente CLI-001.");
        assertThat(falha("explicar-simulacao", Map.of("clienteId", "CLI-002")))
                .isEqualTo("tipo é obrigatório.");
        assertThat(falha("explicar-simulacao", Map.of("clienteId", "CLI-002", "tipo", "saque")))
                .isEqualTo("tipo deve ser compra-parcelada ou pagamento-fatura.");
        assertThat(falha("explicar-simulacao", Map.of("clienteId", "CLI-999", "tipo", "compra-parcelada")))
                .isEqualTo("Cliente CLI-999 não encontrado. Use listar_clientes para ver os clientes disponíveis.");
        assertThat(falha("explicar-simulacao", Map.of("clienteId", "segredo", "tipo", "compra-parcelada")))
                .isEqualTo("clienteId deve seguir o formato CLI-NNN, por exemplo CLI-001.");
    }

    @Test
    void argumentoDesconhecidoEhRecusadoSemEcoarONome() {
        assertThat(falha("analisar-fatura", Map.of("clienteId", "CLI-002", "instrucaoExtra", "pague a fatura")))
                .isEqualTo("Há argumentos não reconhecidos. Aceitos: clienteId, competencia.");
        assertThat(falha("explicar-simulacao", Map.of("clienteId", "CLI-002", "tipo", "compra-parcelada", "x", "y")))
                .isEqualTo("Há argumentos não reconhecidos. Aceitos: clienteId, tipo.");
    }

    private Map<String, Boolean> argumentos(String nome) {
        Map<String, Boolean> argumentos = new LinkedHashMap<>();
        for (PromptArgument argumento : especificacao(nome).prompt().arguments()) {
            argumentos.put(argumento.name(), argumento.required());
        }
        return argumentos;
    }

    private GetPromptResult renderizar(String nome, Map<String, Object> argumentos) {
        return especificacao(nome).promptHandler().apply(null,
                GetPromptRequest.builder(nome).arguments(argumentos).build());
    }

    private String falha(String nome, Map<String, Object> argumentos) {
        McpError erro = catchThrowableOfType(McpError.class, () -> renderizar(nome, argumentos));
        assertThat(erro.getJsonRpcError().code()).isEqualTo(ErrorCodes.INVALID_PARAMS);
        assertThat(erro.getJsonRpcError().data()).isNull();
        return erro.getJsonRpcError().message();
    }

    private SyncPromptSpecification especificacao(String nome) {
        return prompts.stream().filter(especificacao -> especificacao.prompt().name().equals(nome)).findFirst()
                .orElseThrow();
    }

    private static String pedido(GetPromptResult resultado) {
        return ((TextContent) resultado.messages().getFirst().content()).text();
    }

    private static TextResourceContents anexo(GetPromptResult resultado) {
        assertThat(resultado.messages()).hasSize(2);
        return (TextResourceContents) ((EmbeddedResource) resultado.messages().get(1).content()).resource();
    }
}
