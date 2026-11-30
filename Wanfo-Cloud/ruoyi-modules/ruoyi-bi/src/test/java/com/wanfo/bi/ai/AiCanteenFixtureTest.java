package com.wanfo.bi.ai;

import java.nio.file.*;
import java.sql.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AiCanteenFixtureTest {
    private Path fixture() {
        Path location=Path.of("").toAbsolutePath();
        while(location!=null) {
            Path candidate=location.resolve("docs/testing/ai-canteen-fixture.sql");
            if(Files.exists(candidate)) return candidate;
            location=location.getParent();
        }
        throw new IllegalStateException("找不到AI验收数据脚本");
    }
    @Test void fixedQueriesExposeDuplicateBudgetMissingMealsAndZeroDenominators() throws Exception {
        try(Connection connection=DriverManager.getConnection("jdbc:h2:mem:ai_canteen;MODE=MySQL");Statement statement=connection.createStatement()) {
            String script=Files.readString(fixture()).replaceAll("(?m)^--.*$","");
            for(int run=0;run<2;run++) for(String sql:script.split(";")) if(!sql.isBlank()) statement.execute(sql);
            assertNumber(statement,"SELECT SUM(amount) FROM qa_ai_purchase","600");
            assertNumber(statement,"SELECT SUM(p.amount) FROM qa_ai_purchase p JOIN qa_ai_school s ON s.id=p.school_id","550");
            assertNumber(statement,"SELECT SUM(p.amount) FROM qa_ai_purchase p JOIN qa_ai_school s ON s.id=p.school_id WHERE s.district='北区'","400");
            assertNumber(statement,"SELECT SUM(budget_amount) FROM qa_ai_budget","650");
            assertNumber(statement,"SELECT SUM(b.budget_amount) FROM qa_ai_purchase p JOIN qa_ai_budget b ON b.school_id=p.school_id","900");
            assertNumber(statement,"SELECT SUM(p.amount)/MAX(b.budget_amount) FROM qa_ai_purchase p JOIN qa_ai_budget b ON b.school_id=p.school_id WHERE p.school_id=1","0.8");
            try(ResultSet row=statement.executeQuery("SELECT p.amount/NULLIF(m.person_times,0) FROM qa_ai_purchase p JOIN qa_ai_meal m ON m.school_id=p.school_id AND m.biz_date=p.biz_date WHERE p.school_id=2")) {
                assertTrue(row.next());assertNull(row.getBigDecimal(1));
            }
            assertNumber(statement,"SELECT COUNT(*) FROM qa_ai_meal WHERE person_times IS NULL","1");
            assertNumber(statement,"SELECT COUNT(*) FROM qa_ai_purchase WHERE biz_date >= '2026-12-01'","0");
        }
    }
    private void assertNumber(Statement statement,String query,String expected) throws Exception {
        try(ResultSet row=statement.executeQuery(query)) { assertTrue(row.next());assertEquals(0,new BigDecimal(expected).compareTo(row.getBigDecimal(1)),query); }
    }
}
