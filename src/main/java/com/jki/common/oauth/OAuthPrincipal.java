package com.jki.common.oauth;

import java.io.Serializable;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.OAuth2User;

/**
 * 로그인한 사용자. 컨트롤러에서 @AuthenticationPrincipal OAuthPrincipal로 받는다.
 * OAuth를 거치지 않는 로그인(개발용 로그인, 테스트)은 사이트가 new OAuthPrincipal(login)으로 직접 만든다.
 * 역할은 로그인 시점의 값이다. 회원의 역할을 바꾼 것을 바로 반영하려면 OAuthLoginReloader 빈을 등록한다.
 */
public final class OAuthPrincipal implements OAuth2User, Serializable {

    private static final long serialVersionUID = 1L;
    private static final String ROLE_PREFIX = "ROLE_";

    private final String userId;
    private final OAuthUserInfo info;
    private final Set<SimpleGrantedAuthority> authorities;

    /** OAuth로 로그인한 사용자. */
    public OAuthPrincipal(OAuthUserInfo info, OAuthLogin login) {
        this(login, required(info, "info"));
    }

    /** OAuth를 거치지 않고 로그인한 사용자. info()는 null이다. */
    public OAuthPrincipal(OAuthLogin login) {
        this(login, null);
    }

    private OAuthPrincipal(OAuthLogin login, OAuthUserInfo info) {
        this.userId = required(login, "login").userId();
        this.info = info;
        this.authorities = login.roles().stream()
                .map(role -> role.startsWith(ROLE_PREFIX) ? role : ROLE_PREFIX + role)
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** 같은 회원의 역할만 바꾼 principal. */
    OAuthPrincipal with(OAuthLogin login) {
        return new OAuthPrincipal(login, info);
    }

    public String userId() {
        return userId;
    }

    /** provider가 준 사용자 정보. OAuth를 거치지 않은 로그인이면 null이다. */
    public OAuthUserInfo info() {
        return info;
    }

    @Override
    public String getName() {
        return userId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    // provider의 원본 응답은 세션에 담지 않는다. 필요한 값은 info()에 있다.
    @Override
    public Map<String, Object> getAttributes() {
        return Map.of();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof OAuthPrincipal principal && userId.equals(principal.userId);
    }

    @Override
    public int hashCode() {
        return userId.hashCode();
    }

    // 이메일과 이름은 로그에 남지 않게 뺀다.
    @Override
    public String toString() {
        return "OAuthPrincipal[userId=" + userId + ", provider=" + (info == null ? "none" : info.provider()) + "]";
    }

    private static <T> T required(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + "이 null입니다.");
        }
        return value;
    }
}
