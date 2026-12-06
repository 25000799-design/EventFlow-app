package com.example.eventmanager.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Parses DATABASE_URL (e.g. postgres://user:pass@host:5432/dbname — the format
 * used by Heroku, Render, Supabase, Neon, etc.) and builds the datasource from
 * it. When DATABASE_URL is set it takes precedence over application.properties;
 * otherwise the H2 file database is used for local development.
 */
@Configuration
@ConditionalOnProperty(name = "DATABASE_URL") // Spring also exposes env vars as properties
public class DatabaseConfig {

    private static final String DATABASE_URL_ENV = "DATABASE_URL";

    @Bean
    public DataSource dataSource() {
        String raw = System.getenv(DATABASE_URL_ENV) != null
                ? System.getenv(DATABASE_URL_ENV)
                : System.getProperty(DATABASE_URL_ENV);
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException(DATABASE_URL_ENV + " is set but empty");
        }
        raw = raw.trim();

        String jdbcUrl = raw;
        if (raw.startsWith("postgres://") || raw.startsWith("postgresql://")) {
            jdbcUrl = "jdbc:postgresql://" + raw.substring(raw.indexOf("://") + 3);
        } else if (!raw.startsWith("jdbc:")) {
            jdbcUrl = "jdbc:postgresql://" + raw;
        }

        // Neon and other managed providers require TLS; pgJDBC's default
        // sslmode=prefer can fail against their routing, so force it unless
        // the URL already specifies a mode.
        if (!jdbcUrl.contains("sslmode=")) {
            jdbcUrl += (jdbcUrl.contains("?") ? "&" : "?") + "sslmode=require";
        }

        String username = null;
        String password = null;
        try {
            URI uri = new URI(jdbcUrl.substring("jdbc:".length()));
            String userInfo = uri.getUserInfo();
            if (userInfo != null) {
                int sep = userInfo.indexOf(':');
                if (sep >= 0) {
                    username = decode(userInfo.substring(0, sep));
                    password = decode(userInfo.substring(sep + 1));
                } else {
                    username = decode(userInfo);
                }
            }
        } catch (Exception ignored) {
            // Not parseable as user:pass@host URL; credentials may come from
            // PGUSER/PGPASSWORD or ssl parameters embedded in the URL itself.
        }

        DataSourceBuilder<?> builder = DataSourceBuilder.create()
                .driverClassName("org.postgresql.Driver")
                .url(jdbcUrl);
        if (username != null) builder.username(username);
        if (password != null) builder.password(password);
        return builder.build();
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
