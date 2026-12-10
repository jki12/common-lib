package com.jki.common.oauth;

import java.util.Set;

/**
 * 로그인한 회원. userId는 사이트의 회원 식별자이고 roles는 역할 이름이다.
 * 역할은 "ADMIN"과 "ROLE_ADMIN" 둘 다 받고 같은 권한 ROLE_ADMIN이 된다.
 */
public record OAuthLogin(String userId, Set<String> roles) {

    public OAuthLogin {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId가 비어 있습니다.");
        }
        if (roles == null) {
            throw new IllegalArgumentException("roles가 null입니다. 역할이 없으면 빈 Set을 넘깁니다.");
        }
        for (String role : roles) {
            if (role == null || role.isBlank()) {
                throw new IllegalArgumentException("비어 있는 역할 이름이 있습니다.");
            }
        }
        roles = Set.copyOf(roles);
    }
}
