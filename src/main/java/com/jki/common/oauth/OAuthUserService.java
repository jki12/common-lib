package com.jki.common.oauth;

import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;

final class OAuthUserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    private final OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate;
    private final OAuthLoginHandler handler;

    OAuthUserService(OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate, OAuthLoginHandler handler) {
        this.delegate = delegate;
        this.handler = handler;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        OAuthUserInfo info;
        try {
            // 응답에 식별자가 없으면 Spring Security도 여기서 IllegalArgumentException을 던진다.
            OAuth2User user = delegate.loadUser(request);
            info = OAuthProvider.of(request.getClientRegistration().getRegistrationId())
                    .parse(user.getAttributes());
        } catch (IllegalArgumentException e) {
            // 로그인 실패로 처리되게 한다. 그대로 두면 500 응답이 된다.
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("invalid_user_info_response", e.getMessage(), null), e);
        }
        OAuthLogin login = handler.onLogin(info);
        if (login == null) {
            throw new IllegalStateException(handler.getClass().getName() + ".onLogin이 null을 반환했습니다.");
        }
        return new OAuthPrincipal(info, login);
    }
}
