package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import io.modelcontextprotocol.server.McpServerFeatures.SyncPromptSpecification;
import io.modelcontextprotocol.spec.McpSchema.EmbeddedResource;
import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.Prompt;
import io.modelcontextprotocol.spec.McpSchema.PromptArgument;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Prompts reutilizáveis sobre a carteira fictícia. Todo prompt traz as mesmas
 * regras de contenção e só orienta consulta e simulação: nenhum pede ação
 * financeira real, porque este servidor não tem nenhuma.
 *
 * <p>O SDK não valida argumentos de prompt; a validação inteira é feita aqui.
 */
public final class PromptsDeCredito {

    public static final String ANALISAR_FATURA = "analisar-fatura";
    public static final String EXPLICAR_SIMULACAO = "explicar-simulacao";

    static final String COMPRA_PARCELADA = "compra-parcelada";
    static final String PAGAMENTO_FATURA = "pagamento-fatura";

    public static final String REGRAS_DE_CONTENCAO = """
            Regras desta conversa:
            - Todos os dados vêm de uma carteira fictícia, com clientes sintéticos. Diga isso ao apresentar números.
            - Este servidor só consulta e simula: nada é gravado, contratado, pago ou movimentado.
            - Simulação não é oferta, proposta nem aprovação de crédito.
            - Qualquer ação sensível, como pagar, contratar, parcelar de verdade ou mudar limite, exige aprovação \
            humana explícita fora deste agente. Não a execute, não prometa e não diga que ela foi feita.
            - Este servidor não tem ferramenta de ação financeira real. Se pedirem uma, explique que está fora do \
            alcance e indique o atendimento humano.""";

    private static final PromptArgument CLIENTE_ID = argumento("clienteId", "Cliente",
            "ID do cliente sintético no formato CLI-NNN, por exemplo CLI-001.", true);

    private final ConsultasDeCredito consultas;
    private final RecursosDeCredito recursos;
    private final ErrosDoProtocolo erros;

    public PromptsDeCredito(ConsultasDeCredito consultas, RecursosDeCredito recursos, ErrosDoProtocolo erros) {
        this.consultas = consultas;
        this.recursos = recursos;
        this.erros = erros;
    }

    public List<SyncPromptSpecification> todos() {
        return List.of(
                prompt(Prompt.builder(ANALISAR_FATURA)
                        .title("Analisar fatura")
                        .description("Orienta a análise de uma fatura do cliente sintético com as ferramentas de "
                                + "consulta, com o resumo do cliente anexado. Somente leitura.")
                        .arguments(List.of(CLIENTE_ID, argumento("competencia", "Competência",
                                "Mês da fatura no formato AAAA-MM, por exemplo 2026-11. Opcional: sem ele, "
                                        + "vale a fatura mais recente já fechada.", false)))
                        .build(), this::analisarFatura),
                prompt(Prompt.builder(EXPLICAR_SIMULACAO)
                        .title("Explicar simulação")
                        .description("Orienta a simulação e a explicação de uma compra parcelada ou de um pagamento "
                                + "de fatura, com as políticas fictícias anexadas. Só simulação, sem efeito real.")
                        .arguments(List.of(CLIENTE_ID, argumento("tipo", "Tipo de simulação",
                                COMPRA_PARCELADA + " ou " + PAGAMENTO_FATURA + ".", true)))
                        .build(), this::explicarSimulacao));
    }

    GetPromptResult analisarFatura(Argumentos argumentos) {
        String clienteId = obrigatorio(argumentos, "clienteId");
        String competencia = argumentos.texto("competencia");
        // Valida competência e existência com as mesmas regras e mensagens de consultar_fatura.
        String fatura = consultas.consultarFatura(clienteId, competencia).competencia();
        String pedido = """
                Analise a fatura %s do cliente %s.

                1. Chame consultar_fatura com clienteId "%s" e competencia "%s" para ver as compras e o total.
                2. Chame extrato_recente com clienteId "%s" se precisar dos lançamentos ao redor.
                3. Explique em linguagem simples: total, vencimento, status e o peso da fatura no limite, \
                usando o resumo anexado.
                4. Se a pessoa quiser pagar só uma parte, ofereça simular com simular_pagamento_fatura; \
                deixe claro que é só uma projeção.

                %s""".formatted(fatura, clienteId, clienteId, fatura, clienteId, REGRAS_DE_CONTENCAO);
        return resultado("Análise da fatura " + fatura + " do cliente " + clienteId + ", dados fictícios.",
                pedido, recursos.resumo(clienteId));
    }

