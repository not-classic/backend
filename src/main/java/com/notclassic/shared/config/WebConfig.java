package com.notclassic.shared.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.filter.ShallowEtagHeaderFilter;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

@Configuration
public class WebConfig {

    /** Lectures publiques mises en cache (ENF-03). Un motif servlet « /x/* » couvre toute la sous-arborescence. */
    static final String[] PUBLIC_READ_PATTERNS = {"/api/v1/catalog/*", "/api/v1/home", "/api/v1/content/*",
            "/api/v1/studio/*", "/api/v1/designs", "/api/v1/events", "/api/v1/events/*"};

    /** Langue de la requête via Accept-Language ; français par défaut (ENF-10). */
    @Bean
    LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setSupportedLocales(List.of(Locale.FRENCH, Locale.ENGLISH));
        resolver.setDefaultLocale(Locale.FRENCH);
        return resolver;
    }

    /** ETag faible calculé sur le corps : 304 Not Modified si le client a déjà la même version. */
    @Bean
    FilterRegistrationBean<ShallowEtagHeaderFilter> etagFilter() {
        FilterRegistrationBean<ShallowEtagHeaderFilter> bean = new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
        bean.addUrlPatterns(PUBLIC_READ_PATTERNS);
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        return bean;
    }

    @Bean
    FilterRegistrationBean<PublicCacheFilter> publicCacheFilter() {
        FilterRegistrationBean<PublicCacheFilter> bean = new FilterRegistrationBean<>(new PublicCacheFilter());
        bean.addUrlPatterns(PUBLIC_READ_PATTERNS);
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return bean;
    }

    /**
     * Cache court (60 s navigateur/CDN) + revalidation ; la réponse varie selon la langue.
     * Posé avant la chaîne de sécurité : Spring Security ne remplace pas un Cache-Control déjà présent.
     */
    static class PublicCacheFilter extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                        @NonNull FilterChain chain) throws ServletException, IOException {
            if ("GET".equals(request.getMethod())) {
                response.setHeader(HttpHeaders.CACHE_CONTROL, "public, max-age=60, stale-while-revalidate=300");
                response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT_LANGUAGE);
            }
            chain.doFilter(request, response);
        }
    }
}
