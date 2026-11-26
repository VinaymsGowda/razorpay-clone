package com.vinayms.razorpayclone.common.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.vinayms.razorpayclone.common.advices.GlobalExceptionHandler;
import com.vinayms.razorpayclone.common.advices.GlobalResponseHandler;
import com.vinayms.razorpayclone.common.audit.AuditAwareImpl;
import com.vinayms.razorpayclone.common.feign.HeaderPropagationInterceptor;
import com.vinayms.razorpayclone.common.security.GatewayHeaderAuthFilter;
import com.vinayms.razorpayclone.common.security.MerchantContext;
import com.vinayms.razorpayclone.common.security.PlatformSecurityProperties;
import jakarta.persistence.EntityManager;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.context.annotation.RequestScope;

/**
 * Shared wiring for every domain service: Jackson 2 ObjectMapper, request-scoped merchant context,
 * JPA auditing, API envelope/exception advice, gateway-header security and Feign header propagation.
 */
@AutoConfiguration
@EnableConfigurationProperties(PlatformSecurityProperties.class)
public class CommonAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ObjectMapper.class)
    public ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return mapper;
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @Import({GlobalExceptionHandler.class, GlobalResponseHandler.class})
    static class WebConfiguration {

        @Bean
        @RequestScope
        public MerchantContext merchantContext() {
            return new MerchantContext();
        }

        @Bean
        @ConditionalOnMissingBean(SecurityFilterChain.class)
        public SecurityFilterChain platformSecurityFilterChain(HttpSecurity http,
                                                               PlatformSecurityProperties properties,
                                                               MerchantContext merchantContext,
                                                               ObjectMapper objectMapper) {
            GatewayHeaderAuthFilter filter = new GatewayHeaderAuthFilter(properties, merchantContext, objectMapper);
            String[] publicPaths = properties.getPublicPaths().toArray(String[]::new);
            return http
                    .csrf(csrf -> csrf.disable())
                    .httpBasic(basic -> basic.disable())
                    .formLogin(form -> form.disable())
                    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
                    .authorizeHttpRequests(requests -> {
                        requests.requestMatchers("/actuator/health/**", "/actuator/info").permitAll();
                        if (publicPaths.length > 0) {
                            requests.requestMatchers(publicPaths).permitAll();
                        }
                        requests.requestMatchers("/internal/**").hasAuthority(GatewayHeaderAuthFilter.INTERNAL_AUTHORITY);
                        requests.anyRequest().authenticated();
                    })
                    .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(EntityManager.class)
    @EnableJpaAuditing(auditorAwareRef = "auditAwareImpl")
    static class JpaAuditingConfiguration {

        @Bean
        public AuditAwareImpl auditAwareImpl(MerchantContext merchantContext) {
            return new AuditAwareImpl(merchantContext);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "feign.RequestInterceptor")
    static class FeignConfiguration {

        @Bean
        public HeaderPropagationInterceptor headerPropagationInterceptor(PlatformSecurityProperties properties) {
            return new HeaderPropagationInterceptor(properties);
        }
    }
}
