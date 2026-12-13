package dev.eriksonwilliam.mcpcredit.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.eriksonwilliam.mcpcredit.application.Respostas.ClienteResumido;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ExtratoConsultado;
import dev.eriksonwilliam.mcpcredit.application.Respostas.FaturaConsultada;
import dev.eriksonwilliam.mcpcredit.application.Respostas.FaturaResumida;
import dev.eriksonwilliam.mcpcredit.application.Respostas.LimiteConsultado;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ResumoDaCarteira;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ResumoDoCliente;
import dev.eriksonwilliam.mcpcredit.application.Respostas.TransacaoConsultada;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConsultasDeCreditoTest {

    private final ConsultasDeCredito consultas = new ConsultasDeCredito(new CarteiraFake());

    @Test
    void listaTodosOsClientesResumidos() {
        var listados = consultas.listarClientes();

        assertThat(listados.quantidade()).isEqualTo(2);
        assertThat(listados.clientes()).containsExactly(
                new ClienteResumido("CLI-001", "Cliente Sintético 001", 100_000, 10),
                new ClienteResumido("CLI-002", "Cliente Sintético 002", 50_000, 5));
    }

    @Test
    void limiteSomaFaturasAbertaEFechada() {
        assertThat(consultas.consultarLimite("CLI-001")).isEqualTo(
                new LimiteConsultado("CLI-001", "2026-11-30", 100_000, 5_000, 95_000, new BigDecimal("5.00")));
    }

    @Test
    void resumoDoClienteJuntaLimiteEFaturasEMarcaComoFicticio() {
        assertThat(consultas.resumoDoCliente("CLI-001")).isEqualTo(new ResumoDoCliente(
                "CLI-001", "Cliente Sintético 001", true, "2026-11-30", 100_000, 5_000, 95_000,
                new BigDecimal("5.00"), 10, List.of(
                        new FaturaResumida("2026-10", "PAGA", "2026-10-03", "2026-10-10", 2_000),
                        new FaturaResumida("2026-11", "FECHADA", "2026-11-03", "2026-11-10", 4_500),
                        new FaturaResumida("2026-12", "ABERTA", "2026-12-03", "2026-12-10", 500))));
        assertThatThrownBy(() -> consultas.resumoDoCliente("CLI-999")).isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> consultas.resumoDoCliente("abc")).isInstanceOf(ValidacaoException.class);
    }

    @Test
    void clienteInexistenteEcoaSoOIdInformado() {
        assertThatThrownBy(() -> consultas.consultarLimite("CLI-999"))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("Cliente CLI-999 não encontrado. Use listar_clientes para ver os clientes disponíveis.");
    }

    @Test
    void clienteIdMalFormadoEhErroDeValidacao() {
        assertThatThrownBy(() -> consultas.extratoRecente("1 OR 1=1", null)).isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> consultas.consultarFatura(null, null)).isInstanceOf(ValidacaoException.class);
    }

    @Test
    void semCompetenciaTrazAFaturaMaisRecenteJaFechada() {
        FaturaConsultada fatura = consultas.consultarFatura("CLI-001", null);

        assertThat(fatura.competencia()).isEqualTo("2026-11");
        assertThat(fatura.status()).isEqualTo("FECHADA");
        assertThat(fatura.fechamento()).isEqualTo("2026-11-03");
        assertThat(fatura.vencimento()).isEqualTo("2026-11-10");
        assertThat(fatura.totalCentavos()).isEqualTo(4_500);
        assertThat(fatura.compras()).extracting(TransacaoConsultada::valorCentavos).containsExactly(3_000L, 1_500L);
    }

    @Test
    void comCompetenciaTrazAFaturaDaquelaCompetencia() {
        FaturaConsultada fatura = consultas.consultarFatura("CLI-001", "2026-12");

        assertThat(fatura.status()).isEqualTo("ABERTA");
        assertThat(fatura.totalCentavos()).isEqualTo(500);
    }

    @Test
    void competenciaSemFaturaNaoRevelaQuaisExistem() {
        assertThatThrownBy(() -> consultas.consultarFatura("CLI-001", "2020-01"))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("Não há fatura para a competência informada no cliente CLI-001.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-13", "2026-00", "2026-1", "nov/2026", ""})
    void competenciaInvalidaEhErroDeValidacao(String competencia) {
        assertThatThrownBy(() -> consultas.consultarFatura("CLI-001", competencia))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("competencia deve seguir o formato AAAA-MM, por exemplo 2026-11.")
                .hasNoCause();
    }

    @Test
    void clienteSemFaturaFechadaRecebeMensagemClara() {
        assertThatThrownBy(() -> consultas.consultarFatura("CLI-002", null))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("Ainda não há fatura fechada para o cliente CLI-002.");
    }

    @Test
    void extratoPadraoTrazOsDezMaisRecentesDoMaisNovoParaOMaisAntigo() {
        ExtratoConsultado extrato = consultas.extratoRecente("CLI-001", null);

        assertThat(extrato.quantidade()).isEqualTo(ConsultasDeCredito.QUANTIDADE_PADRAO_DO_EXTRATO);
        assertThat(extrato.transacoes().getFirst().data()).isEqualTo("2026-11-12");
        assertThat(extrato.transacoes().getLast().data()).isEqualTo("2026-11-03");
        assertThat(extrato.transacoes().getFirst().tipo()).isEqualTo("COMPRA");
    }

    @Test
    void extratoRespeitaQuantidadeEDevolveMenosQuandoNaoHaMais() {
        assertThat(consultas.extratoRecente("CLI-001", 3).transacoes()).hasSize(3);
        assertThat(consultas.extratoRecente("CLI-001", 50).quantidade()).isEqualTo(12);
        assertThat(consultas.extratoRecente("CLI-002", 1).transacoes()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 51})
    void quantidadeForaDaFaixaEhErroDeValidacao(int quantidade) {
        assertThatThrownBy(() -> consultas.extratoRecente("CLI-001", quantidade))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("quantidade deve estar entre 1 e 50.");
    }

    @Test
    void resumoConsolidaLimitesEContaFaturasPorStatus() {
        assertThat(consultas.resumoCarteira()).isEqualTo(new ResumoDaCarteira(
                "2026-11-30", 2, 150_000, 5_000, 145_000, new BigDecimal("3.33"), 2, 1, 1));
    }
}
