package com.wanfo.bi.service;
import com.wanfo.bi.domain.query.QueryModel;
import com.wanfo.bi.query.*;
import com.wanfo.bi.security.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AcceptanceFreshQueryTest {
 @Test void acceptanceReadsSourceAndPreventsOldCacheReuseWithoutSkippingPolicies()throws Exception{
  var f=new ChartDataPolicyTest();var cache=new UserQueryCache();var actors=mock(CurrentActorProvider.class);
  f.service.configureCache(cache,actors,mock(com.wanfo.bi.datasource.snapshot.SnapshotRegistry.class));
  f.datasets.selectById(9L).setCacheEnabled("1");f.datasets.selectById(9L).setCacheTtl(60);
  when(actors.currentActor()).thenReturn(new BiActor("test",1L,"verifier",null,Set.of()));
  when(f.policies.resolve(9L)).thenReturn(new DatasetDataPolicy.Scope(List.of(new DatasetDataPolicy.Rule(1L,9L,1L,"city","EQ","A","test")),Set.of(),Set.of()));
  when(f.engine.open(anyList())).thenReturn(mock(java.sql.Connection.class));
  var old=new QueryResult();old.setColumns(List.of("amount"));old.setRows(List.of(Map.of("amount",20)));
  var fresh=new QueryResult();fresh.setColumns(List.of("amount"));fresh.setRows(List.of(Map.of("amount",550)));
  when(f.engine.queryWithParams(any(),anyString(),eq(List.of("A")),eq(1),eq(15))).thenReturn(old,fresh,fresh);
  var q=new QueryModel();q.setDatasetId(9L);q.setLimit(1);q.setTimeoutSeconds(15);q.addMetric("id","SUM","amount");
  org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(new org.springframework.web.context.request.ServletRequestAttributes(new org.springframework.mock.web.MockHttpServletRequest()));
  try{
   f.service.query(q);assertEquals(true,((Map<?,?>)f.service.query(q).get("cache")).get("hit"));
   var result=f.service.queryFresh(q);assertEquals(List.of(Map.of("amount",550)),result.get("rows"));assertFalse(result.containsKey("cache"));
   assertEquals(false,((Map<?,?>)f.service.query(q).get("cache")).get("hit"));
   verify(f.engine,times(3)).queryWithParams(any(),anyString(),eq(List.of("A")),eq(1),eq(15));
   doThrow(new BiAccessException(403,"revoked")).when(f.resources).require("dataset",9L,"query");
   assertThrows(BiAccessException.class,()->f.service.queryFresh(q));verify(f.engine,times(3)).open(anyList());
  }finally{org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();}
 }
}
