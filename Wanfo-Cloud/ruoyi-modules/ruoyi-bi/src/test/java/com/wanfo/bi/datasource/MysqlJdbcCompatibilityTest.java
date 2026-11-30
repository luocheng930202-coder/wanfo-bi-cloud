package com.wanfo.bi.datasource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MysqlJdbcCompatibilityTest {
    private static final String BASE = "jdbc:mysql://db:3306/school";

    @Test
    void activeDriverAcceptsTheRuntimeUrlWithoutChangingSavedRecords() throws Exception {
        var record=new BiDatasource();
        record.setType("doris");
        record.setDriverClass("com.mysql.cj.jdbc.Driver");
        record.setJdbcUrl(BASE+"?useSSL=false");
        var loader=getClass().getClassLoader();
        boolean originalPresent=loader.getResource("com/mysql/cj/jdbc/Driver.class")!=null;
        var expected=originalPresent?"com.mysql.cj.jdbc.Driver":"org.mariadb.jdbc.Driver";
        assertEquals(expected,JdbcConnectionSettings.driver(record));
        var driver=(java.sql.Driver) Class.forName(expected).getConstructor().newInstance();
        assertTrue(driver.acceptsURL(JdbcConnectionSettings.url(record)));
        assertEquals("com.mysql.cj.jdbc.Driver",record.getDriverClass());
        assertEquals(BASE+"?useSSL=false",record.getJdbcUrl());
    }

    @Test
    void convertsExistingDevelopmentRecordAndKeepsItsSessionTimezone() {
        String converted = MysqlJdbcCompatibility.translate(BASE +
                "?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true");
        assertEquals("jdbc:mariadb://db:3306/school?sslMode=disable&allowLocalInfile=false&preserveInstants=true"
                + "&connectionTimeZone=Asia/Shanghai&allowPublicKeyRetrieval=true", converted);
    }

    @Test
    void preservesRequiredSecurityAndUpgradesOpportunisticTls() {
        assertTrue(MysqlJdbcCompatibility.translate(BASE).contains("sslMode=trust"));
        assertTrue(MysqlJdbcCompatibility.translate(BASE+"?sslMode=PREFERRED").contains("sslMode=trust"));
        assertTrue(MysqlJdbcCompatibility.translate(BASE+"?sslMode=VERIFY_CA").contains("sslMode=verify-ca"));
        assertTrue(MysqlJdbcCompatibility.translate(BASE+"?sslMode=VERIFY_IDENTITY").contains("sslMode=verify-full"));
        assertTrue(MysqlJdbcCompatibility.translate(BASE+"?useSSL=true&requireSSL=true&verifyServerCertificate=true")
                .contains("sslMode=verify-ca"));
    }

    @Test
    void rejectsUntranslatedOptionsWithoutEchoingTheirValues() {
        for (String value : new String[] {
                BASE+"?trustCertificateKeyStorePassword=test-only", BASE+"?sslMode=VERIFY_IDENTITY&useSSL=false",
                BASE+"?useSSL=false&verifyServerCertificate=true", BASE+"?useSSL=maybe", BASE+"?sslMode=required&sslMode=disabled",
                BASE+"?characterEncoding=GBK", BASE+"?tlsVersions=TLSv1.3", BASE+"?allowLoadLocalInfile=true",
                "jdbc:mysql:loadbalance://a,b/d", "jdbc:mysql://user:test-only@db/d"}) {
            var error=assertThrows(MysqlJdbcCompatibility.UnsupportedOptions.class,()->MysqlJdbcCompatibility.translate(value));
            assertFalse(error.getMessage().contains("test-only"));
        }
    }
}
