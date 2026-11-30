package com.wanfo.bi.service;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class DashboardNavigationTest {
 @Test void mapNavigationSurvivesNormalizationAndIsImmutable(){
  var value=new DashboardContent.Content(null,null,null,null,new DashboardContent.Scene3D("map"),null,null,new DashboardContent.Navigation(Map.of("430121",265L),264L));
  var safe=DashboardContent.normalize("scene3d",value);
  assertEquals(265L,safe.navigation().regions().get("430121"));
  assertEquals(264L,safe.navigation().home());
  assertThrows(UnsupportedOperationException.class,()->safe.navigation().regions().put("430102",266L));
 }
 @Test void rejectsNonMapAndMalformedDestinations(){
  assertThrows(IllegalArgumentException.class,()->DashboardContent.normalize("text",new DashboardContent.Content("x",null,null,null,null,null,null,new DashboardContent.Navigation(Map.of(),1L))));
  assertThrows(IllegalArgumentException.class,()->DashboardContent.navigation(new DashboardContent.Navigation(Map.of("javascript:alert(1)",1L),null)));
  assertThrows(IllegalArgumentException.class,()->DashboardContent.navigation(new DashboardContent.Navigation(Map.of("430121",0L),null)));
  assertThrows(IllegalArgumentException.class,()->DashboardContent.navigation(new DashboardContent.Navigation(Map.of(),-1L)));
 }
}
