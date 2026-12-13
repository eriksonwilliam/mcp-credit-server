package dev.eriksonwilliam.mcpcredit.application;

import dev.eriksonwilliam.mcpcredit.application.Respostas.ClienteResumido;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ClientesListados;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ExtratoConsultado;
import dev.eriksonwilliam.mcpcredit.application.Respostas.FaturaConsultada;
import dev.eriksonwilliam.mcpcredit.application.Respostas.FaturaResumida;
import dev.eriksonwilliam.mcpcredit.application.Respostas.LimiteConsultado;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ResumoDaCarteira;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ResumoDoCliente;
import dev.eriksonwilliam.mcpcredit.application.Respostas.TransacaoConsultada;
import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.ClienteId;
import dev.eriksonwilliam.mcpcredit.domain.Fatura;
import dev.eriksonwilliam.mcpcredit.domain.Limite;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import dev.eriksonwilliam.mcpcredit.domain.StatusFatura;
import dev.eriksonwilliam.mcpcredit.domain.Transacao;
import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** Casos de uso somente leitura sobre a carteira fictícia. */
public final class ConsultasDeCredito {

    public static final int QUANTIDADE_PADRAO_DO_EXTRATO = 10;
    public static final int QUANTIDADE_MAXIMA_DO_EXTRATO = 50;

    private static final Pattern FORMATO_COMPETENCIA = Pattern.compile("\\d{4}-\\d{2}");

    private final CarteiraConsulta carteira;

    public ConsultasDeCredito(CarteiraConsulta carteira) {
        this.carteira = carteira;
    }

    public ClientesListados listarClientes() {
        List<ClienteResumido> clientes = carteira.clientes().stream()
                .map(cliente -> new ClienteResumido(cliente.id().valor(), cliente.nome(),
                        cliente.limiteTotal().valor(), cliente.diaVencimento()))
                .toList();
        return new ClientesListados(clientes.size(), clientes);
    }

    public LimiteConsultado consultarLimite(String clienteId) {
        Cliente cliente = buscarCliente(clienteId);
        Limite limite = Limite.de(cliente, carteira.faturas(cliente.id()));
        return new LimiteConsultado(cliente.id().valor(), carteira.dataReferencia().toString(),
                limite.total().valor(), limite.utilizado().valor(), limite.disponivel().valor(),
                limite.utilizacaoPercentual());
    }

    /** Limite e faturas do cliente, da competência mais antiga para a mais recente. */
    public ResumoDoCliente resumoDoCliente(String clienteId) {
        Cliente cliente = buscarCliente(clienteId);
        List<Fatura> faturas = carteira.faturas(cliente.id());
        Limite limite = Limite.de(cliente, faturas);
        return new ResumoDoCliente(cliente.id().valor(), cliente.nome(), true, carteira.dataReferencia().toString(),
                limite.total().valor(), limite.utilizado().valor(), limite.disponivel().valor(),
                limite.utilizacaoPercentual(), cliente.diaVencimento(),
                faturas.stream()
                        .sorted(Comparator.comparing(Fatura::competencia))
                        .map(fatura -> new FaturaResumida(fatura.competencia().toString(), fatura.status().name(),
                                fatura.fechamento().toString(), fatura.vencimento().toString(),
                                fatura.total().valor()))
                        .toList());
    }

    /**
     * Sem competência, devolve a fatura mais recente já fechada: a que está
     * para vencer ou, se já venceu, a última paga.
     */
    public FaturaConsultada consultarFatura(String clienteId, String competencia) {
        Cliente cliente = buscarCliente(clienteId);
        List<Fatura> faturas = carteira.faturas(cliente.id());
        Fatura fatura = competencia == null
                ? faturas.stream()
                        .filter(candidata -> candidata.status() != StatusFatura.ABERTA)
                        .max(Comparator.comparing(Fatura::competencia))
                        .orElseThrow(() -> new NaoEncontradoException(
                                "Ainda não há fatura fechada para o cliente " + cliente.id() + "."))
                : buscarFatura(cliente.id(), faturas, lerCompetencia(competencia));
        return new FaturaConsultada(cliente.id().valor(), fatura.competencia().toString(), fatura.status().name(),
                fatura.fechamento().toString(), fatura.vencimento().toString(), fatura.total().valor(),
                fatura.compras().stream().map(ConsultasDeCredito::consultada).toList());
    }

    public ExtratoConsultado extratoRecente(String clienteId, Integer quantidade) {
        Cliente cliente = buscarCliente(clienteId);
        int limite = quantidade == null ? QUANTIDADE_PADRAO_DO_EXTRATO : quantidade;
        if (limite < 1 || limite > QUANTIDADE_MAXIMA_DO_EXTRATO) {
            throw new ValidacaoException("quantidade deve estar entre 1 e " + QUANTIDADE_MAXIMA_DO_EXTRATO + ".");
        }
        List<TransacaoConsultada> recentes = carteira.transacoes(cliente.id()).reversed().stream()
                .limit(limite)
                .map(ConsultasDeCredito::consultada)
                .toList();
        return new ExtratoConsultado(cliente.id().valor(), recentes.size(), recentes);
    }

    public ResumoDaCarteira resumoCarteira() {
        Centavos total = Centavos.ZERO;
        Centavos utilizado = Centavos.ZERO;
        List<Fatura> todasAsFaturas = new ArrayList<>();
        for (Cliente cliente : carteira.clientes()) {
            List<Fatura> faturas = carteira.faturas(cliente.id());
            Limite limite = Limite.de(cliente, faturas);
            total = total.mais(limite.total());
            utilizado = utilizado.mais(limite.utilizado());
            todasAsFaturas.addAll(faturas);
        }
        Limite consolidado = new Limite(total, utilizado);
        return new ResumoDaCarteira(carteira.dataReferencia().toString(), carteira.clientes().size(),
                total.valor(), utilizado.valor(), consolidado.disponivel().valor(),
                consolidado.utilizacaoPercentual(),
                contar(todasAsFaturas, StatusFatura.ABERTA),
                contar(todasAsFaturas, StatusFatura.FECHADA),
                contar(todasAsFaturas, StatusFatura.PAGA));
    }

    private static int contar(List<Fatura> faturas, StatusFatura status) {
        return (int) faturas.stream().filter(fatura -> fatura.status() == status).count();
    }

    private Cliente buscarCliente(String clienteId) {
        return BuscaDeCliente.buscar(carteira, clienteId);
    }

    private static Fatura buscarFatura(ClienteId id, List<Fatura> faturas, YearMonth competencia) {
        return faturas.stream()
                .filter(fatura -> fatura.competencia().equals(competencia))
                .findFirst()
                .orElseThrow(() -> new NaoEncontradoException(
                        "Não há fatura para a competência informada no cliente " + id + "."));
    }

    private static YearMonth lerCompetencia(String competencia) {
        String mensagem = "competencia deve seguir o formato AAAA-MM, por exemplo 2026-11.";
        if (!FORMATO_COMPETENCIA.matcher(competencia).matches()) {
            throw new ValidacaoException(mensagem);
        }
        try {
            return YearMonth.parse(competencia);
        } catch (DateTimeParseException mesInvalido) {
            // Formato certo, mês impossível (ex.: 2026-13). A causa não vai para o chamador.
            throw new ValidacaoException(mensagem);
        }
    }

    private static TransacaoConsultada consultada(Transacao transacao) {
        return new TransacaoConsultada(transacao.data().toString(), transacao.tipo().name(),
                transacao.descricao(), transacao.valor().valor());
    }
}
