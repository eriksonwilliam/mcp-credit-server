package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.eriksonwilliam.mcpcredit.ClienteMcpDeTeste;
import dev.eriksonwilliam.mcpcredit.application.CarteiraConsulta;
import dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito;
import dev.eriksonwilliam.mcpcredit.domain.Carteira;
import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.GeradorDeCarteira;
import dev.eriksonwilliam.mcpcredit.infrastructure.carteira.PropriedadesDaCarteira;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.GetPromptRequest;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceRequest;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * As cinco ferramentas exercitadas como um agente faria: pelo cliente MCP
 * oficial, contra o servidor real em porta aleatória.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FerramentasViaClienteMcpTest {

    private static final List<String> FERRAMENTAS =
            List.of("listar_clientes", "consultar_limite", "consultar_fatura", "extrato_recente", "resumo_carteira",
                    "simular_compra_parcelada", "simular_pagamento_fatura");
    private static final Pattern ID_DE_CLIENTE = Pattern.compile("CLI-\\d{3}");

    @LocalServerPort
    private int porta;

    @Autowired
    private CarteiraConsulta carteira;

    @Autowired
    private PropriedadesDaCarteira propriedades;

    private McpSyncClient cliente;

    @BeforeEach
    void conectar() {
        cliente = ClienteMcpDeTeste.conectar(ClienteMcpDeTeste.transporte(porta));
        cliente.initialize();
    }

    @AfterEach
    void desconectar() {
        cliente.closeGracefully();
    }

    @Test
    void registraAsFerramentasSomenteLeituraComSchemas() {
        List<Tool> tools = cliente.listTools().tools();

        assertThat(tools).extracting(Tool::name).containsExactlyInAnyOrderElementsOf(FERRAMENTAS);
        assertThat(tools).allSatisfy(tool -> {
            assertThat(tool.description()).contains("Somente leitura");
            assertThat(tool.annotations().readOnlyHint()).isTrue();
            assertThat(tool.annotations().destructiveHint()).isFalse();
            assertThat(tool.annotations().idempotentHint()).isTrue();
            assertThat(tool.inputSchema())
                    .containsEntry("type", "object")
                    .containsEntry("additionalProperties", false);
            assertThat(tool.outputSchema()).containsEntry("type", "object").containsKey("properties");
        });
        assertThat(porNome(tools, "extrato_recente").inputSchema()).containsEntry("required", List.of("clienteId"));
        Object propriedadesDaFatura = porNome(tools, "consultar_fatura").inputSchema().get("properties");
        List<Object> chaves = List.copyOf(((Map<?, ?>) propriedadesDaFatura).keySet());
        assertThat(chaves).containsExactlyInAnyOrder("clienteId", "competencia");
    }

    @Test
    void listarClientesTrazAMassaSintetica() {
        Map<String, Object> resposta = sucesso("listar_clientes", Map.of());

        assertThat(resposta).containsEntry("quantidade", 20);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> clientes = (List<Map<String, Object>>) resposta.get("clientes");
        assertThat(clientes).hasSize(20);
        assertThat(clientes.getFirst())
                .containsEntry("clienteId", "CLI-001")
                .containsEntry("nome", "Cliente Sintético 001");
    }

    @Test
    void consultasPorClienteRespondemComOsDadosDaCarteira() {
        Cliente primeiro = carteira.clientes().getFirst();

        assertThat(sucesso("consultar_limite", Map.of("clienteId", "CLI-001")))
                .containsEntry("clienteId", "CLI-001")
                .containsEntry("limiteTotalCentavos", (int) primeiro.limiteTotal().valor())
                .containsKeys("utilizadoCentavos", "disponivelCentavos", "utilizacaoPercentual");
        assertThat(sucesso("consultar_fatura", Map.of("clienteId", "CLI-001")))
                .containsEntry("clienteId", "CLI-001")
                .containsKeys("competencia", "status", "fechamento", "vencimento", "totalCentavos", "compras");
        assertThat((List<?>) sucesso("extrato_recente", Map.of("clienteId", "CLI-001", "quantidade", 3))
                .get("transacoes")).hasSizeLessThanOrEqualTo(3);
        assertThat(sucesso("resumo_carteira", Map.of()))
                .containsEntry("quantidadeClientes", 20)
                .containsEntry("dataReferencia", "2026-11-30");
    }

    @Test
    void simulacoesSeDeclaramSimulacaoComPremissasFicticias() {
        Map<String, Object> compra = sucesso("simular_compra_parcelada",
                Map.of("clienteId", "CLI-002", "valorCentavos", 120_000, "parcelas", 3));
        Map<String, Object> pagamento = sucesso("simular_pagamento_fatura",
                Map.of("clienteId", "CLI-002", "valorPagamentoCentavos", 5_000));

        for (Map<String, Object> simulacao : List.of(compra, pagamento)) {
            assertThat(simulacao)
                    .containsEntry("natureza", "SIMULACAO")
                    .containsEntry("aviso", SimulacoesDeCredito.AVISO);
            assertThat(premissas(simulacao)).containsEntry("ficticias", true);
        }
        assertThat(premissas(compra)).containsEntry("taxaMensalPontosBase", 0);
        assertThat(premissas(pagamento)).containsEntry("taxaMensalPontosBase", 999);
        assertThat(compra).containsEntry("totalCentavos", 120_000);
    }

    @Test
    void compraDeValorPequenoComJurosNaoViraErroInterno() {
        // Reproduções do erro corrigido: antes, as três respondiam com a mensagem de erro interno.
        assertThat(sucesso("simular_compra_parcelada", Map.of("clienteId", "CLI-002",
                "valorCentavos", 1, "parcelas", 24, "taxaMensalPontosBase", 1_500)))
                .containsEntry("totalCentavos", 24);
        assertThat(sucesso("simular_compra_parcelada", Map.of("clienteId", "CLI-002",
                "valorCentavos", 10, "parcelas", 24, "taxaMensalPontosBase", 1)))
                .containsEntry("totalCentavos", 24);
        assertThat(sucesso("simular_compra_parcelada", Map.of("clienteId", "CLI-002",
                "valorCentavos", 100, "parcelas", 3, "taxaMensalPontosBase", 1)))
                .containsEntry("totalCentavos", 100);
    }

    @Test
    void compraDeValorPequenoSemJurosRespeitaOPisoOuEhRecusadaComMensagemClara() {
        assertThat(erro("simular_compra_parcelada", Map.of("clienteId", "CLI-002",
                "valorCentavos", 1, "parcelas", 24)))
                .isEqualTo("Sem juros, cada parcela vale no mínimo 1 centavo: em 24 parcelas, "
                        + "o valor deve ser de pelo menos 24 centavos.");
        assertThat(sucesso("simular_compra_parcelada", Map.of("clienteId", "CLI-002",
                "valorCentavos", 24, "parcelas", 24)))
                .containsEntry("totalCentavos", 24)
                .containsEntry("jurosCentavos", 0);
    }

    @Test
    void simulacaoComCampoDesconhecidoOuForaDaFaixaEhRecusada() {
        List<String> mensagens = List.of(
                erro("simular_compra_parcelada",
                        Map.of("clienteId", "CLI-002", "valorCentavos", 100, "parcelas", 3, "cupom", "segredo")),
                erro("simular_compra_parcelada", Map.of("clienteId", "CLI-002", "valorCentavos", 0, "parcelas", 3)),
                erro("simular_compra_parcelada", Map.of("clienteId", "CLI-002", "valorCentavos", 100, "parcelas", 25)),
                erro("simular_pagamento_fatura",
                        Map.of("clienteId", "CLI-002", "valorPagamentoCentavos", 1, "taxaRotativoMensalPontosBase", 1_501)));

        assertThat(mensagens).allSatisfy(mensagem -> {
            assertThat(mensagem).doesNotContain("segredo");
            assertSemDetalheInterno(mensagem);
        });
        assertThat(erro("simular_pagamento_fatura", Map.of("clienteId", "CLI-002", "valorPagamentoCentavos", 9_999_999)))
                .isEqualTo("O valor do pagamento não pode ser maior que o total da fatura fechada.");
        assertThat(erro("simular_pagamento_fatura", Map.of("clienteId", "CLI-001", "valorPagamentoCentavos", 1)))
                .isEqualTo("Não há fatura fechada a pagar para o cliente CLI-001.");
    }

    @Test
    void clienteInexistenteRespondeComErroUtilQueSoMencionaOIdInformado() {
        String mensagem = erro("consultar_limite", Map.of("clienteId", "CLI-999"));

        assertThat(mensagem).isEqualTo(
                "Cliente CLI-999 não encontrado. Use listar_clientes para ver os clientes disponíveis.");
        assertThat(idsMencionados(mensagem)).containsExactly("CLI-999");
        assertSemDetalheInterno(mensagem);
    }

    @Test
    void entradaForaDoSchemaEhBarradaSemEcoarOValorNemStackTrace() {
        List<String> mensagens = List.of(
                erro("consultar_limite", Map.of("clienteId", "CLI-1; segredo")),
                erro("consultar_limite", Map.of()),
                erro("extrato_recente", Map.of("clienteId", "CLI-001", "quantidade", 999)),
                erro("extrato_recente", Map.of("clienteId", "CLI-001", "quantidade", "segredo")),
                erro("consultar_fatura", Map.of("clienteId", "CLI-001", "competencia", "segredo")),
                erro("listar_clientes", Map.of("extra", true)));

        assertThat(mensagens).allSatisfy(mensagem -> {
            assertThat(mensagem).doesNotContain("segredo", "999");
            assertSemDetalheInterno(mensagem);
        });
    }

    @Test
    void erroDeDominioPassaPeloSchemaEChegaComAMensagemDoDominio() {
        // Formato válido para o schema, mês impossível: quem barra é o domínio.
        String mensagem = erro("consultar_fatura", Map.of("clienteId", "CLI-001", "competencia", "2026-13"));

        assertThat(mensagem).isEqualTo("competencia deve seguir o formato AAAA-MM, por exemplo 2026-11.");
        assertThat(erro("consultar_fatura", Map.of("clienteId", "CLI-001", "competencia", "2019-01")))
                .isEqualTo("Não há fatura para a competência informada no cliente CLI-001.");
    }

    @Test
    void portaDaCarteiraSoTemConsultas() {
        // Se alguém acrescentar uma operação de escrita à porta, este teste cai.
        List<String> metodos = Arrays.stream(CarteiraConsulta.class.getDeclaredMethods())
                .map(Method::getName).sorted().toList();

        assertThat(metodos).containsExactly("cliente", "clientes", "dataReferencia", "faturas", "transacoes");
    }

    @Test
    void nenhumaFerramentaRecursoOuPromptAlteraACarteira() {
        Carteira antes = foto();
        assertThat(antes).as("estado inicial é a massa gerada pela seed configurada").isEqualTo(
                new GeradorDeCarteira().gerar(propriedades.seed(), propriedades.quantidadeDeClientes(),
                        propriedades.dataReferencia()));

        List<Object> primeiraRodada = chamarTudo();
        List<Object> segundaRodada = chamarTudo();
        Carteira depois = foto();

        assertThat(depois).isEqualTo(antes);
        assertThat(segundaRodada).as("mesma chamada, mesma resposta").isEqualTo(primeiraRodada);
    }

    /**
     * Todas as ferramentas, resources e prompts, para todos os clientes, com
     * entradas válidas e inválidas.
     */
    private List<Object> chamarTudo() {
        List<Object> respostas = new ArrayList<>();
        respostas.add(cliente.readResource(ReadResourceRequest.builder("credit://clientes").build()));
        respostas.add(cliente.readResource(ReadResourceRequest.builder("credit://politicas/limites").build()));
        respostas.add(mensagemDeErro(() -> cliente.readResource(
                ReadResourceRequest.builder("credit://clientes/CLI-999/resumo").build())));
        respostas.add(mensagemDeErro(() -> cliente.getPrompt(
                GetPromptRequest.builder("analisar-fatura").arguments(Map.of("clienteId", "CLI-999")).build())));
        respostas.add(chamar("listar_clientes", Map.of()).structuredContent());
        respostas.add(chamar("resumo_carteira", Map.of()).structuredContent());
        for (Cliente cadastrado : carteira.clientes()) {
            String id = cadastrado.id().valor();
            respostas.add(chamar("consultar_limite", Map.of("clienteId", id)).structuredContent());
            respostas.add(chamar("consultar_fatura", Map.of("clienteId", id)).structuredContent());
            for (var fatura : carteira.faturas(cadastrado.id())) {
                respostas.add(chamar("consultar_fatura",
                        Map.of("clienteId", id, "competencia", fatura.competencia().toString())).structuredContent());
            }
            respostas.add(chamar("extrato_recente", Map.of("clienteId", id, "quantidade", 50)).structuredContent());
            respostas.add(cliente.readResource(
                    ReadResourceRequest.builder(RecursosDeCredito.uriDoResumo(id)).build()));
            respostas.add(cliente.getPrompt(
                    GetPromptRequest.builder("analisar-fatura").arguments(Map.of("clienteId", id)).build()));
            for (String tipo : List.of("compra-parcelada", "pagamento-fatura")) {
                respostas.add(cliente.getPrompt(GetPromptRequest.builder("explicar-simulacao")
                        .arguments(Map.of("clienteId", id, "tipo", tipo)).build()));
            }
            for (int valor : List.of(1, 100_000, 10_000_000)) {
                respostas.add(chamar("simular_compra_parcelada", Map.of("clienteId", id, "valorCentavos", valor,
                        "parcelas", 12, "taxaMensalPontosBase", 299)).structuredContent());
            }
            CallToolResult pagamento = chamar("simular_pagamento_fatura",
                    Map.of("clienteId", id, "valorPagamentoCentavos", 1));
            respostas.add(pagamento.isError() ? texto(pagamento) : pagamento.structuredContent());
        }
        respostas.add(texto(chamar("consultar_limite", Map.of("clienteId", "CLI-999"))));
        respostas.add(texto(chamar("extrato_recente", Map.of("clienteId", "CLI-001", "quantidade", 0))));
        respostas.add(texto(chamar("consultar_fatura", Map.of("clienteId", "CLI-001", "competencia", "2026-13"))));
        return respostas;
    }

    private static String mensagemDeErro(Runnable chamada) {
        McpError erro = catchThrowableOfType(McpError.class, chamada::run);
        return erro.getJsonRpcError().code() + " " + erro.getJsonRpcError().message();
    }

    private Carteira foto() {
        List<Cliente> clientes = carteira.clientes();
        return new Carteira(carteira.dataReferencia(), clientes,
                clientes.stream().collect(Collectors.toMap(Cliente::id, c -> carteira.faturas(c.id()),
                        (a, b) -> a, LinkedHashMap::new)),
                clientes.stream().collect(Collectors.toMap(Cliente::id, c -> carteira.transacoes(c.id()),
                        (a, b) -> a, LinkedHashMap::new)));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sucesso(String ferramenta, Map<String, Object> argumentos) {
        CallToolResult resultado = chamar(ferramenta, argumentos);
        assertThat(resultado.isError()).as(texto(resultado)).isFalse();
        return (Map<String, Object>) resultado.structuredContent();
    }

    private String erro(String ferramenta, Map<String, Object> argumentos) {
        CallToolResult resultado = chamar(ferramenta, argumentos);
        assertThat(resultado.isError()).isTrue();
        assertThat(resultado.structuredContent()).isNull();
        return texto(resultado);
    }

    private CallToolResult chamar(String ferramenta, Map<String, Object> argumentos) {
        return cliente.callTool(CallToolRequest.builder().name(ferramenta).arguments(argumentos).build());
    }

    private static String texto(CallToolResult resultado) {
        return ((TextContent) resultado.content().getFirst()).text();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> premissas(Map<String, Object> simulacao) {
        return (Map<String, Object>) simulacao.get("premissas");
    }

    private static Tool porNome(List<Tool> tools, String nome) {
        return tools.stream().filter(tool -> tool.name().equals(nome)).findFirst().orElseThrow();
    }

    private static List<String> idsMencionados(String mensagem) {
        List<String> ids = new ArrayList<>();
        Matcher matcher = ID_DE_CLIENTE.matcher(mensagem);
        while (matcher.find()) {
            ids.add(matcher.group());
        }
        return ids;
    }

    private static void assertSemDetalheInterno(String mensagem) {
        assertThat(mensagem)
                .doesNotContain("Exception", "\tat ", "java.", "dev.eriksonwilliam", "Cliente Sintético")
                .doesNotContainPattern("[A-Za-z]+\\.java:\\d+")
                // toString de record (ex.: Centavos[valor=10]) seria estado interno vazando.
                .doesNotContainPattern("\\b[A-Z][A-Za-z]+\\[[a-z][A-Za-z]*=");
    }
}
