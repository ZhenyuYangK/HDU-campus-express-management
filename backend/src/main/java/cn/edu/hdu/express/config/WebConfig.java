package cn.edu.hdu.express.config;

import cn.edu.hdu.express.service.SessionAccess;
import cn.edu.hdu.express.common.response.ApiResponse;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final SessionAccess sessions;
    private final String origin;

    public WebConfig(SessionAccess sessions, @Value("${express.frontend-origin}") String origin) {
        this.sessions = sessions;
        this.origin = origin;
    }

    @Bean
    ServletListenerRegistrationBean<SessionAccess> sessionListener() {
        return new ServletListenerRegistrationBean<>(sessions);
    }

    @Bean
    Jackson2ObjectMapperBuilderCustomizer strictRequestTypes() {
        return builder -> builder.postConfigurer(mapper -> {
            mapper.coercionConfigFor(LogicalType.Textual)
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
            mapper.coercionConfigFor(Long.class)
                    .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
            mapper.coercionConfigFor(LogicalType.Boolean)
                    .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail);
        });
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/v1/**")
                .allowedOrigins(origin)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Content-Type", ApiResponse.REQUEST_ID, "X-Delete-Confirmation")
                .exposedHeaders(ApiResponse.REQUEST_ID)
                .allowCredentials(true)
                .maxAge(600);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!(handler instanceof HandlerMethod method)) return true;
                var access = method.getMethodAnnotation(Access.class);
                if (access == null) access = method.getBeanType().getAnnotation(Access.class);
                if (access != null && access.anonymous()) return true;
                var principal = sessions.principal(request);
                if (access == null) {
                    sessions.require(principal, false, false);
                } else {
                    sessions.require(principal, false, access.allowPasswordChangeRequired(), access.roles());
                }
                return true;
            }
        }).addPathPatterns("/api/v1/**");
    }
}
