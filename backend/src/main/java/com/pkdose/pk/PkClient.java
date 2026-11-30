package com.pkdose.pk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pkdose.config.PkProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/** Cliente HTTP do pk-service (FastAPI + SymPy). */
@Component
public class PkClient {
    private static final Logger log = LoggerFactory.getLogger(PkClient.class);
    private final RestClient rest;
    private final ObjectMapper mapper = new ObjectMapper();

    public PkClient(PkProperties props) {
        HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofMillis(props.timeoutMs())).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofMillis(props.timeoutMs()));
        this.rest = RestClient.builder().baseUrl(props.serviceUrl()).requestFactory(factory).build();
    }

    /** Chama POST /pk/analisar. Parâmetros já ajustados ao paciente. */
    public JsonNode analisar(ObjectNode request) {
        try {
            return rest.post().uri("/pk/analisar").body(request).retrieve().body(JsonNode.class);
        } catch (HttpStatusCodeException e) {
            log.error("pk-service respondeu {} : {}", e.getStatusCode().value(), e.getResponseBodyAsString());
            // 4xx aqui indica contrato quebrado entre os serviços (o Spring valida antes): é falha nossa.
            throw new PkServiceException(HttpStatus.BAD_GATEWAY,
                    "pk-service rejeitou a requisição (" + e.getStatusCode().value() + ")", e);
        } catch (ResourceAccessException e) {
            throw new PkServiceException(HttpStatus.SERVICE_UNAVAILABLE,
                    "pk-service indisponível ou lento demais", e);
        }
    }

    public boolean saudavel() {
        try {
            JsonNode n = rest.get().uri("/health").retrieve().body(JsonNode.class);
            return n != null && "ok".equals(n.path("status").asText());
        } catch (Exception e) {
            return false;
        }
    }

    public ObjectNode novoRequest() { return mapper.createObjectNode(); }
}
