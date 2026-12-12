package dev.eriksonwilliam.mcpcredit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;

class GeradorDeCarteiraTest {

    private static final LocalDate REFERENCIA = LocalDate.of(2026, 11, 30);
    private static final Pattern NOME_SINTETICO = Pattern.compile("Cliente Sintético \\d{3}");
    private static final Pattern PAGAMENTO = Pattern.compile("Pagamento da fatura \\d{4}-\\d{2}");

    private final GeradorDeCarteira gerador = new GeradorDeCarteira();

    @Test
    void mesmaSeedGeraAMesmaCarteira() {
        assertThat(gerador.gerar(42, 20, REFERENCIA)).isEqualTo(gerador.gerar(42, 20, REFERENCIA));
    }

    @Test
    void seedDiferenteGeraCarteiraDiferente() {
        assertThat(gerador.gerar(42, 20, REFERENCIA)).isNotEqualTo(gerador.gerar(43, 20, REFERENCIA));
    }

    @Test
    void geraAQuantidadePedidaComIdsENomesSinteticosEmSequencia() {
        Carteira carteira = gerador.gerar(42, 20, REFERENCIA);

        assertThat(carteira.clientes()).hasSize(20);
        assertThat(carteira.clientes().getFirst().id()).isEqualTo(ClienteId.de("CLI-001"));
        assertThat(carteira.clientes().getLast().id()).isEqualTo(ClienteId.de("CLI-020"));
        assertThat(carteira.clientes()).allSatisfy(cliente -> {
            assertThat(cliente.nome()).matches(NOME_SINTETICO);
            assertThat(cliente.nome()).endsWith(cliente.id().valor().substring(4));
        });
    }

    @Test
    void rejeitaQuantidadeForaDaFaixa() {
        assertThatThrownBy(() -> gerador.gerar(42, 0, REFERENCIA)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> gerador.gerar(42, 1000, REFERENCIA)).isInstanceOf(IllegalArgumentException.class);
        assertThat(gerador.gerar(42, 999, REFERENCIA).clientes()).hasSize(999);
    }

    @Test
    void competenciaAbertaEhAPrimeiraCujoFechamentoNaoPassou() {
        // Vencimento dia 5: o fechamento cai no mês anterior, então em 30/11 a aberta já é janeiro.
        assertThat(GeradorDeCarteira.competenciaAberta(5, REFERENCIA)).isEqualTo(YearMonth.of(2027, 1));
        assertThat(GeradorDeCarteira.competenciaAberta(25, LocalDate.of(2026, 11, 10))).isEqualTo(YearMonth.of(2026, 11));
        // No dia do fechamento a fatura ainda está aberta.
        assertThat(GeradorDeCarteira.competenciaAberta(25, LocalDate.of(2026, 11, 18))).isEqualTo(YearMonth.of(2026, 11));
        assertThat(GeradorDeCarteira.competenciaAberta(25, LocalDate.of(2026, 11, 19))).isEqualTo(YearMonth.of(2026, 12));
    }

    static Stream<Carteira> carteiras() {
        List<LocalDate> referencias = List.of(REFERENCIA, LocalDate.of(2026, 1, 1), LocalDate.of(2024, 2, 29),
                LocalDate.of(2026, 6, 18), LocalDate.of(2026, 12, 31));
        GeradorDeCarteira gerador = new GeradorDeCarteira();
        return LongStream.range(0, 200).boxed()
                .map(seed -> gerador.gerar(seed, 20, referencias.get((int) (seed % referencias.size()))));
    }

    @ParameterizedTest
    @MethodSource("carteiras")
    void invariantesDoCreditoRotativoValemEmQualquerSeed(Carteira carteira) {
        LocalDate referencia = carteira.dataReferencia();
        for (Cliente cliente : carteira.clientes()) {
            List<Fatura> faturas = carteira.faturasDe(cliente.id());
            assertThat(faturas).hasSize(GeradorDeCarteira.FATURAS_POR_CLIENTE);
            assertThat(faturas.getLast().status()).isEqualTo(StatusFatura.ABERTA);
            assertThat(faturas.subList(0, faturas.size() - 1)).noneMatch(f -> f.status() == StatusFatura.ABERTA);

            LocalDate fimDoCicloAnterior = null;
            for (Fatura fatura : faturas) {
                assertThat(fatura.vencimento().getDayOfMonth()).isEqualTo(cliente.diaVencimento());
                assertThat(fatura.vencimento()).isEqualTo(
                        fatura.fechamento().plusDays(GeradorDeCarteira.DIAS_ENTRE_FECHAMENTO_E_VENCIMENTO));
                assertThat(fatura.status()).isEqualTo(statusEsperado(fatura, referencia));
                LocalDate inicio = fimDoCicloAnterior == null ? null : fimDoCicloAnterior.plusDays(1);
                LocalDate fim = fatura.status() == StatusFatura.ABERTA ? referencia : fatura.fechamento();
                assertThat(fatura.compras()).allSatisfy(compra -> {
                    assertThat(compra.data()).isBeforeOrEqualTo(fim);
                    if (inicio != null) {
                        assertThat(compra.data()).isAfterOrEqualTo(inicio);
                    }
                    assertThat(compra.descricao()).isIn(GeradorDeCarteira.ESTABELECIMENTOS);
                    assertThat(compra.valor().valor()).isPositive();
                });
                fimDoCicloAnterior = fatura.fechamento();
            }

            Limite limite = Limite.de(cliente, faturas);
            assertThat(limite.utilizado()).isLessThanOrEqualTo(limite.total());
            assertThat(limite.disponivel()).isEqualTo(limite.total().menos(limite.utilizado()));

            List<Transacao> transacoes = carteira.transacoesDe(cliente.id());
            assertThat(transacoes).isSortedAccordingTo((a, b) -> a.data().compareTo(b.data()));
            List<Transacao> pagamentos = transacoes.stream().filter(t -> t.tipo() == TipoTransacao.PAGAMENTO).toList();
            List<Fatura> pagasComValor = faturas.stream()
                    .filter(f -> f.status() == StatusFatura.PAGA && f.total().valor() > 0).toList();
            assertThat(pagamentos).hasSameSizeAs(pagasComValor);
            assertThat(pagamentos).allSatisfy(p -> assertThat(p.descricao()).matches(PAGAMENTO));
            assertThat(pagamentos.stream().map(Transacao::valor).toList())
                    .containsExactlyElementsOf(pagasComValor.stream().map(Fatura::total).toList());
            assertThat(transacoes.stream().filter(t -> t.tipo() == TipoTransacao.COMPRA).count())
                    .isEqualTo(faturas.stream().mapToLong(f -> f.compras().size()).sum());
        }
    }

    private static StatusFatura statusEsperado(Fatura fatura, LocalDate referencia) {
        if (!fatura.fechamento().isBefore(referencia)) {
            return StatusFatura.ABERTA;
        }
        return fatura.vencimento().isAfter(referencia) ? StatusFatura.FECHADA : StatusFatura.PAGA;
    }

    @Test
    void massaPadraoTemFaturasSemCompraECobreOsTresStatus() {
        // Garante que a massa usada nos exemplos exercita todos os casos que o agente pode ver.
        List<Fatura> todas = gerador.gerar(42, 20, REFERENCIA).faturas().values().stream()
                .flatMap(List::stream).toList();

        assertThat(todas).extracting(Fatura::status).contains(StatusFatura.values());
        assertThat(todas).anyMatch(f -> f.compras().isEmpty());
    }
}
