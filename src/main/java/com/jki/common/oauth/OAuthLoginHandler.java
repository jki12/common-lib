package com.jki.common.oauth;

/**
 * OAuth 로그인이 성공하면 호출된다. 사이트가 구현해서 빈으로 등록한다.
 * 회원을 찾거나 새로 만들고, 그 회원의 식별자와 역할을 돌려준다.
 * 로그인을 막으려면 AuthenticationException을 던진다.
 */
public interface OAuthLoginHandler {

    OAuthLogin onLogin(OAuthUserInfo info);
}
