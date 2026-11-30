package com.pkdose.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Parâmetros configuráveis (application.yml, prefixo "pk"). */
@ConfigurationProperties(prefix = "pk")
public record PkProperties(
        String serviceUrl,
        int timeoutMs,
        double tauMinH,
        double tauMaxH,
        double tfgBaixaLimiteMlMin,
        double tfgBaixaTauMaxH,
        double pesoMinKg,
        double pesoMaxKg,
        double idadeMinAnos,
        double idadeMaxAnos,
        double creatininaMinMgDl,
        double creatininaMaxMgDl,
        List<String> corsOrigens) {
}
