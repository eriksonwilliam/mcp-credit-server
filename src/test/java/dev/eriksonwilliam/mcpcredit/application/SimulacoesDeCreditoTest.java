package dev.eriksonwilliam.mcpcredit.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.eriksonwilliam.mcpcredit.application.Respostas.CompraParceladaSimulada;
import dev.eriksonwilliam.mcpcredit.application.Respostas.PagamentoSimulado;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ParcelaSimulada;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CLI-001 da {@link CarteiraFake}: limite 100.000, fatura fechada de 4.500, aberta de 500, disponível 95.000. */
class SimulacoesDeCreditoTest {

    private final SimulacoesDeCredito simulacoes = new SimulacoesDeCredito(new CarteiraFake());

    @Test
    void compraSemTaxaUsaOPadraoDeZeroEDeclaraAsPremissas() {
        CompraParceladaSimulada compra = simulacoes.simularCompraParcelada("CLI-001", 120_000, 3, null);

        assertThat(compra.natureza()).isEqualTo("SIMULACAO");
        assertThat(compra.aviso()).contains("Não é oferta", "aprovação de crédito", "nada foi registrado");
        assertThat(compra.cronograma()).containsExactly(
                new ParcelaSimulada(1, "2026-12", "2026-12-10", 40_000),
                new ParcelaSimulada(2, "2027-01", "2027-01-10", 40_000),
                new ParcelaSimulada(3, "2027-02", "2027-02-10", 40_000));
        assertThat(compra.totalCentavos()).isEqualTo(120_000);
        assertThat(compra.jurosCentavos()).isZero();
        assertThat(compra.premissas().ficticias()).isTrue();
        assertThat(compra.premissas().taxaPadrao()).isTrue();
        assertThat(compra.premissas().taxaMensalPontosBase()).isZero();
        assertThat(compra.premissas().prazoMeses()).isEqualTo(3);
        assertThat(compra.premissas().arredondamento()).contains("HALF_UP");
        assertThat(compra.premissas().regras()).isNotEmpty();
    }

    @Test
    void compraComTaxaInformadaNaoEhMarcadaComoPadrao() {
        CompraParceladaSimulada compra = simulacoes.simularCompraParcelada("CLI-001", 10_000, 1, 199);

        assertThat(compra.totalCentavos()).isEqualTo(10_199);
        assertThat(compra.jurosCentavos()).isEqualTo(199);
        assertThat(compra.premissas().taxaPadrao()).isFalse();
        assertThat(compra.premissas().taxaMensalPercentual()).isEqualByComparingTo(new BigDecimal("1.99"));
        assertThat(simulacoes.simularCompraParcelada("CLI-001", 10_000, 1, 0).premissas().taxaPadrao()).isFalse();
    }

    @Test
    void compraNoLimiteExatoEAcimaDoLimite() {
        CompraParceladaSimulada exata = simulacoes.simularCompraParcelada("CLI-001", 95_000, 1, null);
        CompraParceladaSimulada acima = simulacoes.simularCompraParcelada("CLI-001", 95_001, 1, null);

        assertThat(exata.cabeNoLimite()).isTrue();
        assertThat(exata.disponivelDepoisCentavos()).isZero();
        assertThat(acima.cabeNoLimite()).isFalse();
        assertThat(acima.disponivelDepoisCentavos()).isEqualTo(95_000);
        assertThat(acima.excedenteCentavos()).isEqualTo(1);
    }

