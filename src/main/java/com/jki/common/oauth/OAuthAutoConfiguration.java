package com.jki.common.oauth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.user.OAuth2User;

/** 사이트가 OAuthLoginHandler 빈을 등록했을 때만 동작한다. */
@AutoConfiguration
@ConditionalOnClass(OAuth2UserService.class)
@ConditionalOnBean(OAuthLoginHandler.class)
public class OAuthAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OAuthAutoConfiguration.class);

    @Bean
    OAuth2UserService<OAuth2UserRequest, OAuth2User> oAuthUserService(
            OAuthLoginHandler handler, ObjectProvider<ClientRegistrationRepository> registrations) {
        registrations.ifAvailable(OAuthAutoConfiguration::rejectOpenIdScope);
        DefaultOAuth2UserService userService = new DefaultOAuth2UserService();
        userService.setRestOperations(OAuthHttp.userInfo(OAuthHttp.CONNECT_TIMEOUT, OAuthHttp.READ_TIMEOUT));
        return new OAuthUserService(userService, handler);
    }

    // Spring Security가 이 타입의 빈을 찾아 인가 코드를 토큰으로 바꿀 때 쓴다.
    @Bean
    @ConditionalOnMissingBean
    OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> oAuthTokenClient() {
        return OAuthHttp.tokenClient(OAuthHttp.CONNECT_TIMEOUT, OAuthHttp.READ_TIMEOUT);
    }

    // scope에 openid가 있으면 Spring Security가 OIDC 경로로 보내서 OAuthLoginHandler가 호출되지 않는다.
    // 에러 없이 로그인만 되므로 시작할 때 막는다.
    private static void rejectOpenIdScope(ClientRegistrationRepository repository) {
        if (!(repository instanceof Iterable<?> registrations)) {
            log.warn("{}는 등록 목록을 주지 않아 openid scope 검사를 건너뜁니다. "
                    + "scope에 openid가 있으면 OAuthLoginHandler가 호출되지 않습니다.", repository.getClass().getName());
            return;
        }
        for (Object item : registrations) {
            if (item instanceof ClientRegistration registration
                    && OAuthProvider.find(registration.getRegistrationId()).isPresent()
                    && registration.getScopes() != null
                    && registration.getScopes().contains("openid")) {
                throw new IllegalStateException(
                        "spring.security.oauth2.client.registration." + registration.getRegistrationId()
                                + ".scope에서 openid를 빼야 합니다. OpenID Connect 로그인은 지원하지 않습니다.");
            }
        }
    }
}
