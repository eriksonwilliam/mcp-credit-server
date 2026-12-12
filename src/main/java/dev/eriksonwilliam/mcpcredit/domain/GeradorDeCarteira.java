package dev.eriksonwilliam.mcpcredit.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Gera a carteira fictícia a partir de uma seed. Mesma seed, mesma quantidade
 * e mesma data de referência produzem sempre a mesma carteira: nada aqui lê
 * relógio, ambiente ou arquivo.
 *
 * <p>Convenções fictícias, escolhidas para este projeto e não copiadas de
 * nenhuma regra real:
 * <ul>
 *   <li>o fechamento acontece {@value #DIAS_ENTRE_FECHAMENTO_E_VENCIMENTO} dias antes do vencimento;</li>
 *   <li>o ciclo de uma fatura vai do dia seguinte ao fechamento anterior até o seu fechamento;</li>
 *   <li>toda fatura vencida foi paga integralmente no dia do vencimento;</li>
 *   <li>as compras de um ciclo somam no máximo metade do limite, então a fatura
 *       aberta mais a fechada nunca ultrapassam o limite total.</li>
 * </ul>
 */
public final class GeradorDeCarteira {

    public static final int DIAS_ENTRE_FECHAMENTO_E_VENCIMENTO = 7;
    public static final int FATURAS_POR_CLIENTE = 4;
    public static final int MAXIMO_DE_CLIENTES = 999;

    static final List<Long> LIMITES_EM_CENTAVOS = List.of(100_000L, 250_000L, 500_000L, 1_000_000L, 2_000_000L);
    static final List<Integer> DIAS_DE_VENCIMENTO = List.of(5, 10, 15, 20, 25);
    static final int MAXIMO_DE_COMPRAS_POR_CICLO = 8;
    static final long VALOR_MINIMO_DE_COMPRA = 100;
    static final List<String> ESTABELECIMENTOS = List.of(
            "Mercado Fictício",
            "Farmácia Exemplo",
            "Posto Demonstração",
            "Livraria Sintética",
            "Restaurante Modelo",
            "Padaria Imaginária",
            "Loja de Teste",
            "Serviço Digital Fictício");

    public Carteira gerar(long seed, int quantidadeDeClientes, LocalDate dataReferencia) {
        if (quantidadeDeClientes < 1 || quantidadeDeClientes > MAXIMO_DE_CLIENTES) {
            throw new IllegalArgumentException("quantidade de clientes deve estar entre 1 e " + MAXIMO_DE_CLIENTES);
        }
        Random aleatorio = new Random(seed);
        List<Cliente> clientes = new ArrayList<>();
        Map<ClienteId, List<Fatura>> faturas = new LinkedHashMap<>();
        Map<ClienteId, List<Transacao>> transacoes = new LinkedHashMap<>();

        for (int numero = 1; numero <= quantidadeDeClientes; numero++) {
            Cliente cliente = new Cliente(
                    ClienteId.numero(numero),
                    "Cliente Sintético %03d".formatted(numero),
                    Centavos.de(sortear(aleatorio, LIMITES_EM_CENTAVOS)),
                    sortear(aleatorio, DIAS_DE_VENCIMENTO));
            List<Fatura> faturasDoCliente = gerarFaturas(aleatorio, cliente, dataReferencia);
            clientes.add(cliente);
            faturas.put(cliente.id(), faturasDoCliente);
            transacoes.put(cliente.id(), transacoesEmOrdem(faturasDoCliente));
        }
        return new Carteira(dataReferencia, clientes, faturas, transacoes);
    }

    private static List<Fatura> gerarFaturas(Random aleatorio, Cliente cliente, LocalDate dataReferencia) {
        YearMonth aberta = competenciaAberta(cliente.diaVencimento(), dataReferencia);
        long tetoPorCompra = cliente.limiteTotal().valor() / 2 / MAXIMO_DE_COMPRAS_POR_CICLO;
        List<Fatura> faturas = new ArrayList<>();
        for (int recuo = FATURAS_POR_CLIENTE - 1; recuo >= 0; recuo--) {
            YearMonth competencia = aberta.minusMonths(recuo);
            LocalDate fechamento = fechamento(competencia, cliente.diaVencimento());
            LocalDate vencimento = fechamento.plusDays(DIAS_ENTRE_FECHAMENTO_E_VENCIMENTO);
            LocalDate inicio = fechamento(competencia.minusMonths(1), cliente.diaVencimento()).plusDays(1);
            LocalDate ultimoDiaDeCompra = recuo == 0 ? dataReferencia : fechamento;
            List<Transacao> compras = gerarCompras(aleatorio, inicio, ultimoDiaDeCompra, tetoPorCompra);
            faturas.add(new Fatura(competencia, fechamento, vencimento,
                    status(fechamento, vencimento, dataReferencia), compras));
        }
        return faturas;
    }

    /** Primeira competência cujo fechamento ainda não passou na data de referência. */
    static YearMonth competenciaAberta(int diaVencimento, LocalDate dataReferencia) {
        YearMonth competencia = YearMonth.from(dataReferencia);
        while (fechamento(competencia, diaVencimento).isBefore(dataReferencia)) {
            competencia = competencia.plusMonths(1);
        }
        return competencia;
    }

    static LocalDate fechamento(YearMonth competencia, int diaVencimento) {
        return competencia.atDay(diaVencimento).minusDays(DIAS_ENTRE_FECHAMENTO_E_VENCIMENTO);
    }

    private static StatusFatura status(LocalDate fechamento, LocalDate vencimento, LocalDate dataReferencia) {
        if (!fechamento.isBefore(dataReferencia)) {
            return StatusFatura.ABERTA;
        }
        return vencimento.isAfter(dataReferencia) ? StatusFatura.FECHADA : StatusFatura.PAGA;
    }

    private static List<Transacao> gerarCompras(Random aleatorio, LocalDate inicio, LocalDate fim, long tetoPorCompra) {
        long dias = ChronoUnit.DAYS.between(inicio, fim);
        int quantidade = aleatorio.nextInt(MAXIMO_DE_COMPRAS_POR_CICLO + 1);
        List<Transacao> compras = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            LocalDate data = inicio.plusDays(aleatorio.nextLong(dias + 1));
            long valor = VALOR_MINIMO_DE_COMPRA + aleatorio.nextLong(tetoPorCompra - VALOR_MINIMO_DE_COMPRA + 1);
            compras.add(new Transacao(data, sortear(aleatorio, ESTABELECIMENTOS), Centavos.de(valor), TipoTransacao.COMPRA));
        }
        compras.sort(Comparator.comparing(Transacao::data));
        return compras;
    }

    private static List<Transacao> transacoesEmOrdem(List<Fatura> faturas) {
        List<Transacao> transacoes = new ArrayList<>();
        for (Fatura fatura : faturas) {
            transacoes.addAll(fatura.compras());
            if (fatura.status() == StatusFatura.PAGA && fatura.total().valor() > 0) {
                transacoes.add(new Transacao(fatura.vencimento(), "Pagamento da fatura " + fatura.competencia(),
                        fatura.total(), TipoTransacao.PAGAMENTO));
            }
        }
        // Ordenação estável: lançamentos do mesmo dia mantêm a ordem de geração.
        transacoes.sort(Comparator.comparing(Transacao::data));
        return transacoes;
    }

    private static <T> T sortear(Random aleatorio, List<T> opcoes) {
        return opcoes.get(aleatorio.nextInt(opcoes.size()));
    }
}