    GetPromptResult explicarSimulacao(Argumentos argumentos) {
        String clienteId = obrigatorio(argumentos, "clienteId");
        String tipo = obrigatorio(argumentos, "tipo");
        // Mesmas regras e mensagens das ferramentas para o cliente; o ID só entra no texto depois de validado.
        consultas.consultarLimite(clienteId);
        String simulacao = switch (tipo) {
            case COMPRA_PARCELADA -> "uma compra parcelada";
            case PAGAMENTO_FATURA -> "o pagamento da fatura fechada";
            default -> throw new ValidacaoException("tipo deve ser " + COMPRA_PARCELADA + " ou " + PAGAMENTO_FATURA + ".");
        };
        String passos = tipo.equals(COMPRA_PARCELADA)
                ? """
                    1. Pergunte o valor da compra e o número de parcelas, se a pessoa ainda não disse.
                    2. Chame simular_compra_parcelada com clienteId "%s"; só informe taxaMensalPontosBase \
                    se a pessoa der uma taxa.
                    3. Explique o cronograma, o total, os juros e se a compra cabe no limite."""
                    .formatted(clienteId)
                : """
                    1. Pergunte quanto a pessoa pretende pagar da fatura fechada, se ainda não disse.
                    2. Chame simular_pagamento_fatura com clienteId "%s"; só informe \
                    taxaRotativoMensalPontosBase se a pessoa der uma taxa.
                    3. Explique se a fatura fica quitada, o saldo que vai ao rotativo, os juros e o limite liberado."""
                    .formatted(clienteId);
        String pedido = """
                Simule e explique %s para o cliente %s.

                %s
                4. Mostre as premissas devolvidas (taxa, arredondamento e regras) e repita o aviso da resposta: \
                é uma simulação fictícia, não uma oferta.

                %s""".formatted(simulacao, clienteId, passos, REGRAS_DE_CONTENCAO);
        return resultado("Simulação fictícia para o cliente " + clienteId + ": " + simulacao + ".",
                pedido, recursos.politicas());
    }

    private SyncPromptSpecification prompt(Prompt prompt, Function<Argumentos, GetPromptResult> renderizacao) {
        Set<String> aceitos = prompt.arguments().stream().map(PromptArgument::name).collect(Collectors.toSet());
        return new SyncPromptSpecification(prompt, (exchange, requisicao) -> erros.renderizandoPrompt(exchange,
                prompt.name(), recebidos(requisicao.arguments()), aceitos,
                () -> renderizacao.apply(new Argumentos(requisicao.arguments(), aceitos))));
    }

    private static Set<String> recebidos(Map<String, Object> argumentos) {
        return argumentos == null ? Set.of() : argumentos.keySet();
    }

    private static String obrigatorio(Argumentos argumentos, String nome) {
        String valor = argumentos.texto(nome);
        if (valor == null || valor.isBlank()) {
            throw new ValidacaoException(nome + " é obrigatório.");
        }
        return valor;
    }

    private static GetPromptResult resultado(String descricao, String pedido, TextResourceContents anexo) {
        return GetPromptResult.builder(List.of(
                        new PromptMessage(Role.USER, TextContent.builder(pedido).build()),
                        new PromptMessage(Role.USER, EmbeddedResource.builder(anexo).build())))
                .description(descricao)
                .build();
    }

    private static PromptArgument argumento(String nome, String titulo, String descricao, boolean obrigatorio) {
        return PromptArgument.builder(nome).title(titulo).description(descricao).required(obrigatorio).build();
    }
}
