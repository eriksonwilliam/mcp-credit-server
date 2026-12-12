package dev.eriksonwilliam.mcpcredit.application;

import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.ClienteId;
import dev.eriksonwilliam.mcpcredit.domain.Fatura;
import dev.eriksonwilliam.mcpcredit.domain.StatusFatura;
import dev.eriksonwilliam.mcpcredit.domain.TipoTransacao;
import dev.eriksonwilliam.mcpcredit.domain.Transacao;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Carteira montada à mão, com valores fáceis de conferir de cabeça.
 * CLI-001 tem as três situações de fatura; CLI-002 só tem a fatura aberta.
 */
final class CarteiraFake implements CarteiraConsulta {

    static final LocalDate REFERENCIA = LocalDate.of(2026, 11, 30);
    static final ClienteId COMPLETO = ClienteId.de("CLI-001");
    static final ClienteId SO_ABERTA = ClienteId.de("CLI-002");

    private final List<Cliente> clientes = List.of(
            new Cliente(COMPLETO, "Cliente Sintético 001", Centavos.de(100_000), 10),
            new Cliente(SO_ABERTA, "Cliente Sintético 002", Centavos.de(50_000), 5));

    private final Map<ClienteId, List<Fatura>> faturas = Map.of(
            COMPLETO, List.of(
                    fatura(2026, 10, StatusFatura.PAGA, 2_000),
                    fatura(2026, 11, StatusFatura.FECHADA, 3_000, 1_500),
                    fatura(2026, 12, StatusFatura.ABERTA, 500)),
            SO_ABERTA, List.of(fatura(2026, 12, StatusFatura.ABERTA)));

    /** Doze compras em dias consecutivos: a mais recente é a do dia 12. */
    private final List<Transacao> transacoesDoCompleto = IntStream.rangeClosed(1, 12)
            .mapToObj(dia -> new Transacao(LocalDate.of(2026, 11, dia), "Loja de Teste",
                    Centavos.de(dia * 100L), TipoTransacao.COMPRA))
            .toList();

    @Override
    public LocalDate dataReferencia() {
        return REFERENCIA;
    }

    @Override
    public List<Cliente> clientes() {
        return clientes;
    }

    @Override
    public Optional<Cliente> cliente(ClienteId id) {
        return clientes.stream().filter(cliente -> cliente.id().equals(id)).findFirst();
    }

    @Override
    public List<Fatura> faturas(ClienteId id) {
        return faturas.get(id);
    }

    @Override
    public List<Transacao> transacoes(ClienteId id) {
        return id.equals(COMPLETO) ? transacoesDoCompleto : List.of();
    }

    private static Fatura fatura(int ano, int mes, StatusFatura status, long... compras) {
        LocalDate fechamento = LocalDate.of(ano, mes, 3);
        List<Transacao> lancamentos = java.util.Arrays.stream(compras)
                .mapToObj(valor -> new Transacao(fechamento.minusDays(1), "Mercado Fictício",
                        Centavos.de(valor), TipoTransacao.COMPRA))
                .toList();
        return new Fatura(YearMonth.of(ano, mes), fechamento, fechamento.plusDays(7), status, lancamentos);
    }
}
