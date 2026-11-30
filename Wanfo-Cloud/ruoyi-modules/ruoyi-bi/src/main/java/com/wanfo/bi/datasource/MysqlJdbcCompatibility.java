package com.wanfo.bi.datasource;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Adapts existing Connector/J records at connection time when only the MariaDB driver is bundled. */
final class MysqlJdbcCompatibility {
    private static final String MYSQL = "com.mysql.cj.jdbc.Driver";
    private static final String MARIA = "org.mariadb.jdbc.Driver";
    private static final ClassLoader LOADER = MysqlJdbcCompatibility.class.getClassLoader();
    private static final boolean MARIA_ONLY = LOADER.getResource("com/mysql/cj/jdbc/Driver.class") == null
            && LOADER.getResource("org/mariadb/jdbc/Driver.class") != null;
    private static final Set<String> BOOLEAN_OPTIONS = Set.of("allowPublicKeyRetrieval", "useAffectedRows",
            "useServerPrepStmts", "rewriteBatchedStatements", "tinyInt1isBit", "allowMultiQueries",
            "preserveInstants", "forceConnectionTimeZoneToSession");

    private MysqlJdbcCompatibility() {}

    static String driver(BiDatasource source) {
        if (MARIA_ONLY && isMysqlDriver(source.getDriverClass()) && source.getJdbcUrl() != null
                && (source.getJdbcUrl().startsWith("jdbc:mysql:") || source.getJdbcUrl().startsWith("jdbc:mariadb:"))) {
            return MARIA;
        }
        return source.getDriverClass();
    }

    static String url(BiDatasource source) {
        String url = source.getJdbcUrl();
        if (MARIA_ONLY && isMysqlDriver(source.getDriverClass()) && url != null && url.startsWith("jdbc:mysql:")) {
            return translate(url);
        }
        return url;
    }

    private static boolean isMysqlDriver(String name) {
        return name == null || name.isBlank() || MYSQL.equals(name) || "com.mysql.jdbc.Driver".equals(name)
                || MARIA.equals(name);
    }

    static String translate(String url) {
        if (!url.startsWith("jdbc:mysql://")) throw unsupported();
        int queryAt = url.indexOf('?');
        String endpoint = queryAt < 0 ? url : url.substring(0, queryAt);
        URI uri;
        try {
            uri = URI.create(endpoint.substring("jdbc:".length()));
        } catch (IllegalArgumentException invalid) {
            throw unsupported();
        }
        if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                || uri.getRawPath().contains("%") || uri.getRawPath().indexOf('/', 1) >= 0) {
            throw unsupported();
        }
        Map<String,String> options = new LinkedHashMap<>();
        if (queryAt >= 0 && queryAt + 1 < url.length()) {
            for (String field : url.substring(queryAt + 1).split("&", -1)) {
                int eq = field.indexOf('=');
                if (eq <= 0) throw unsupported();
                String key = field.substring(0, eq);
                String value = field.substring(eq + 1);
                if (value.isBlank() || options.putIfAbsent(key, value) != null) throw unsupported();
            }
        }
        var result = new LinkedHashMap<String,String>();
        result.put("sslMode", tlsMode(options));
        result.put("allowLocalInfile", "false"); // Connector/J disables local file loading by default.
        result.put("preserveInstants", "true");
        if (options.containsKey("connectionTimeZone") && options.containsKey("serverTimezone")) throw unsupported();
        for (var entry : options.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (BOOLEAN_OPTIONS.contains(key)) {
                result.put(key, Boolean.toString(bool(value)));
            } else {
                switch (key) {
                    case "serverTimezone", "connectionTimeZone" -> {
                        if (!value.matches("[a-zA-Z0-9/+_:.-]+")) throw unsupported();
                        result.put("connectionTimeZone", value);
                    }
                    case "characterEncoding" -> {
                        if (!"utf8".equalsIgnoreCase(value) && !"utf-8".equalsIgnoreCase(value)) throw unsupported();
                    }
                    case "useUnicode" -> { if (!bool(value)) throw unsupported(); }
                    case "allowLoadLocalInfile" -> { if (bool(value)) throw unsupported(); }
                    case "connectTimeout", "socketTimeout" -> {
                        if (!value.matches("[0-9]{1,9}")) throw unsupported();
                        result.put(key, value);
                    }
                    default -> throw unsupported();
                }
            }
        }
        String args = result.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("&"));
        return "jdbc:mariadb:" + endpoint.substring("jdbc:mysql:".length()) + "?" + args;
    }

    private static String tlsMode(Map<String,String> options) {
        String mode = options.remove("sslMode");
        String enabled = options.remove("useSSL");
        String required = options.remove("requireSSL");
        String verify = options.remove("verifyServerCertificate");
        if (mode != null) {
            if (enabled != null || required != null || verify != null) throw unsupported();
            return switch (mode.toUpperCase(Locale.ROOT)) {
                case "DISABLED" -> "disable";
                case "PREFERRED", "REQUIRED" -> "trust";
                case "VERIFY_CA" -> "verify-ca";
                case "VERIFY_IDENTITY" -> "verify-full";
                default -> throw unsupported();
            };
        }
        boolean ssl = enabled == null || bool(enabled);
        boolean mustEncrypt = required != null && bool(required);
        boolean mustVerify = verify != null && bool(verify);
        if (!ssl && (mustEncrypt || mustVerify)) throw unsupported();
        if (!ssl) return "disable";
        return mustVerify ? "verify-ca" : "trust"; // PREFERRED is upgraded to TLS, never falls back to plaintext.
    }

    private static boolean bool(String value) {
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        throw unsupported();
    }

    static final class UnsupportedOptions extends IllegalArgumentException {
        private UnsupportedOptions() {
            super("旧 MySQL 连接选项无法安全转换，请按 MariaDB Connector/J 配置连接地址和 TLS 参数");
        }
    }

    private static UnsupportedOptions unsupported() {
        return new UnsupportedOptions();
    }
}
