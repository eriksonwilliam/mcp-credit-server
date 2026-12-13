package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ClientesListados;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ExtratoConsultado;
import dev.eriksonwilliam.mcpcredit.application.Respostas.FaturaConsultada;
import dev.eriksonwilliam.mcpcredit.application.Respostas.LimiteConsultado;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ResumoDaCarteira;
import java.util.List;

/** As ferramentas somente leitura da fase 1 e seus contratos de entrada. */
public final class FerramentasDeConsulta {

    static final String SEM_ARGUMENTOS = """
            {"type":"object","properties":{},"additionalProperties":false}""";

    static final String CLIENTE_ID = """
            "clienteId":{"type":"string","maxLength":64,"pattern":"^CLI-[0-9]{3}$",\
            "description":"ID do cliente sintético no formato CLI-NNN, por exemplo CLI-001. Obtenha com listar_clientes."}""";

    private FerramentasDeConsulta() {
    }

    public static List<FerramentaDeConsulta> todas(ConsultasDeCredito consultas) {
        return List.of(
                new FerramentaDeConsulta(
                        "listar_clientes",
                        "Listar clientes",
                        "Lista os clientes da carteira fictícia com ID, nome sintético, limite total em centavos "
                                + "e dia de vencimento. Use para descobrir o clienteId das outras ferramentas. "
                                + "Somente leitura.",
                        SEM_ARGUMENTOS,
                        ClientesListados.class,
                        argumentos -> consultas.listarClientes()),
                new FerramentaDeConsulta(
                        "consultar_limite",
                        "Consultar limite",
                        "Mostra o limite do crédito rotativo de um cliente na data de referência: total, utilizado "
                                + "e disponível em centavos, e o percentual utilizado. O utilizado é a soma das "
                                + "faturas ainda não pagas. Somente leitura.",
                        "{\"type\":\"object\",\"properties\":{" + CLIENTE_ID + "},"
                                + "\"required\":[\"clienteId\"],\"additionalProperties\":false}",
                        LimiteConsultado.class,
                        argumentos -> consultas.consultarLimite(argumentos.texto("clienteId"))),
                new FerramentaDeConsulta(
                        "consultar_fatura",
                        "Consultar fatura",
                        "Mostra uma fatura do cliente: competência, status (ABERTA, FECHADA ou PAGA), fechamento, "
                                + "vencimento, total em centavos e as compras do ciclo. Sem competencia, traz a fatura "
                                + "mais recente já fechada. Somente leitura.",
                        "{\"type\":\"object\",\"properties\":{" + CLIENTE_ID + ","
                                + "\"competencia\":{\"type\":\"string\",\"maxLength\":64,\"pattern\":\"^[0-9]{4}-[0-9]{2}$\","
                                + "\"description\":\"Mês da fatura no formato AAAA-MM, por exemplo 2026-11. "
                                + "Opcional.\"}},"
                                + "\"required\":[\"clienteId\"],\"additionalProperties\":false}",
                        FaturaConsultada.class,
                        argumentos -> consultas.consultarFatura(
                                argumentos.texto("clienteId"), argumentos.texto("competencia"))),
                new FerramentaDeConsulta(
                        "extrato_recente",
                        "Extrato recente",
                        "Lista os lançamentos mais recentes do cliente (compras e pagamentos), do mais novo para o "
                                + "mais antigo, com valores em centavos. Somente leitura.",
                        "{\"type\":\"object\",\"properties\":{" + CLIENTE_ID + ","
                                + "\"quantidade\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":"
                                + ConsultasDeCredito.QUANTIDADE_MAXIMA_DO_EXTRATO + ",\"default\":"
                                + ConsultasDeCredito.QUANTIDADE_PADRAO_DO_EXTRATO + ","
                                + "\"description\":\"Quantos lançamentos trazer, de 1 a "
                                + ConsultasDeCredito.QUANTIDADE_MAXIMA_DO_EXTRATO + ". Padrão "
                                + ConsultasDeCredito.QUANTIDADE_PADRAO_DO_EXTRATO + ".\"}},"
                                + "\"required\":[\"clienteId\"],\"additionalProperties\":false}",
                        ExtratoConsultado.class,
                        argumentos -> consultas.extratoRecente(
                                argumentos.texto("clienteId"), argumentos.inteiro("quantidade"))),
                new FerramentaDeConsulta(
                        "resumo_carteira",
                        "Resumo da carteira",
                        "Consolida a carteira fictícia na data de referência: quantidade de clientes, limite total, "
                                + "utilizado e disponível em centavos, percentual utilizado e faturas por status. "
                                + "Somente leitura.",
                        SEM_ARGUMENTOS,
                        ResumoDaCarteira.class,
                        argumentos -> consultas.resumoCarteira()));
    }
}
