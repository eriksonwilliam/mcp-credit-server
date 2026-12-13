package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import dev.eriksonwilliam.mcpcredit.infrastructure.mcp.Chamador;
import dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade.Instrumentacao;
import dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade.Motivo;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.server.transport.ServerTransportSecurityException;
import io.modelcontextprotocol.server.transport.ServerTransportSecurityValidator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Porta de entrada do endpoint MCP HTTP. Antes de qualquer ferramenta,
 * resource ou prompt, e nesta ordem: Origin/Host, token bearer, limite de
 * requisições do cliente e tamanho do corpo. Toda recusa vai para a auditoria,
 * para o trace e para a métrica;
 * nenhuma resposta repete o token nem o corpo recebido.
 */
public final class FiltroDeSegurancaMcp extends OncePerRequestFilter {

    static final String MENSAGEM_SEM_TOKEN = "Token de acesso ausente ou inválido.";
    static final String ALVO = "/mcp";
    static final String ANONIMO = "anonimo";

    private static final Pattern BEARER = Pattern.compile("(?i)Bearer +(\\S+)");
    private static final Pattern NOME_DE_FERRAMENTA = Pattern.compile("[a-z0-9_-]{1,64}");
    private static final TypeRef<Map<String, Object>> MAPA = new TypeRef<>() {
    };

    private final ServerTransportSecurityValidator validador;
    private final TokensDeAcesso tokens;
    private final LimitadorDeRequisicoes limitador;
    private final Instrumentacao instrumentacao;
    private final McpJsonMapper json;
    private final int tamanhoMaximoDaRequisicaoBytes;
    private final Set<String> ferramentasRegistradas;

    public FiltroDeSegurancaMcp(ServerTransportSecurityValidator validador, TokensDeAcesso tokens,
            LimitadorDeRequisicoes limitador, Instrumentacao instrumentacao, McpJsonMapper json,
            int tamanhoMaximoDaRequisicaoBytes, Set<String> ferramentasRegistradas) {
        this.validador = validador;
        this.tokens = tokens;
        this.limitador = limitador;
        this.instrumentacao = instrumentacao;
        this.json = json;
        this.tamanhoMaximoDaRequisicaoBytes = tamanhoMaximoDaRequisicaoBytes;
        this.ferramentasRegistradas = Set.copyOf(ferramentasRegistradas);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        String alvo = requisicao.getMethod() + " " + ALVO;
        try {
            validador.validateHeaders(cabecalhos(requisicao));
        } catch (ServerTransportSecurityException recusa) {
            recusar(resposta, recusa.getStatusCode(), recusa.getMessage());
            recusa(ANONIMO, "http", alvo, Motivo.ORIGEM_RECUSADA);
            return;
        }

        Optional<String> cliente = Optional.ofNullable(requisicao.getHeader("Authorization"))
                .map(BEARER::matcher)
                .filter(Matcher::matches)
                .flatMap(bearer -> tokens.cliente(bearer.group(1)));
        if (cliente.isEmpty()) {
            resposta.setHeader("WWW-Authenticate", "Bearer realm=\"mcp-credit-server\"");
            recusar(resposta, HttpServletResponse.SC_UNAUTHORIZED, MENSAGEM_SEM_TOKEN);
            recusa(ANONIMO, "http", alvo, Motivo.NAO_AUTENTICADO);
            return;
        }
        String nome = cliente.get();

        long espera = limitador.consumir(nome);
        if (espera > 0) {
            resposta.setHeader("Retry-After", Long.toString(espera));
            recusar(resposta, 429, "Limite de requisições excedido para este cliente. Tente de novo em "
                    + espera + " s.");
            recusa(nome, "http", alvo, Motivo.LIMITE_EXCEDIDO);
            return;
        }

        HttpServletRequest seguinte = requisicao;
        if ("POST".equals(requisicao.getMethod())) {
            long tamanho = requisicao.getContentLengthLong();
            if (tamanho < 0) {
                recusar(resposta, HttpServletResponse.SC_LENGTH_REQUIRED, "O cabeçalho Content-Length é obrigatório.");
                recusa(nome, "http", alvo, Motivo.REQUISICAO_INVALIDA);
                return;
            }
            if (tamanho > tamanhoMaximoDaRequisicaoBytes) {
                recusar(resposta, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,
                        "A requisição passa do limite de " + tamanhoMaximoDaRequisicaoBytes + " bytes.");
                recusa(nome, "http", alvo, Motivo.REQUISICAO_INVALIDA);
                return;
            }
            byte[] corpo = requisicao.getInputStream().readNBytes((int) tamanho);
            ferramentaInexistente(corpo).ifPresent(ferramenta -> instrumentacao
                    .iniciar(new Chamador(nome, "http"), "ferramenta", ferramenta)
                    .encerrar(Motivo.FERRAMENTA_INEXISTENTE, List.of(), Set.of()));
            seguinte = new CorpoEmMemoria(requisicao, corpo);
        }
        requisicao.setAttribute(Chamador.CHAVE_DO_CLIENTE, nome);
        cadeia.doFilter(seguinte, resposta);
    }

    /**
     * Chamada a ferramenta que não está registrada, como uma tentativa de
     * escrita. O SDK recusa sozinho; aqui só se registra a tentativa. O nome vai
     * para a trilha apenas se tiver forma de nome de ferramenta.
     */
    Optional<String> ferramentaInexistente(byte[] corpo) {
        Map<String, Object> mensagem;
        try {
            mensagem = json.readValue(corpo, MAPA);
        } catch (IOException | RuntimeException naoEhObjetoJson) {
            // Corpo que não é um objeto JSON-RPC: o transporte responde o erro de formato.
            return Optional.empty();
        }
        if (mensagem == null || !"tools/call".equals(mensagem.get("method"))
                || !(mensagem.get("params") instanceof Map<?, ?> parametros)) {
            return Optional.empty();
        }
        Object nome = parametros.get("name");
        if (nome instanceof String ferramenta && ferramentasRegistradas.contains(ferramenta)) {
            return Optional.empty();
        }
        return Optional.of(nome instanceof String ferramenta && NOME_DE_FERRAMENTA.matcher(ferramenta).matches()
                ? ferramenta
                : "<nome-invalido>");
    }

    private void recusa(String cliente, String canal, String alvo, Motivo motivo) {
        instrumentacao.iniciar(new Chamador(cliente, canal), "http", alvo).encerrar(motivo, List.of(), Set.of());
    }

    private static Map<String, List<String>> cabecalhos(HttpServletRequest requisicao) {
        Map<String, List<String>> cabecalhos = new LinkedHashMap<>();
        for (String nome : Collections.list(requisicao.getHeaderNames())) {
            cabecalhos.put(nome, Collections.list(requisicao.getHeaders(nome)));
        }
        return cabecalhos;
    }

    private static void recusar(HttpServletResponse resposta, int status, String mensagem) throws IOException {
        resposta.setStatus(status);
        resposta.setContentType("text/plain;charset=UTF-8");
        resposta.getOutputStream().write(mensagem.getBytes(StandardCharsets.UTF_8));
    }
}
