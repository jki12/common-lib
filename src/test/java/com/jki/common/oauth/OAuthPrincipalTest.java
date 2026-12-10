package com.jki.common.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.GrantedAuthority;

class OAuthPrincipalTest {

    private static final OAuthUserInfo INFO =
            new OAuthUserInfo(OAuthProvider.KAKAO, "7", "secret@example.com", true, "홍길동", null);

    private static Set<String> authorities(String... roles) {
        OAuthPrincipal principal = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Set.of(roles)));
        Set<String> names = new HashSet<>();
        for (GrantedAuthority authority : principal.getAuthorities()) {
            names.add(authority.getAuthority());
        }
        return names;
    }

    // --- OAuthLogin 입력 검증

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void rejectsEmptyUserId(String userId) {
        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthLogin(userId, Set.of()));
    }

    @Test
    void rejectsNullRoles() {
        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthLogin("member-1", (Set<String>) null));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void rejectsEmptyRoleName(String role) {
        Set<String> roles = new HashSet<>();
        roles.add("USER");
        roles.add(role);

        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthLogin("member-1", roles));
    }

    @Test
    void laterChangesToTheRoleSetDoNotLeakIn() {
        Set<String> roles = new HashSet<>(Set.of("USER"));
        OAuthLogin login = new OAuthLogin("member-1", roles);

        roles.add("ADMIN");

        assertThat(login.roles()).containsExactly("USER");
    }

    // --- 역할에서 권한으로

    @Test
    void noRolesMeansNoAuthorities() {
        assertThat(authorities()).isEmpty();
    }

    @Test
    void addsRolePrefix() {
        assertThat(authorities("USER", "ADMIN")).containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN");
    }

    @Test
    void doesNotDoubleThePrefix() {
        assertThat(authorities("ROLE_ADMIN")).containsExactly("ROLE_ADMIN");
    }

    @Test
    void prefixedAndPlainNamesOfOneRoleCollapse() {
        assertThat(authorities("ADMIN", "ROLE_ADMIN")).containsExactly("ROLE_ADMIN");
    }

    @Test
    void prefixCheckIsCaseSensitive() {
        assertThat(authorities("role_admin")).containsExactly("ROLE_role_admin");
    }

    // --- principal

    @Test
    void nameIsTheSiteUserId() {
        OAuthPrincipal principal = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Set.of("USER")));

        assertThat(principal.getName()).isEqualTo("member-1");
        assertThat(principal.userId()).isEqualTo("member-1");
        assertThat(principal.info()).isEqualTo(INFO);
    }

    @Test
    void authoritiesCannotBeModified() {
        OAuthPrincipal principal = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Set.of("USER")));

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> principal.getAuthorities().clear());
    }

    @Test
    void survivesSessionSerialization() throws Exception {
        OAuthPrincipal principal = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Set.of("USER", "ADMIN")));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(principal);
        }
        OAuthPrincipal restored;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            restored = (OAuthPrincipal) in.readObject();
        }

        assertThat(restored.userId()).isEqualTo("member-1");
        assertThat(restored.info()).isEqualTo(INFO);
        assertThat(restored.getAuthorities()).hasToString(principal.getAuthorities().toString());
        assertThat(restored).isEqualTo(principal);
    }

    @Test
    void sameUserIdIsTheSamePrincipal() {
        OAuthPrincipal first = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Set.of("USER")));
        OAuthPrincipal second = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Set.of("ADMIN")));
        OAuthPrincipal other = new OAuthPrincipal(INFO, new OAuthLogin("member-2", Set.of("USER")));

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second).isNotEqualTo(other);
    }

    @Test
    void toStringLeavesOutEmailAndName() {
        OAuthPrincipal principal = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Set.of("USER")));

        assertThat(principal.toString()).contains("member-1").doesNotContain("secret@example.com", "홍길동");
    }
}
