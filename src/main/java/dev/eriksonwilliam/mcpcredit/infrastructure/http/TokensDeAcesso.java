package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Tokens bearer aceitos, cada um ligado ao nome de um cliente. Em memória fica
 * só o SHA-256 de cada token, e a comparação percorre todos em tempo constante.
 * Nenhuma mensagem de erro repete o token: só a posição da entrada.
 */
public final class TokensDeAcesso {

    public static final String VARIAVEL = "MCP_CREDIT_HTTP_TOKENS";
    public static final int TAMANHO_MINIMO_DO_TOKEN = 32;

    static final String ALGORITMO = "SHA-256";

    private static final Pattern NOME_DO_CLIENTE = Pattern.compile("[a-z0-9][a-z0-9-]{0,31}");
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9._~+/=-]{" + TAMANHO_MINIMO_DO_TOKEN + ",512}");

    private final Map<String, byte[]> hashPorCliente;

    private TokensDeAcesso(Map<String, byte[]> hashPorCliente) {
        this.hashPorCliente = hashPorCliente;
    }

    /**
     * Lê {@code nome=token,nome=token}. Qualquer entrada inválida impede o
     * servidor de subir: sem token, o HTTP falha fechado.
     */
    public static TokensDeAcesso de(String bruto) {
        if (bruto == null || bruto.isBlank()) {
            throw new IllegalStateException("Defina a variável de ambiente " + VARIAVEL
                    + " com pelo menos um par nome=token para subir o transporte HTTP.");
        }
        Map<String, byte[]> hashes = new LinkedHashMap<>();
        Set<String> tokensVistos = new HashSet<>();
        String[] entradas = bruto.split(",");
        for (int posicao = 0; posicao < entradas.length; posicao++) {
            String entrada = entradas[posicao].strip();
            int separador = entrada.indexOf('=');
            String nome = separador < 0 ? "" : entrada.substring(0, separador);
            String token = separador < 0 ? "" : entrada.substring(separador + 1);
            String onde = "Entrada " + (posicao + 1) + " de " + VARIAVEL;
            if (!NOME_DO_CLIENTE.matcher(nome).matches()) {
                throw new IllegalStateException(onde + ": o nome do cliente deve ter de 1 a 32 caracteres "
                        + "minúsculos, dígitos ou hífen, no formato nome=token.");
            }
            if (!TOKEN.matcher(token).matches()) {
                throw new IllegalStateException(onde + ": o token deve ter de " + TAMANHO_MINIMO_DO_TOKEN
                        + " a 512 caracteres, sem espaço nem vírgula.");
            }
            if (hashes.containsKey(nome) || !tokensVistos.add(token)) {
                throw new IllegalStateException(onde + ": nome de cliente ou token repetido.");
            }
            hashes.put(nome, sha256(token));
        }
        return new TokensDeAcesso(Map.copyOf(hashes));
    }

    /** Cliente dono do token apresentado; vazio se nenhum confere. */
    public Optional<String> cliente(String tokenApresentado) {
        byte[] apresentado = sha256(tokenApresentado);
        String dono = null;
        // Sem retorno antecipado: o tempo não diz qual entrada, nem se alguma, conferiu.
        for (Map.Entry<String, byte[]> entrada : hashPorCliente.entrySet()) {
            if (MessageDigest.isEqual(entrada.getValue(), apresentado)) {
                dono = entrada.getKey();
            }
        }
        return Optional.ofNullable(dono);
    }

    public Set<String> clientes() {
        return hashPorCliente.keySet();
    }

    private static byte[] sha256(String valor) {
        return resumo(ALGORITMO, valor);
    }

    static byte[] resumo(String algoritmo, String valor) {
        try {
            return MessageDigest.getInstance(algoritmo).digest(valor.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException semAlgoritmo) {
            // Toda JVM é obrigada a ter SHA-256; se faltar, não há como autenticar.
            throw new IllegalStateException(algoritmo + " indisponível na JVM", semAlgoritmo);
        }
    }
}
