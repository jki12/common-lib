package com.jki.common.oauth;

import java.io.Serializable;

/**
 * provider가 준 사용자 정보. providerId 외의 값은 null일 수 있다.
 * 회원은 provider와 providerId의 조합으로 식별한다. 이메일은 바뀌거나 없을 수 있다.
 */
public record OAuthUserInfo(
        OAuthProvider provider,
        String providerId,
        String email,
        boolean emailVerified,
        String name,
        String imageUrl) implements Serializable {

    public OAuthUserInfo {
        if (provider == null) {
            throw new IllegalArgumentException("provider가 없습니다.");
        }
        if (providerId == null || providerId.isBlank()) {
            throw new IllegalArgumentException(provider + " 응답에 사용자 식별자가 없습니다.");
        }
        email = blankToNull(email);
        name = blankToNull(name);
        imageUrl = blankToNull(imageUrl);
        emailVerified = emailVerified && email != null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