    @Test
    void camposObrigatoriosDaCompra() {
        assertThatThrownBy(() -> simulacoes.simularCompraParcelada("CLI-001", null, 3, null))
                .isInstanceOf(ValidacaoException.class).hasMessage("valorCentavos é obrigatório.");
        assertThatThrownBy(() -> simulacoes.simularCompraParcelada("CLI-001", 100, null, null))
                .isInstanceOf(ValidacaoException.class).hasMessage("parcelas é obrigatório.");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 10_000_001})
    void valorDaCompraForaDaFaixa(int valor) {
        assertThatThrownBy(() -> simulacoes.simularCompraParcelada("CLI-001", valor, 1, null))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("valorCentavos deve estar entre 1 e 10000000.");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 25})
    void parcelasForaDaFaixa(int parcelas) {
        assertThatThrownBy(() -> simulacoes.simularCompraParcelada("CLI-001", 100, parcelas, null))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("parcelas deve estar entre 1 e 24.");
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 1_501})
    void taxaForaDaFaixa(int taxa) {
        assertThatThrownBy(() -> simulacoes.simularCompraParcelada("CLI-001", 100, 1, taxa))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("taxaMensalPontosBase deve estar entre 0 e 1500.");
        assertThatThrownBy(() -> simulacoes.simularPagamento("CLI-001", 100, taxa))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("taxaRotativoMensalPontosBase deve estar entre 0 e 1500.");
    }

    @Test
    void faixasNosExtremosSaoAceitas() {
        assertThat(simulacoes.simularCompraParcelada("CLI-001", 10_000_000, 24, 1_500).parcelas()).isEqualTo(24);
        assertThat(simulacoes.simularCompraParcelada("CLI-001", 1, 1, 0).totalCentavos()).isEqualTo(1);
    }

    @Test
    void pagamentoSemTaxaUsaORotativoPadraoDe999PontosBase() {
        PagamentoSimulado pagamento = simulacoes.simularPagamento("CLI-001", 1_000, null);

        assertThat(pagamento.natureza()).isEqualTo("SIMULACAO");
        assertThat(pagamento.aviso()).isEqualTo(SimulacoesDeCredito.AVISO);
        assertThat(pagamento.competencia()).isEqualTo("2026-11");
        assertThat(pagamento.vencimento()).isEqualTo("2026-11-10");
        assertThat(pagamento.totalFaturaCentavos()).isEqualTo(4_500);
        assertThat(pagamento.quitada()).isFalse();
        assertThat(pagamento.saldoRotativoCentavos()).isEqualTo(3_500);
        assertThat(pagamento.jurosRotativoCentavos()).isEqualTo(350);
        assertThat(pagamento.saldoProximaFaturaCentavos()).isEqualTo(3_850);
        assertThat(pagamento.disponivelAntesCentavos()).isEqualTo(95_000);
        assertThat(pagamento.disponivelDepoisCentavos()).isEqualTo(96_000);
        assertThat(pagamento.premissas().taxaMensalPontosBase()).isEqualTo(999);
        assertThat(pagamento.premissas().taxaPadrao()).isTrue();
        assertThat(pagamento.premissas().prazoMeses()).isEqualTo(1);
    }

    @Test
    void pagamentoIntegralQuita() {
        PagamentoSimulado pagamento = simulacoes.simularPagamento("CLI-001", 4_500, 999);

        assertThat(pagamento.quitada()).isTrue();
        assertThat(pagamento.saldoProximaFaturaCentavos()).isZero();
        assertThat(pagamento.premissas().taxaPadrao()).isFalse();
    }

    @Test
    void errosDoPagamento() {
        assertThatThrownBy(() -> simulacoes.simularPagamento("CLI-001", null, null))
                .isInstanceOf(ValidacaoException.class).hasMessage("valorPagamentoCentavos é obrigatório.");
        assertThatThrownBy(() -> simulacoes.simularPagamento("CLI-001", 0, null))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("valorPagamentoCentavos deve estar entre 1 e 10000000.");
        assertThatThrownBy(() -> simulacoes.simularPagamento("CLI-001", 4_501, null))
                .isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> simulacoes.simularPagamento("CLI-002", 1, null))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("Não há fatura fechada a pagar para o cliente CLI-002.");
    }

    @Test
    void clienteInexistenteOuMalFormadoNasSimulacoes() {
        assertThatThrownBy(() -> simulacoes.simularCompraParcelada("CLI-999", 1, 1, null))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("Cliente CLI-999 não encontrado. Use listar_clientes para ver os clientes disponíveis.");
        assertThatThrownBy(() -> simulacoes.simularPagamento("x", 1, null)).isInstanceOf(ValidacaoException.class);
    }
}
