package com.jki.common.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;

class OAuthUserServiceTest {

    private final List<OAuthUserInfo> handled = new ArrayList<>();

    private static OAuth2UserRequest request(String registrationId) {
        ClientRegistration registration = ClientRegistration.withRegistrationId(registrationId)
                .clientId("client")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("https://provider.example/authorize")
                .tokenUri("https://provider.example/token")
                .build();
        OAuth2AccessToken token = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "token", Instant.now(), Instant.now().plusSeconds(60));
        return new OAuth2UserRequest(registration, token);
    }

    private static OAuth2User providerUser(Map<String, Object> attributes) {
        return new OAuth2User() {
            @Override
            public Map<String, Object> getAttributes() {
                return attributes;
            }

            @Override
            public Collection<? extends GrantedAuthority> getAuthorities() {
                return List.of();
            }

            @Override
            public String getName() {
                return "provider-user";
            }
        };
    }

    private OAuthUserService service(Map<String, Object> providerResponse, OAuthLoginHandler handler) {
        return new OAuthUserService(request -> providerUser(providerResponse), info -> {
            handled.add(info);
            return handler.onLogin(info);
        });
    }

    @Test
    void returnsPrincipalBuiltFromTheHandlersAnswer() {
        OAuthUserService service = service(
                Map.of("id", "7", "username", "nelly"), info -> new OAuthLogin("member-1", Set.of("ADMIN")));

        OAuth2User user = service.loadUser(request("discord"));

        assertThat(user).isInstanceOf(OAuthPrincipal.class);
        assertThat(user.getName()).isEqualTo("member-1");
        assertThat(user.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
        assertThat(handled).containsExactly(new OAuthUserInfo(OAuthProvider.DISCORD, "7", null, false, "nelly", null));
    }

    @Test
    void unsupportedProviderFailsAsLoginErrorWithoutCallingHandler() {
        OAuthUserService service = service(Map.of("id", "7"), info -> new OAuthLogin("member-1", Set.of()));

        assertThatExceptionOfType(OAuth2AuthenticationException.class)
                .isThrownBy(() -> service.loadUser(request("naver")));
        assertThat(handled).isEmpty();
    }

    @Test
    void responseWithoutIdFailsAsLoginErrorWithoutCallingHandler() {
        OAuthUserService service = service(Map.of("email", "a@b.c"), info -> new OAuthLogin("member-1", Set.of()));

        assertThatExceptionOfType(OAuth2AuthenticationException.class)
                .isThrownBy(() -> service.loadUser(request("kakao")));
        assertThat(handled).isEmpty();
    }

    @Test
    void springRejectingTheResponseAlsoFailsAsLoginError() {
        OAuthUserService service = new OAuthUserService(
                request -> {
                    throw new IllegalArgumentException("Attribute value for 'id' cannot be null");
                },
                info -> {
                    handled.add(info);
                    return new OAuthLogin("member-1", Set.of());
                });

        assertThatExceptionOfType(OAuth2AuthenticationException.class)
                .isThrownBy(() -> service.loadUser(request("kakao")));
        assertThat(handled).isEmpty();
    }

    @Test
    void handlerReturningNullIsReportedAsAHandlerBug() {
        OAuthUserService service = service(Map.of("id", "7"), info -> null);

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> service.loadUser(request("kakao")));
    }

    @Test
    void handlerCanBlockLoginWithAnAuthenticationException() {
        LockedException blocked = new LockedException("blocked");
        OAuthUserService service = service(Map.of("id", "7"), info -> {
            throw blocked;
        });

        assertThatThrownBy(() -> service.loadUser(request("kakao"))).isSameAs(blocked);
    }

    @Test
    void handlerFailureIsNotSwallowed() {
        IllegalStateException databaseDown = new IllegalStateException("db down");
        OAuthUserService service = service(Map.of("id", "7"), info -> {
            throw databaseDown;
        });

        assertThatThrownBy(() -> service.loadUser(request("kakao"))).isSameAs(databaseDown);
    }
}
