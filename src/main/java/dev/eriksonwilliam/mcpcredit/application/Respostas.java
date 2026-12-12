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
}
