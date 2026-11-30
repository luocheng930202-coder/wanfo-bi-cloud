package com.wanfo.bi.service;

import com.wanfo.bi.datasource.*;
import com.wanfo.bi.domain.*;
import com.wanfo.bi.mapper.*;
import com.wanfo.bi.query.CalciteQueryEngine;
import com.wanfo.bi.security.*;
import java.sql.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DatasetFullQualityConnectorTest {
    @Test void logicalAliasUsesCalciteAndFullCountsRespectRowAndColumnPolicies() throws Exception {
        String url="jdbc:h2:mem:full_quality_connector;DB_CLOSE_DELAY=-1";
        try(Connection c=DriverManager.getConnection(url);Statement s=c.createStatement()) {
            s.execute("CREATE TABLE ORDERS(SCHOOL VARCHAR(20),AMOUNT DECIMAL(12,2),SECRET VARCHAR(20))");
            s.execute("INSERT INTO ORDERS VALUES('A',10,'x'),('A',20,'y'),('B',NULL,'z'),('B',30,'w')");
        }
        var source=new BiDatasource();source.setId(1L);source.setStatus("0");source.setType("h2");source.setSchemaName("quality_logical_alias");source.setSourceSchema("PUBLIC");source.setJdbcUrl(url);source.setDriverClass("org.h2.Driver");source.setUsername("");source.setPassword("");
        var provider=mock(DataSourceProvider.class);when(provider.getById(1L)).thenReturn(source);when(provider.getBySchemaName(source.getSchemaName())).thenReturn(source);
        var tables=mock(BiDatasetTableMapper.class);var fields=mock(BiDatasetFieldMapper.class);
        var ds=new BiDatasetTableDO();ds.setId(7L);ds.setDatasourceId(1L);ds.setType("table");ds.setSourceTable("ORDERS");ds.setSourceCatalog("PUBLIC");when(tables.selectById(7L)).thenReturn(ds);
        var selected=new ArrayList<BiDatasetFieldDO>();
        for(String name:List.of("SCHOOL","AMOUNT","SECRET")){var f=new BiDatasetFieldDO();f.setOriginName(name);f.setOriginType(name.equals("AMOUNT")?"DECIMAL":"VARCHAR");f.setExtFlag("0");selected.add(f);}
        when(fields.selectByDatasetId(7L)).thenReturn(selected);
        var resources=mock(BiResourceAuthorizer.class);var caps=mock(CapabilityProvider.class);var policies=mock(DatasetDataPolicy.class);
        var engine=new CalciteQueryEngine();var catalog=new CatalogService(engine,provider,resources,caps,mock(ClassificationService.class),mock(CatalogAuditService.class));
        var service=new DatasetService(mock(BiDatasetGroupMapper.class),tables,fields,provider,engine,catalog,resources,caps,policies);
        try {
            when(policies.resolve(7L)).thenReturn(DatasetDataPolicy.Scope.unrestricted());
            var all=service.qualityReport(7L,true,30);assertEquals(4L,all.get("scannedRows"));
            var amount=((List<Map<String,Object>>)all.get("columns")).stream().filter(x->x.get("field").equals("AMOUNT")).findFirst().orElseThrow();assertEquals(1L,amount.get("nullCount"));
            when(policies.resolve(7L)).thenReturn(new DatasetDataPolicy.Scope(List.of(new DatasetDataPolicy.Rule(1L,7L,2L,"SCHOOL","EQ","A","admin")),Set.of("SECRET"),Set.of()));
            var scoped=service.qualityReport(7L,true,30);assertEquals(2L,scoped.get("scannedRows"));
            var cols=(List<Map<String,Object>>)scoped.get("columns");assertEquals(List.of("SCHOOL","AMOUNT"),cols.stream().map(x->x.get("field")).toList());assertEquals(0L,cols.get(1).get("nullCount"));
            verify(resources,times(2)).require("dataset",7L,"view");verify(resources,times(2)).require("dataset",7L,"query");
        } finally {engine.shutdown();}
    }
}
