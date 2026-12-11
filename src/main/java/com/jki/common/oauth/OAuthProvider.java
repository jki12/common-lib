package com.jki.common.oauth;

import java.math.BigInteger;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 기본으로 지원하는 OAuth provider. 상수 하나가 엔드포인트, 기본 scope, 응답 변환을 모두 가진다.
 * provider를 추가하려면 상수 하나와 src/test/resources/oauth/{registrationId}.json을 추가한다.
 */
public enum OAuthProvider {

    // 엔드포인트는 Spring Security에 내장되어 있다.
    // scope에서 openid를 빼야 OIDC가 아닌 OAuth2UserService 경로를 탄다.
    // https://developers.google.com/identity/openid-connect/openid-connect#an-id-tokens-payload
    GOOGLE(null, "profile,email") {
        @Override
        public OAuthUserInfo parse(Map<String, Object> attributes) {
            return new OAuthUserInfo(this,
                    text(attributes.get("sub")),
                    text(attributes.get("email")),
                    bool(attributes.get("email_verified")),
                    text(attributes.get("name")),
                    text(attributes.get("picture")));
        }
    },

    // https://discord.com/developers/docs/resources/user#user-object
    DISCORD(new Endpoints(
            "https://discord.com/api/oauth2/authorize",
            "https://discord.com/api/oauth2/token",
            "https://discord.com/api/users/@me",
            "id",
            null), "identify,email") {
        @Override
        public OAuthUserInfo parse(Map<String, Object> attributes) {
            String id = text(attributes.get("id"));
            String globalName = text(attributes.get("global_name"));
            String avatar = text(attributes.get("avatar"));
            return new OAuthUserInfo(this,
                    id,
                    text(attributes.get("email")),
                    bool(attributes.get("verified")),
                    globalName == null || globalName.isBlank() ? text(attributes.get("username")) : globalName,
                    avatar == null || avatar.isBlank()
                            ? null
                            : "https://cdn.discordapp.com/avatars/" + id + "/" + avatar + ".png");
        }
    },

    // scope 기본값이 없다. 카카오는 scope를 보내지 않으면 콘솔에서 설정한 동의항목을 쓴다.
    // 콘솔에 없는 항목을 scope로 보내면 로그인이 실패한다.
    // https://developers.kakao.com/docs/latest/ko/kakaologin/rest-api#req-user-info
    KAKAO(new Endpoints(
            "https://kauth.kakao.com/oauth/authorize",
            "https://kauth.kakao.com/oauth/token",
            "https://kapi.kakao.com/v2/user/me",
            "id",
            "client_secret_post"), null) {
        @Override
        public OAuthUserInfo parse(Map<String, Object> attributes) {
            Map<?, ?> account = map(attributes.get("kakao_account"));
            Map<?, ?> profile = map(account.get("profile"));
            return new OAuthUserInfo(this,
                    text(attributes.get("id")),
                    text(account.get("email")),
                    bool(account.get("is_email_valid")) && bool(account.get("is_email_verified")),
                    text(profile.get("nickname")),
                    text(profile.get("profile_image_url")));
        }
    };

    record Endpoints(
            String authorizationUri,
            String tokenUri,
            String userInfoUri,
            String userNameAttribute,
            String clientAuthenticationMethod) {
    }

    private final Endpoints endpoints;
    private final String defaultScope;

    OAuthProvider(Endpoints endpoints, String defaultScope) {
        this.endpoints = endpoints;
        this.defaultScope = defaultScope;
    }

    /** provider의 사용자 정보 응답을 공통 타입으로 바꾼다. 식별자가 없으면 IllegalArgumentException을 던진다. */
    public abstract OAuthUserInfo parse(Map<String, Object> attributes);

    /** application.yml의 registration 이름. 대소문자를 구분한다. */
    public String registrationId() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<OAuthProvider> find(String registrationId) {
        for (OAuthProvider provider : values()) {
            if (provider.registrationId().equals(registrationId)) {
                return Optional.of(provider);
            }
        }
        return Optional.empty();
    }

    public static OAuthProvider of(String registrationId) {
        return find(registrationId).orElseThrow(
                () -> new IllegalArgumentException("지원하지 않는 OAuth provider입니다: " + registrationId));
    }

    Endpoints endpoints() {
        return endpoints;
    }

    String defaultScope() {
        return defaultScope;
    }

    // 문자열과 정수만 값으로 본다. 객체나 배열을 문자열로 바꾸면 "{}" 같은 값이 식별자로 통과한다.
    private static String text(Object value) {
        boolean textOrInteger = value instanceof String || value instanceof Integer
                || value instanceof Long || value instanceof BigInteger;
        return textOrInteger ? String.valueOf(value) : null;
    }

    private static boolean bool(Object value) {
        return Boolean.TRUE.equals(value) || "true".equals(value);
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> map ? map : Map.of();
    }
}
