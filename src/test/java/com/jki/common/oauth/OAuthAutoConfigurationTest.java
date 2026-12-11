package com.jki.common.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.OAuth2ClientCredentialsGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

class OAuthAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OAuthAutoConfiguration.class));

    private final ApplicationContextRunner withHandler =
            runner.withBean(OAuthLoginHandler.class, () -> info -> new OAuthLogin("member-1", Set.of()));

    private static ClientRegistrationRepository registration(String registrationId, String... scopes) {
        return new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId(registrationId)
                .clientId("client")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("https://provider.example/authorize")
                .tokenUri("https://provider.example/token")
                .jwkSetUri("https://provider.example/keys")
                .userInfoUri("https://provider.example/me")
                .userNameAttributeName("sub")
                .scope(scopes)
                .build());
    }

    @Test
    void doesNothingWithoutAHandler() {
        runner.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(OAuth2UserService.class));
    }

    @Test
    void registersUserServiceWhenTheSiteHasAHandler() {
        withHandler.run(context -> assertThat(context).hasSingleBean(OAuth2UserService.class));
    }

    @Test
    void doesNothingWhenSpringSecurityIsAbsent() {
        withHandler.withClassLoader(new FilteredClassLoader(OAuth2UserService.class))
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean("oAuthUserService"));
    }

    // --- 토큰 클라이언트

    private static final OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> SITE_TOKEN_CLIENT =
            request -> null;

    @Configuration(proxyBeanMethods = false)
    static class SiteTokenClient {
        @Bean
        OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> siteTokenClient() {
            return SITE_TOKEN_CLIENT;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class SiteClientCredentialsClient {
        @Bean
        OAuth2AccessTokenResponseClient<OAuth2ClientCredentialsGrantRequest> siteClientCredentialsClient() {
            return request -> null;
        }
    }

    @Test
    void registersTokenClientWhenTheSiteHasAHandler() {
        withHandler.run(context -> assertThat(context).hasBean("oAuthTokenClient"));
    }

    @Test
    void registersNoTokenClientWithoutAHandler() {
        runner.run(context -> assertThat(context).doesNotHaveBean(OAuth2AccessTokenResponseClient.class));
    }

    @Test
    void sitesOwnTokenClientReplacesOurs() {
        withHandler.withUserConfiguration(SiteTokenClient.class).run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean("oAuthTokenClient");
            assertThat(context.getBean(OAuth2AccessTokenResponseClient.class)).isSameAs(SITE_TOKEN_CLIENT);
        });
    }

    // 다른 grant type의 클라이언트가 있다고 로그인용 클라이언트가 빠지면 시간 제한 없이 돌게 된다.
    @Test
    void sitesClientForAnotherGrantTypeDoesNotReplaceOurs() {
        withHandler.withUserConfiguration(SiteClientCredentialsClient.class)
                .run(context -> assertThat(context).hasNotFailed().hasBean("oAuthTokenClient"));
    }

    // --- openid

    @Test
    void refusesToStartWhenASupportedProviderRequestsOpenId() {
        withHandler.withBean(ClientRegistrationRepository.class, () -> registration("google", "openid", "email"))
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .hasRootCauseInstanceOf(IllegalStateException.class));
    }

    @Test
    void startsWhenASupportedProviderDoesNotRequestOpenId() {
        withHandler.withBean(ClientRegistrationRepository.class, () -> registration("google", "profile", "email"))
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void startsWhenAProviderHasNoScopeAtAll() {
        withHandler.withBean(ClientRegistrationRepository.class, () -> registration("kakao"))
                .run(context -> assertThat(context).hasNotFailed());
    }

    // 목록을 주지 않는 저장소는 검사할 수 없다. 조용히 넘어가지 않고 알린다.
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void warnsWhenTheRegistrationsCannotBeListed(CapturedOutput output) {
        ClientRegistrationRepository lookupOnly = registrationId -> null;

        withHandler.withBean(ClientRegistrationRepository.class, () -> lookupOnly)
                .run(context -> assertThat(context).hasNotFailed());

        assertThat(output).contains("openid scope 검사를 건너뜁니다");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void doesNotWarnWhenTheRegistrationsCanBeListed(CapturedOutput output) {
        withHandler.withBean(ClientRegistrationRepository.class, () -> registration("google", "profile"))
                .run(context -> assertThat(context).hasNotFailed());

        assertThat(output).doesNotContain("openid scope 검사를 건너뜁니다");
    }

    @Test
    void leavesOpenIdOfOtherProvidersAlone() {
        withHandler.withBean(ClientRegistrationRepository.class, () -> registration("okta", "openid"))
                .run(context -> assertThat(context).hasNotFailed());
    }
}
