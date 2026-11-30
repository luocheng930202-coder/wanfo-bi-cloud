package com.wanfo.bi.service;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import com.wanfo.bi.config.BiMaintenanceConfiguration;
import com.wanfo.bi.init.BiDataSourceInitializer;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class BiBackgroundModeTest {
 @Test void webOnlyStartupDoesNotTouchPersistence() {
  Class<?>[] types={AssetStagingService.class,ChartTemplateLeaseService.class,ExportJobService.class,QualityTaskService.class,WarehouseLoadService.class};
  String[] callbacks={"initPurge","purgeExpired","recover","recoverInterruptedRuns","recoverOrphanedRuns"};
  for(int i=0;i<types.length;i++) {
   Object service=mock(types[i],CALLS_REAL_METHODS);
   ReflectionTestUtils.setField(service,"backgroundEnabled",false);
   final int index=i;
   assertDoesNotThrow(()->ReflectionTestUtils.invokeMethod(service,callbacks[index]));
  }
 }
 @Test void webOnlyContextDisablesSchedulerAndStartupWriters() {
  try(var context=new AnnotationConfigApplicationContext()) {
   context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("webOnly",Map.of("bi.background.enabled","false")));
   context.register(BiMaintenanceConfiguration.class,CalculatedTypeRepair.class,BiDataSourceInitializer.class);
   context.refresh();
   assertTrue(context.getBeansOfType(BiMaintenanceConfiguration.class).isEmpty());
   assertTrue(context.getBeansOfType(CalculatedTypeRepair.class).isEmpty());
   assertTrue(context.getBeansOfType(BiDataSourceInitializer.class).isEmpty());
   assertTrue(context.getBeansOfType(org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor.class).isEmpty());
  }
 }
 @Test void schedulingRemainsEnabledByDefault() {
  try(var context=new AnnotationConfigApplicationContext()) {
   context.registerBean(AssetStagingService.class,()->mock(AssetStagingService.class));
   context.registerBean(ChartTemplateLeaseService.class,()->mock(ChartTemplateLeaseService.class));
   context.register(BiMaintenanceConfiguration.class);context.refresh();
   assertEquals(1,context.getBeansOfType(org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor.class).size());
  }
 }
}
