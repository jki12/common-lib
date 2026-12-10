package com.jki.common.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class OAuthProviderDefaultsTest {

    private static final String CLIENT = "spring.security.oauth2.client.";

    private static ConfigurableEnvironment environment(Map<String, Object> siteProperties) {
        ConfigurableEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addFirst(new MapPropertySource("site", siteProperties));
        return environment;
    }

    private static ConfigurableEnvironment processed(Map<String, Object> siteProperties) {
        ConfigurableEnvironment environment = environment(siteProperties);
        new OAuthProviderDefaults().postProcessEnvironment(environment, new SpringApplication());
        return environment;
    }

    @Test
    void addsNothingWithoutClientId() {
        ConfigurableEnvironment environment = processed(Map.of("server.port", "8080"));

        assertThat(environment.getPropertySources().contains(OAuthProviderDefaults.PROPERTY_SOURCE_NAME)).isFalse();
        assertThat(environment.getProperty(CLIENT + "provider.kakao.token-uri")).isNull();
    }

    @Test
    void clientSecretAloneDoesNotCount() {
        ConfigurableEnvironment environment = processed(Map.of(CLIENT + "registration.kakao.client-secret", "s"));

        assertThat(environment.getProperty(CLIENT + "provider.kakao.token-uri")).isNull();
    }

    @Test
    void fillsKakaoFromClientIdAlone() {
        ConfigurableEnvironment environment = processed(Map.of(CLIENT + "registration.kakao.client-id", "id"));

        assertThat(environment.getProperty(CLIENT + "registration.kakao.authorization-grant-type"))
                .isEqualTo("authorization_code");
        assertThat(environment.getProperty(CLIENT + "registration.kakao.redirect-uri"))
                .isEqualTo("{baseUrl}/login/oauth2/code/{registrationId}");
        assertThat(environment.getProperty(CLIENT + "registration.kakao.client-authentication-method"))
                .isEqualTo("client_secret_post");
        assertThat(environment.getProperty(CLIENT + "provider.kakao.authorization-uri"))
                .isEqualTo("https://kauth.kakao.com/oauth/authorize");
        assertThat(environment.getProperty(CLIENT + "provider.kakao.token-uri"))
                .isEqualTo("https://kauth.kakao.com/oauth/token");
        assertThat(environment.getProperty(CLIENT + "provider.kakao.user-info-uri"))
                .isEqualTo("https://kapi.kakao.com/v2/user/me");
        assertThat(environment.getProperty(CLIENT + "provider.kakao.user-name-attribute")).isEqualTo("id");
        assertThat(environment.getProperty(CLIENT + "registration.kakao.scope")).isNull();
    }

    @Test
    void fillsDiscordFromClientIdAlone() {
        ConfigurableEnvironment environment = processed(Map.of(CLIENT + "registration.discord.client-id", "id"));

        assertThat(environment.getProperty(CLIENT + "registration.discord.scope")).isEqualTo("identify,email");
        assertThat(environment.getProperty(CLIENT + "provider.discord.authorization-uri"))
                .isEqualTo("https://discord.com/api/oauth2/authorize");
        assertThat(environment.getProperty(CLIENT + "provider.discord.token-uri"))
                .isEqualTo("https://discord.com/api/oauth2/token");
        assertThat(environment.getProperty(CLIENT + "provider.discord.user-info-uri"))
                .isEqualTo("https://discord.com/api/users/@me");
        assertThat(environment.getProperty(CLIENT + "provider.discord.user-name-attribute")).isEqualTo("id");
        assertThat(environment.getProperty(CLIENT + "registration.discord.client-authentication-method")).isNull();
    }

    @Test
    void googleGetsOnlyTheScope() {
        ConfigurableEnvironment environment = processed(Map.of(CLIENT + "registration.google.client-id", "id"));

        assertThat(environment.getProperty(CLIENT + "registration.google.scope")).isEqualTo("profile,email");
        assertThat(environment.getProperty(CLIENT + "provider.google.token-uri")).isNull();
        assertThat(environment.getProperty(CLIENT + "registration.google.redirect-uri")).isNull();
    }

    @Test
    void oneProvidersClientIdDoesNotFillTheOthers() {
        ConfigurableEnvironment environment = processed(Map.of(CLIENT + "registration.kakao.client-id", "id"));

        assertThat(environment.getProperty(CLIENT + "provider.discord.token-uri")).isNull();
        assertThat(environment.getProperty(CLIENT + "registration.google.scope")).isNull();
    }

    @Test
    void siteValuesWinOverDefaults() {
        ConfigurableEnvironment environment = processed(Map.of(
                CLIENT + "registration.kakao.client-id", "id",
                CLIENT + "provider.kakao.token-uri", "http://localhost:9999/token",
                CLIENT + "registration.google.client-id", "id",
                CLIENT + "registration.google.scope", "email"));

        assertThat(environment.getProperty(CLIENT + "provider.kakao.token-uri")).isEqualTo("http://localhost:9999/token");
        assertThat(environment.getProperty(CLIENT + "registration.google.scope")).isEqualTo("email");
        assertThat(environment.getProperty(CLIENT + "provider.kakao.user-info-uri"))
                .isEqualTo("https://kapi.kakao.com/v2/user/me");
    }

    @Test
    void seesClientIdWrittenInCamelCase() {
        ConfigurableEnvironment environment = processed(Map.of(CLIENT + "registration.kakao.clientId", "id"));

        assertThat(environment.getProperty(CLIENT + "provider.kakao.token-uri"))
                .isEqualTo("https://kauth.kakao.com/oauth/token");
    }

    @Test
    void seesClientIdGivenAsEnvironmentVariable() {
        ConfigurableEnvironment environment = environment(Map.of());
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                Map.of("SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTID", "id")));

        new OAuthProviderDefaults().postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty(CLIENT + "provider.kakao.token-uri"))
                .isEqualTo("https://kauth.kakao.com/oauth/token");
    }

    @Test
    void runningTwiceKeepsOnePropertySource() {
        ConfigurableEnvironment environment = environment(Map.of(CLIENT + "registration.kakao.client-id", "id"));
        OAuthProviderDefaults defaults = new OAuthProviderDefaults();

        defaults.postProcessEnvironment(environment, new SpringApplication());
        defaults.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getPropertySources().stream()
                .filter(source -> source.getName().equals(OAuthProviderDefaults.PROPERTY_SOURCE_NAME)))
                .hasSize(1);
    }

    @Configuration(proxyBeanMethods = false)
    static class EmptyApplication {
    }

    // spring.factories에 등록되어 있고, application.yml을 읽은 뒤에 실행되는지 확인한다.
    @Test
    void runsInARealApplicationAfterConfigFilesAreLoaded() {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(EmptyApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.config.additional-location=classpath:/oauth/site-kakao.yml")) {
            assertThat(context.getEnvironment().getProperty(CLIENT + "registration.kakao.client-id"))
                    .isEqualTo("from-yml");
            assertThat(context.getEnvironment().getProperty(CLIENT + "provider.kakao.token-uri"))
                    .isEqualTo("https://kauth.kakao.com/oauth/token");
        }
    }
}
