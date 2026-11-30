package com.wanfo.bi.service;
import com.wanfo.bi.domain.*;
import com.wanfo.bi.datasource.*;
import com.wanfo.bi.mapper.*;
import com.wanfo.bi.query.*;
import com.wanfo.bi.security.*;
import java.sql.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KeyStatisticsQueryTest {
 final ChartDataPolicyTest f=new ChartDataPolicyTest();
 @Test void actualCalciteJdbcPipelineSupportsCombinedCounts()throws Exception{
  String url="jdbc:h2:mem:calcite_key_"+UUID.randomUUID()+";DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
  try(var conn=DriverManager.getConnection(url,"sa","");var st=conn.createStatement()){
   st.execute("CREATE SCHEMA demo");st.execute("CREATE TABLE demo.orders(city VARCHAR, id INT)");st.execute("INSERT INTO demo.orders VALUES ('A',1),('A',1),('A',2),('A',NULL),('B',9)");
  }
  var source=f.sources.getById(7L);source.setId(7L);source.setSchemaName("demo");source.setSourceSchema("demo");source.setType("h2");source.setDriverClass("org.h2.Driver");source.setJdbcUrl(url);source.setUsername("sa");source.setPassword("");
  when(f.policies.resolve(9L)).thenReturn(new DatasetDataPolicy.Scope(List.of(new DatasetDataPolicy.Rule(1L,9L,7L,"city","EQ","A","test")),Set.of(),Set.of()));
  var service=new ChartQueryService(f.datasets,f.fields,new ChartQueryCompiler(),f.sources,new CalciteQueryEngine(),f.policies,f.resources,f.caps);
  var raw=service.keyStatistics(9L,"id");var row=(Map<?,?>)((List<?>)raw.get("rows")).get(0);assertEquals(4L,((Number)row.get("total_count")).longValue());assertEquals(3L,((Number)row.get("non_null_count")).longValue());assertEquals(2L,((Number)row.get("distinct_count")).longValue());
 }
 @Test void actualDatabaseCountsNullsAndDuplicatesOnlyInsidePolicyAndBypassesCache()throws Exception{
  String url="jdbc:h2:mem:key_"+UUID.randomUUID()+";DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
  try(var conn=DriverManager.getConnection(url);var st=conn.createStatement()){
   st.execute("CREATE SCHEMA demo");st.execute("CREATE TABLE demo.orders(city VARCHAR, id INT)");
   st.execute("INSERT INTO demo.orders VALUES ('A',1),('A',1),('A',2),('A',NULL),('B',9),('B',9)");
  }
  when(f.policies.resolve(9L)).thenReturn(new DatasetDataPolicy.Scope(List.of(new DatasetDataPolicy.Rule(1L,9L,7L,"city","EQ","A","test")),Set.of(),Set.of()));
  var cache=new UserQueryCache();var actors=mock(CurrentActorProvider.class);var snapshots=mock(com.wanfo.bi.datasource.snapshot.SnapshotRegistry.class);
  f.datasets.selectById(9L).setCacheEnabled("1");f.service.configureCache(cache,actors,snapshots);
  when(f.engine.open(anyList())).thenAnswer(i->DriverManager.getConnection(url));
  when(f.engine.queryWithParams(any(),anyString(),anyList(),eq(1),eq(15))).thenAnswer(i->{
   var qr=new QueryResult();try(var st=((Connection)i.getArgument(0)).prepareStatement(i.getArgument(1))){List<?> params=i.getArgument(2);for(int n=0;n<params.size();n++)st.setObject(n+1,params.get(n));try(var rs=st.executeQuery()){var cols=new ArrayList<String>();for(int n=1;n<=rs.getMetaData().getColumnCount();n++)cols.add(rs.getMetaData().getColumnLabel(n));qr.setColumns(cols);var rows=new ArrayList<Map<String,Object>>();while(rs.next()){var row=new LinkedHashMap<String,Object>();for(int n=1;n<=cols.size();n++)row.put(cols.get(n-1),rs.getObject(n));rows.add(row);}qr.setRows(rows);}}return qr;
  });
  var request=new org.springframework.mock.web.MockHttpServletRequest();org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(new org.springframework.web.context.request.ServletRequestAttributes(request));
  try{for(int n=0;n<2;n++){var result=f.service.keyStatistics(9L,"id");var row=(Map<?,?>)((List<?>)result.get("rows")).get(0);assertEquals(4L,row.get("total_count"));assertEquals(3L,row.get("non_null_count"));assertEquals(2L,row.get("distinct_count"));assertFalse(result.containsKey("cache"));}verify(f.engine,times(2)).queryWithParams(any(),contains("COUNT(*)"),eq(List.of("A")),eq(1),eq(15));}finally{org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();}
 }
 @Test void deniedOrMaskedKeyAndUnknownExpressionFailBeforeExecution(){
  for(var scope:List.of(new DatasetDataPolicy.Scope(List.of(),Set.of("id"),Set.of()),new DatasetDataPolicy.Scope(List.of(),Set.of(),Set.of("id")))){when(f.policies.resolve(9L)).thenReturn(scope);assertThrows(IllegalArgumentException.class,()->f.service.keyStatistics(9L,"id"));}
  when(f.policies.resolve(9L)).thenReturn(DatasetDataPolicy.Scope.unrestricted());assertThrows(IllegalArgumentException.class,()->f.service.keyStatistics(9L,"id) FROM secret --"));verifyNoInteractions(f.engine);
 }
 @Test void queryPermissionCannotBeSkipped(){doThrow(new BiAccessException(403,"denied")).when(f.resources).require("dataset",9L,"query");assertThrows(BiAccessException.class,()->f.service.keyStatistics(9L,"id"));verifyNoInteractions(f.engine,f.policies);}
}
