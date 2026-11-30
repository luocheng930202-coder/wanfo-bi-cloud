package com.wanfo.bi.ai;
import java.util.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AiAggregateJoinTest {
 Map<String,Object> row(Object key,Object value){var r=new LinkedHashMap<String,Object>();r.put("group_value",key);r.put("measure_value",value);return r;}
 @Test void combinesAggregatesWithoutMultiplyingMeasures(){var joined=AiAggregateJoin.combine(List.of(row("a",30),row("b",20)),List.of(row("a",100)),"LEFT");assertEquals(2,joined.rows().size());assertEquals(30,joined.rows().get(0).get("left_measure"));assertEquals(100,joined.rows().get(0).get("right_measure"));assertNull(joined.rows().get(1).get("right_measure"));assertEquals(false,joined.rows().get(1).get("matched"));assertEquals(1,joined.unmatchedLeft());}
 @Test void sqlNullNeverMatchesAndDoesNotBecomeZero(){var r=AiAggregateJoin.combine(List.of(row(null,null)),List.of(row(null,100)),"LEFT");assertNull(r.rows().get(0).get("left_measure"));assertNull(r.rows().get(0).get("right_measure"));assertEquals(1,r.unmatchedLeft());assertEquals(1,r.unmatchedRight());assertTrue(AiAggregateJoin.combine(List.of(row(null,4)),List.of(row(null,2)),"INNER").rows().isEmpty());}
 @Test void numericKeysMatchExactlyWithoutDoubleRounding(){var key=new BigDecimal("9007199254740993");var r=AiAggregateJoin.combine(List.of(row(key,1)),List.of(row(new BigDecimal("9007199254740993.00"),2)),"INNER");assertEquals(1,r.rows().size());assertTrue(AiAggregateJoin.combine(List.of(row(key,1)),List.of(row(new BigDecimal("9007199254740992"),2)),"INNER").rows().isEmpty());}
 @Test void refusesDuplicateOrMixedKeysAndIncompleteSources(){assertThrows(IllegalArgumentException.class,()->AiAggregateJoin.combine(List.of(row("a",1),row("a",2)),List.of(),"LEFT"));assertThrows(IllegalArgumentException.class,()->AiAggregateJoin.combine(List.of(row("1",1)),List.of(row(1,2)),"LEFT"));assertThrows(IllegalArgumentException.class,()->AiAggregateJoin.combine(Collections.nCopies(100,row("a",1)),List.of(),"LEFT"));assertThrows(IllegalArgumentException.class,()->AiAggregateJoin.combine(List.of(row(Double.NaN,1)),List.of(),"LEFT"));}
 @Test void refusesExtraFieldsAndUnsupportedJoin(){assertThrows(IllegalArgumentException.class,()->AiAggregateJoin.combine(List.of(Map.of("group_value","a","measure_value",1,"raw","secret")),List.of(),"LEFT"));assertThrows(IllegalArgumentException.class,()->AiAggregateJoin.combine(List.of(),List.of(),"FULL"));}
}
