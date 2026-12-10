package com.jki.common.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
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

    @Test
    void leavesOpenIdOfOtherProvidersAlone() {
        withHandler.withBean(ClientRegistrationRepository.class, () -> registration("okta", "openid"))
                .run(context -> assertThat(context).hasNotFailed());
    }
}
