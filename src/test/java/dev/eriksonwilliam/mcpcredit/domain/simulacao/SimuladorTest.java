package dev.eriksonwilliam.mcpcredit.domain.simulacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.ClienteId;
import dev.eriksonwilliam.mcpcredit.domain.Fatura;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import dev.eriksonwilliam.mcpcredit.domain.StatusFatura;
import dev.eriksonwilliam.mcpcredit.domain.TipoTransacao;
import dev.eriksonwilliam.mcpcredit.domain.Transacao;
import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Casos conferidos à mão; os números estão no próprio teste para quem revisar. */
class SimuladorTest {

    private static final TaxaMensal SEM_JUROS = new TaxaMensal(0);

    // Limite 100.000; fatura fechada de 4.500 e aberta de 500: disponível 95.000.
    private final Cliente cliente = new Cliente(ClienteId.numero(1), "Cliente Sintético 001", Centavos.de(100_000), 10);
    private final List<Fatura> faturas = List.of(
            fatura(2026, 10, StatusFatura.PAGA, 2_000),
            fatura(2026, 11, StatusFatura.FECHADA, 4_500),
            fatura(2026, 12, StatusFatura.ABERTA, 500));

    @Test
    void taxaEmPontosBaseViraFracaoEPercentualExatos() {
        TaxaMensal taxa = new TaxaMensal(999);

        assertThat(taxa.fracao()).isEqualByComparingTo(new BigDecimal("0.0999"));
        assertThat(taxa.percentual()).isEqualByComparingTo(new BigDecimal("9.99"));
        assertThat(taxa.ehZero()).isFalse();
        assertThat(SEM_JUROS.ehZero()).isTrue();
        assertThatThrownBy(() -> new TaxaMensal(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void semJurosDivideIgualmenteComORestoNaUltimaParcela() {
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(cliente, faturas, Centavos.de(100), 3, SEM_JUROS);

        assertThat(simulacao.cronograma()).extracting(parcela -> parcela.valor().valor()).containsExactly(33L, 33L, 34L);
        assertThat(simulacao.total()).isEqualTo(Centavos.de(100));
        assertThat(simulacao.juros()).isEqualTo(Centavos.ZERO);
    }

    @Test
    void semJurosUmCentavoEm24ParcelasEhRecusadoPorqueNaoCabeOPiso() {
        // 24 parcelas de no mínimo 1 centavo somam 24: com total igual ao valor, 1 centavo não fecha a conta.
        assertThatThrownBy(() -> Simulador.compraParcelada(cliente, faturas, Centavos.de(1), 24, SEM_JUROS))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("Sem juros, cada parcela vale no mínimo 1 centavo: em 24 parcelas, "
                        + "o valor deve ser de pelo menos 24 centavos.");
        assertThatThrownBy(() -> Simulador.compraParcelada(cliente, faturas, Centavos.de(23), 24, SEM_JUROS))
                .isInstanceOf(ValidacaoException.class);
    }

    @Test
    void semJurosNoPisoExatoDaUmCentavoPorParcela() {
        // 24 centavos em 24x: 24 parcelas de 1. 25 centavos: 23 de 1 e a última de 2.
        SimulacaoDeCompra noPiso = Simulador.compraParcelada(cliente, faturas, Centavos.de(24), 24, SEM_JUROS);
        SimulacaoDeCompra umAcima = Simulador.compraParcelada(cliente, faturas, Centavos.de(25), 24, SEM_JUROS);

        assertThat(noPiso.cronograma()).hasSize(24)
                .allSatisfy(parcela -> assertThat(parcela.valor()).isEqualTo(Centavos.de(1)));
        assertThat(noPiso.total()).isEqualTo(Centavos.de(24));
        assertThat(umAcima.cronograma().subList(0, 23))
                .allSatisfy(parcela -> assertThat(parcela.valor()).isEqualTo(Centavos.de(1)));
        assertThat(umAcima.cronograma().getLast().valor()).isEqualTo(Centavos.de(2));
        assertThat(umAcima.total()).isEqualTo(Centavos.de(25));
        assertThat(umAcima.juros()).isEqualTo(Centavos.ZERO);
    }

    @Test
    void semJurosValoresPequenosTemPisoDeUmCentavoETotalIgualAoValor() {
        // Varredura exaustiva e determinística: valores de 1 a 300 centavos em todos os prazos.
        for (int parcelas = 1; parcelas <= 24; parcelas++) {
            for (long valor = 1; valor <= 300; valor++) {
                long valorDaCompra = valor;
                int prazo = parcelas;
                if (valor < parcelas) {
                    assertThatThrownBy(() -> Simulador.compraParcelada(
                            cliente, faturas, Centavos.de(valorDaCompra), prazo, SEM_JUROS))
                            .isInstanceOf(ValidacaoException.class);
                    continue;
                }
                SimulacaoDeCompra simulacao = Simulador.compraParcelada(
                        cliente, faturas, Centavos.de(valor), parcelas, SEM_JUROS);
                List<Parcela> cronograma = simulacao.cronograma();
                Centavos primeira = cronograma.getFirst().valor();

                assertThat(cronograma).hasSize(parcelas)
                        .allSatisfy(parcela -> assertThat(parcela.valor().valor()).isPositive());
                assertThat(cronograma.subList(0, parcelas - 1))
                        .allSatisfy(parcela -> assertThat(parcela.valor()).isEqualTo(primeira));
                assertThat(cronograma.getLast().valor()).isGreaterThanOrEqualTo(primeira);
                assertThat(simulacao.total()).isEqualTo(Centavos.de(valor));
            }
        }
    }

    @Test
    void cronogramaComecaNaFaturaAbertaENoDiaDeVencimentoDoCliente() {
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(cliente, faturas, Centavos.de(300), 3, SEM_JUROS);

        assertThat(simulacao.cronograma()).extracting(Parcela::numero).containsExactly(1, 2, 3);
        assertThat(simulacao.cronograma()).extracting(Parcela::competencia)
                .containsExactly(YearMonth.of(2026, 12), YearMonth.of(2027, 1), YearMonth.of(2027, 2));
        assertThat(simulacao.cronograma()).extracting(Parcela::vencimento).containsExactly(
                LocalDate.of(2026, 12, 10), LocalDate.of(2027, 1, 10), LocalDate.of(2027, 2, 10));
        assertThatThrownBy(() -> simulacao.cronograma().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void comJurosUsaTabelaPriceArredondandoAParcela() {
        // 100.000 em 3x a 10% a.m.: 100000 · 0,1 · 1,331 / 0,331 = 40.211,48 → 40.211.
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(
                cliente, faturas, Centavos.de(100_000), 3, new TaxaMensal(1_000));

        assertThat(simulacao.cronograma()).extracting(parcela -> parcela.valor().valor())
                .containsExactly(40_211L, 40_211L, 40_211L);
        assertThat(simulacao.total()).isEqualTo(Centavos.de(120_633));
        assertThat(simulacao.juros()).isEqualTo(Centavos.de(20_633));
    }

    @Test
    void valorMinimoNoPrazoETaxaMaximosTemPisoDeUmCentavoPorParcela() {
        // 1 centavo em 24x a 15%: Price dá 0,155 → 0. Com o piso, 24 parcelas de 1.
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(
                cliente, faturas, Centavos.de(1), 24, new TaxaMensal(1_500));

        assertThat(simulacao.cronograma()).hasSize(24)
                .allSatisfy(parcela -> assertThat(parcela.valor()).isEqualTo(Centavos.de(1)));
        assertThat(simulacao.total()).isEqualTo(Centavos.de(24));
        assertThat(simulacao.juros()).isEqualTo(Centavos.de(23));
    }

    @Test
    void valorPequenoComTaxaMinimaTemPisoDeUmCentavoPorParcela() {
        // 10 centavos em 24x a 1 ponto-base: Price dá 0,417 → 0. Com o piso, 24 parcelas de 1.
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(
                cliente, faturas, Centavos.de(10), 24, new TaxaMensal(1));

        assertThat(simulacao.cronograma())
                .allSatisfy(parcela -> assertThat(parcela.valor()).isEqualTo(Centavos.de(1)));
        assertThat(simulacao.total()).isEqualTo(Centavos.de(24));
        assertThat(simulacao.juros()).isEqualTo(Centavos.de(14));
    }

    @Test
    void arredondamentoParaBaixoEhCompensadoNaUltimaParcela() {
        // 100 centavos em 3x a 1 ponto-base: Price dá 33,34 → 33, e 3 × 33 = 99 ficaria abaixo
        // do valor. A última parcela recebe a diferença: 33 + 33 + 34 = 100.
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(
                cliente, faturas, Centavos.de(100), 3, new TaxaMensal(1));

        assertThat(simulacao.cronograma()).extracting(parcela -> parcela.valor().valor()).containsExactly(33L, 33L, 34L);
        assertThat(simulacao.total()).isEqualTo(Centavos.de(100));
        assertThat(simulacao.juros()).isEqualTo(Centavos.ZERO);
    }

    @Test
    void valoresPequenosNuncaGeramParcelaZeroNemTotalAbaixoDoValor() {
        // Varredura exaustiva e determinística da borda: valores de 1 a 300 centavos,
        // todos os prazos e taxas mínima, intermediária e máxima.
        for (int pontosBase : new int[] {1, 50, 1_500}) {
            for (int parcelas = 1; parcelas <= 24; parcelas++) {
                for (long valor = 1; valor <= 300; valor++) {
                    SimulacaoDeCompra simulacao = Simulador.compraParcelada(
                            cliente, faturas, Centavos.de(valor), parcelas, new TaxaMensal(pontosBase));
                    List<Parcela> cronograma = simulacao.cronograma();
                    Centavos primeira = cronograma.getFirst().valor();

                    assertThat(cronograma).hasSize(parcelas)
                            .allSatisfy(parcela -> assertThat(parcela.valor().valor()).isPositive());
                    assertThat(cronograma.subList(0, parcelas - 1))
                            .allSatisfy(parcela -> assertThat(parcela.valor()).isEqualTo(primeira));
                    assertThat(cronograma.getLast().valor()).isGreaterThanOrEqualTo(primeira);
                    assertThat(simulacao.total()).isGreaterThanOrEqualTo(Centavos.de(valor));
                }
            }
        }
    }

    @Test
    void parcelaUnicaComJurosCobraUmMesDeJuros() {
        // Price com n = 1: PV · (1 + i). 10.000 a 1,99% → 10.199.
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(
                cliente, faturas, Centavos.de(10_000), 1, new TaxaMensal(199));

        assertThat(simulacao.total()).isEqualTo(Centavos.de(10_199));
    }

    @Test
    void compraNoLimiteExatoZeraODisponivel() {
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(cliente, faturas, Centavos.de(95_000), 1, SEM_JUROS);

        assertThat(simulacao.disponivelAntes()).isEqualTo(Centavos.de(95_000));
        assertThat(simulacao.cabeNoLimite()).isTrue();
        assertThat(simulacao.disponivelDepois()).isEqualTo(Centavos.ZERO);
        assertThat(simulacao.excedente()).isEqualTo(Centavos.ZERO);
    }

    @Test
    void compraAcimaDoLimiteInformaOExcedenteENaoMexeNoDisponivel() {
        SimulacaoDeCompra simulacao = Simulador.compraParcelada(cliente, faturas, Centavos.de(95_001), 2, SEM_JUROS);

        assertThat(simulacao.cabeNoLimite()).isFalse();
        assertThat(simulacao.disponivelDepois()).isEqualTo(Centavos.de(95_000));
        assertThat(simulacao.excedente()).isEqualTo(Centavos.de(1));
    }

    @Test
    void compraRejeitaValorZeroEParcelasZeroEExigeFaturaAberta() {
        assertThatThrownBy(() -> Simulador.compraParcelada(cliente, faturas, Centavos.ZERO, 1, SEM_JUROS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Simulador.compraParcelada(cliente, faturas, Centavos.de(1), 0, SEM_JUROS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Simulador.compraParcelada(cliente, faturas.subList(0, 2), Centavos.de(1), 1, SEM_JUROS))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("Não há fatura aberta para receber a compra no cliente CLI-001.");
    }

    @Test
    void pagamentoIntegralQuitaSemJurosELiberaOLimite() {
        SimulacaoDePagamento simulacao = Simulador.pagamento(cliente, faturas, Centavos.de(4_500), new TaxaMensal(999));

        assertThat(simulacao.fatura().competencia()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(simulacao.quitada()).isTrue();
        assertThat(simulacao.saldoRotativo()).isEqualTo(Centavos.ZERO);
        assertThat(simulacao.jurosRotativo()).isEqualTo(Centavos.ZERO);
        assertThat(simulacao.saldoProximaFatura()).isEqualTo(Centavos.ZERO);
        assertThat(simulacao.disponivelAntes()).isEqualTo(Centavos.de(95_000));
        assertThat(simulacao.disponivelDepois()).isEqualTo(Centavos.de(99_500));
    }

    @Test
    void pagamentoParcialLevaOSaldoAoRotativoComJurosDeUmCiclo() {
        // Saldo 4.500 − 1.000 = 3.500; juros 3.500 · 9,99% = 349,65 → 350; próxima fatura 3.850.
        SimulacaoDePagamento simulacao = Simulador.pagamento(cliente, faturas, Centavos.de(1_000), new TaxaMensal(999));

        assertThat(simulacao.quitada()).isFalse();
        assertThat(simulacao.saldoRotativo()).isEqualTo(Centavos.de(3_500));
        assertThat(simulacao.jurosRotativo()).isEqualTo(Centavos.de(350));
        assertThat(simulacao.saldoProximaFatura()).isEqualTo(Centavos.de(3_850));
        assertThat(simulacao.disponivelDepois()).isEqualTo(Centavos.de(96_000));
    }

    @Test
    void meioCentavoDeJurosArredondaParaCima() {
        // Saldo 5.000 a 1 ponto-base: 0,5 centavo → 1 (HALF_UP; HALF_EVEN daria 0).
        List<Fatura> comFechadaDe5001 = List.of(fatura(2026, 11, StatusFatura.FECHADA, 5_001));

        SimulacaoDePagamento simulacao = Simulador.pagamento(cliente, comFechadaDe5001, Centavos.de(1), new TaxaMensal(1));

        assertThat(simulacao.saldoRotativo()).isEqualTo(Centavos.de(5_000));
        assertThat(simulacao.jurosRotativo()).isEqualTo(Centavos.de(1));
    }

    @Test
    void faturaFechadaSemComprasNaoTemOQuePagar() {
        List<Fatura> fechadaZerada = List.of(fatura(2026, 11, StatusFatura.FECHADA));

        assertThatThrownBy(() -> Simulador.pagamento(cliente, fechadaZerada, Centavos.de(1), SEM_JUROS))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("A fatura fechada do cliente CLI-001 não tem valor a pagar.");
    }

    @Test
    void pagamentoUsaAFechadaMaisRecenteQuandoHaMaisDeUma() {
        List<Fatura> duasFechadas = List.of(
                fatura(2026, 10, StatusFatura.FECHADA, 100),
                fatura(2026, 11, StatusFatura.FECHADA, 200));

        assertThat(Simulador.pagamento(cliente, duasFechadas, Centavos.de(1), SEM_JUROS).fatura().competencia())
                .isEqualTo(YearMonth.of(2026, 11));
    }

    @Test
    void pagamentoRejeitaZeroValorAcimaDoTotalEClienteSemFaturaFechada() {
        TaxaMensal taxa = new TaxaMensal(999);
        assertThatThrownBy(() -> Simulador.pagamento(cliente, faturas, Centavos.ZERO, taxa))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Simulador.pagamento(cliente, faturas, Centavos.de(4_501), taxa))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("O valor do pagamento não pode ser maior que o total da fatura fechada.");
        assertThatThrownBy(() -> Simulador.pagamento(cliente, List.of(faturas.getLast()), Centavos.de(1), taxa))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("Não há fatura fechada a pagar para o cliente CLI-001.");
    }

    @Test
    void simularNaoAlteraAsFaturasRecebidas() {
        List<Fatura> antes = List.copyOf(faturas);

        Simulador.compraParcelada(cliente, faturas, Centavos.de(50_000), 12, new TaxaMensal(500));
        Simulador.pagamento(cliente, faturas, Centavos.de(1_000), new TaxaMensal(999));

        assertThat(faturas).isEqualTo(antes);
    }

    static Fatura fatura(int ano, int mes, StatusFatura status, long... compras) {
        LocalDate fechamento = LocalDate.of(ano, mes, 3);
        List<Transacao> lancamentos = java.util.Arrays.stream(compras)
                .mapToObj(valor -> new Transacao(fechamento.minusDays(1), "Mercado Fictício",
                        Centavos.de(valor), TipoTransacao.COMPRA))
                .toList();
        return new Fatura(YearMonth.of(ano, mes), fechamento, fechamento.plusDays(7), status, lancamentos);
    }
}
