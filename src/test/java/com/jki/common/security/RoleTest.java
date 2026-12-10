package com.jki.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.jki.common.oauth.OAuthLogin;
import com.jki.common.oauth.OAuthPrincipal;
import com.jki.common.oauth.OAuthProvider;
import com.jki.common.oauth.OAuthUserInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.core.GrantedAuthority;

class RoleTest {

    // 이름은 DB에 저장되고 순서는 상하 관계다. 둘 중 하나라도 바뀌면 이 테스트가 실패해야 한다.
    @Test
    void namesAndOrderAreFixed() {
        assertThat(Role.values()).extracting(Role::name).containsExactly("USER", "ADMIN", "SUPER_ADMIN");
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void loginWithARoleGrantsExactlyThatAuthority(Role role) {
        OAuthLogin login = new OAuthLogin("member-1", role);
        OAuthPrincipal principal =
                new OAuthPrincipal(new OAuthUserInfo(OAuthProvider.KAKAO, "7", null, false, null, null), login);

        assertThat(login.roles()).containsExactly(role.name());
        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_" + role.name());
    }

    @Test
    void loginRejectsNullRole() {
        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthLogin("member-1", (Role) null));
    }

    @Test
    void loginWithARoleStillRejectsEmptyUserId() {
        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthLogin(" ", Role.USER));
    }
}
