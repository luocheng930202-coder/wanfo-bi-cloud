package com.wanfo.bi.service;
import com.wanfo.bi.controller.DashboardMediaAssetController;
import com.wanfo.bi.security.BiPermission;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class DashboardMediaControllerTest {
 @Test void authorizationProbesCannotUseBrowserCache(){var service=mock(DashboardMediaAssetService.class);var response=mock(HttpServletResponse.class);new DashboardMediaAssetController(service).access("id",7L,false,response);verify(response).setHeader("Cache-Control","no-store");verify(service).access("id",7L,false);}
 @Test void consumerEndpointDoesNotImplicitlyRequireAdmin()throws Exception{var method=DashboardMediaAssetController.class.getMethod("access",String.class,Long.class,boolean.class,HttpServletResponse.class);assertTrue(java.util.Arrays.asList(method.getAnnotation(BiPermission.class).anyOf()).contains("bi:dashboard:consume"));}
}
