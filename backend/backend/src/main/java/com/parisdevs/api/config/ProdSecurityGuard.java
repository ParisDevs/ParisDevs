package com.parisdevs.api.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
public class ProdSecurityGuard implements InitializingBean {

    private final String jwtSecret;

    public ProdSecurityGuard(@Value("${app.jwt.secret}") String jwtSecret) {
        this.jwtSecret = jwtSecret == null ? "" : jwtSecret.trim();
    }

    @Override
    public void afterPropertiesSet() {
        if (jwtSecret.length() < 32
                || jwtSecret.contains("nao-usar-em-producao")
                || jwtSecret.contains("paris-devs-dev-jwt")) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET ausente ou fraco. Defina um segredo com pelo menos 32 caracteres em produção.");
        }
    }
}
