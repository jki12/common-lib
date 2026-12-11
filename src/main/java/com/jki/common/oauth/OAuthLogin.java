package com.jki.common.oauth;

import com.jki.common.security.Role;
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
            if (role == null || role.isBlank() || role.equals(OAuthPrincipal.ROLE_PREFIX)) {
                throw new IllegalArgumentException("비어 있는 역할 이름이 있습니다.");
            }
            // 받아 주면 "ROLE_ ADMIN"처럼 어떤 규칙과도 맞지 않는 권한이 조용히 생긴다.
            if (!role.equals(role.strip())) {
                throw new IllegalArgumentException("역할 이름 앞뒤에 공백이 있습니다: '" + role + "'");
            }
        }
        roles = Set.copyOf(roles);
    }

    /** 기본 역할 하나를 가진 회원. 높은 역할이 낮은 역할을 포함하므로 하나면 된다. */
    public OAuthLogin(String userId, Role role) {
        this(userId, Set.of(nameOf(role)));
    }

    private static String nameOf(Role role) {
        if (role == null) {
            throw new IllegalArgumentException("role이 null입니다.");
        }
        return role.name();
    }
}
