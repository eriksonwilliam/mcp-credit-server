package dev.eriksonwilliam.mcpcredit.application;

import java.math.BigDecimal;
import java.util.List;

/**
 * Respostas dos casos de uso, no formato que sai para o chamador. Valores
 * monetários em centavos (inteiro); datas em ISO-8601.
 */
public final class Respostas {

    private Respostas() {
    }

    public record ClienteResumido(String clienteId, String nome, long limiteTotalCentavos, int diaVencimento) {
    }

    public record ClientesListados(int quantidade, List<ClienteResumido> clientes) {
    }

    public record LimiteConsultado(
            String clienteId,
            String dataReferencia,
            long limiteTotalCentavos,
            long utilizadoCentavos,
            long disponivelCentavos,
            BigDecimal utilizacaoPercentual) {
    }

    public record TransacaoConsultada(String data, String tipo, String descricao, long valorCentavos) {
    }

    public record FaturaConsultada(
            String clienteId,
            String competencia,
            String status,
            String fechamento,
            String vencimento,
            long totalCentavos,
            List<TransacaoConsultada> compras) {
    }

    public record ExtratoConsultado(String clienteId, int quantidade, List<TransacaoConsultada> transacoes) {
    }

    public record ResumoDaCarteira(
            String dataReferencia,
            int quantidadeClientes,
            long limiteTotalCentavos,
            long utilizadoCentavos,
            long disponivelCentavos,
            BigDecimal utilizacaoPercentual,
            int faturasAbertas,
            int faturasFechadas,
            int faturasPagas) {
    }

    public record FaturaResumida(
            String competencia, String status, String fechamento, String vencimento, long totalCentavos) {
    }

    /** Contexto de um cliente num só documento: limite e faturas, marcado como fictício. */
    public record ResumoDoCliente(
            String clienteId,
            String nome,
            boolean ficticio,
            String dataReferencia,
            long limiteTotalCentavos,
            long utilizadoCentavos,
            long disponivelCentavos,
            BigDecimal utilizacaoPercentual,
            int diaVencimento,
            List<FaturaResumida> faturas) {
    }

    /**
     * Premissas de uma simulação, sempre devolvidas junto com o resultado para
     * que quem lê saiba exatamente o que foi assumido.
     */
    public record PremissasDaSimulacao(
            boolean ficticias,
            int taxaMensalPontosBase,
            BigDecimal taxaMensalPercentual,
            boolean taxaPadrao,
            int prazoMeses,
            String arredondamento,
            List<String> regras) {
    }

    public record ParcelaSimulada(int numero, String competencia, String vencimento, long valorCentavos) {
    }

    public record CompraParceladaSimulada(
            String natureza,
            String aviso,
            String clienteId,
            long valorCentavos,
            int parcelas,
            List<ParcelaSimulada> cronograma,
            long totalCentavos,
            long jurosCentavos,
            long disponivelAntesCentavos,
            boolean cabeNoLimite,
            long disponivelDepoisCentavos,
            long excedenteCentavos,
            PremissasDaSimulacao premissas) {
    }

    public record PagamentoSimulado(
            String natureza,
            String aviso,
            String clienteId,
            String competencia,
            String vencimento,
            long totalFaturaCentavos,
            long valorPagamentoCentavos,
            boolean quitada,
            long saldoRotativoCentavos,
            long jurosRotativoCentavos,
            long saldoProximaFaturaCentavos,
            long disponivelAntesCentavos,
            long disponivelDepoisCentavos,
            PremissasDaSimulacao premissas) {
    }
}
