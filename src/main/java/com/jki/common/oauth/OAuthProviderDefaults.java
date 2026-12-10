package com.jki.common.oauth;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * client-id를 설정한 provider의 나머지 OAuth 설정을 기본값으로 채운다.
 * 가장 낮은 우선순위로 넣어서 사이트가 같은 키를 쓰면 사이트 값이 이긴다.
 * 넣은 값은 /actuator/env의 jkiOAuthDefaults에서 볼 수 있다.
 */
public class OAuthProviderDefaults implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "jkiOAuthDefaults";
    private static final String PREFIX = "spring.security.oauth2.client.";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Binder binder = Binder.get(environment);
        Map<String, Object> defaults = new LinkedHashMap<>();
        for (OAuthProvider provider : OAuthProvider.values()) {
            String id = provider.registrationId();
            String registration = PREFIX + "registration." + id + ".";
            // client-id가 없는 provider에 값을 넣으면 Spring Boot가 "client id가 비어 있다"며 시작하지 못한다.
            if (!binder.bind(registration + "client-id", String.class).isBound()) {
                continue;
            }
            if (provider.defaultScope() != null) {
                defaults.put(registration + "scope", provider.defaultScope());
            }
            OAuthProvider.Endpoints endpoints = provider.endpoints();
            if (endpoints == null) {
                continue;
            }
            defaults.put(registration + "authorization-grant-type", "authorization_code");
            defaults.put(registration + "redirect-uri", "{baseUrl}/login/oauth2/code/{registrationId}");
            if (endpoints.clientAuthenticationMethod() != null) {
                defaults.put(registration + "client-authentication-method", endpoints.clientAuthenticationMethod());
            }
            String providerPrefix = PREFIX + "provider." + id + ".";
            defaults.put(providerPrefix + "authorization-uri", endpoints.authorizationUri());
            defaults.put(providerPrefix + "token-uri", endpoints.tokenUri());
            defaults.put(providerPrefix + "user-info-uri", endpoints.userInfoUri());
            defaults.put(providerPrefix + "user-name-attribute", endpoints.userNameAttribute());
        }
        if (!defaults.isEmpty()) {
            environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, defaults));
        }
    }

    // application.yml을 읽은 뒤에 실행되어야 client-id를 볼 수 있다.
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
