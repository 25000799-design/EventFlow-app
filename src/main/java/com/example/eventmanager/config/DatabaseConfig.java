package com.example.eventmanager.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * it. Accepts postgres://, postgresql://, and already-JDBC URLs. When
 * DATABASE_URL is set it takes precedence over application.properties;
 * otherwise the H2 file database is used for local development.
 */
@Configuration
@ConditionalOnProperty(name = "DATABASE_URL") // Spring also exposes env vars as properties
public class DatabaseConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConfig.class);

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

        String jdbcUrl = toJdbcUrl(raw);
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
        } catch (Exception e) {
            // Credentials may come from PGUSER/PGPASSWORD or ssl parameters
            // embedded in the URL itself; the URL may still be usable as-is.
            log.error("{} could not be parsed for credentials ({}); " +
                    "continuing without username/password from the URL",
                    DATABASE_URL_ENV, e.getMessage());
        }

        // Credentials must not be left embedded in the JDBC URL when they were
        // extracted above; duplicate userinfo makes some drivers choke.
        jdbcUrl = stripUserInfo(jdbcUrl);

        // Managed providers (Neon, Render Postgres, ...) require TLS, but a
        // local database must stay unencrypted. Only force sslmode when the
        // URL does not already carry a mode.
        if (!jdbcUrl.contains("sslmode=") && !isLocalHost(jdbcUrl)) {
            jdbcUrl += (jdbcUrl.contains("?") ? "&" : "?") + "sslmode=require";
        }

        log.info("Configured PostgreSQL datasource for host {}",
                hostOf(jdbcUrl));

        DataSourceBuilder<?> builder = DataSourceBuilder.create()
                .driverClassName("org.postgresql.Driver")
                .url(jdbcUrl);
        if (username != null) builder.username(username);
        if (password != null) builder.password(password);
        return builder.build();
    }

    private static String toJdbcUrl(String raw) {
        if (raw.startsWith("postgres://") || raw.startsWith("postgresql://")) {
            return "jdbc:postgresql://" + raw.substring(raw.indexOf("://") + 3);
        }
        if (raw.startsWith("jdbc:postgresql://")) {
            return raw;
        }
        if (raw.startsWith("jdbc:")) {
            throw new IllegalArgumentException(
                    "Unsupported JDBC scheme in " + DATABASE_URL_ENV
                    + " (expected postgresql): "
                    + raw.substring(0, raw.indexOf(':') + 6) + "…");
        }
        return "jdbc:postgresql://" + raw;
    }

    /** Removes user:pass@ from the host part while preserving any ?params. */
    private static String stripUserInfo(String jdbcUrl) {
        String rest = jdbcUrl.substring("jdbc:postgresql://".length());
        int queryStart = rest.indexOf('?');
        String authority = queryStart >= 0 ? rest.substring(0, queryStart) : rest;
        String query = queryStart >= 0 ? rest.substring(queryStart) : "";
        int at = authority.lastIndexOf('@');
        if (at >= 0) {
            authority = authority.substring(at + 1);
        }
        return "jdbc:postgresql://" + authority + query;
    }

    private static boolean isLocalHost(String jdbcUrl) {
        String host = hostOf(jdbcUrl);
        return host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1");
    }

    private static String hostOf(String jdbcUrl) {
        String rest = jdbcUrl.substring("jdbc:postgresql://".length());
        int queryStart = rest.indexOf('?');
        if (queryStart >= 0) {
            rest = rest.substring(0, queryStart);
        }
        int at = rest.lastIndexOf('@');
        if (at >= 0) {
            rest = rest.substring(at + 1);
        }
        int slash = rest.indexOf('/');
        if (slash >= 0) {
            rest = rest.substring(0, slash);
        }
        int colon = rest.indexOf(':');
        return colon >= 0 ? rest.substring(0, colon) : rest;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
