package com.los.audit;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AuditMvcConfig {
    @Bean
    public AuditRequestInterceptor auditRequestInterceptor(AuditActionClassifier classifier, AuditRecorder recorder,
                                                           AuditCustomerResolver customerResolver) {
        return new AuditRequestInterceptor(classifier, recorder, customerResolver);
    }

    @Bean
    public WebMvcConfigurer auditMvcConfigurer(AuditRequestInterceptor interceptor) {
        return new WebMvcConfigurer() {
            @Override public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(interceptor).addPathPatterns("/api/**");
            }
        };
    }

    @Bean
    public FilterRegistrationBean<AuditSecurityRejectionFilter> auditSecurityRejectionRegistration(
            AuditActionClassifier classifier, AuditRecorder recorder) {
        var registration = new FilterRegistrationBean<>(new AuditSecurityRejectionFilter(classifier, recorder));
        registration.addUrlPatterns("/api/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
