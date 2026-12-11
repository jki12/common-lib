package com.jki.common.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import com.jki.common.security.Role;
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

    // 받아 주면 어떤 규칙과도 맞지 않는 권한이 조용히 생긴다.
    @ParameterizedTest
    @ValueSource(strings = {" ADMIN", "ADMIN ", "\tADMIN", "ADMIN\n", "ROLE_", "ROLE_ ", " ROLE_ADMIN"})
    void rejectsRoleNameWithSurroundingWhitespaceOrOnlyThePrefix(String role) {
        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthLogin("member-1", Set.of(role)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"A", "ROLE_A", "SUPER ADMIN", "관리자"})
    void acceptsShortAndUnusualRoleNames(String role) {
        assertThat(new OAuthLogin("member-1", Set.of(role)).roles()).containsExactly(role);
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

    @Test
    void rejectsNullLogin() {
        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthPrincipal(INFO, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthPrincipal(null));
    }

    // info 없이 만들려면 인자 하나짜리 생성자를 쓴다. 실수로 null이 넘어온 것과 구분한다.
    @Test
    void rejectsNullInfoWhereInfoIsExpected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new OAuthPrincipal(null, new OAuthLogin("member-1", Set.of())));
    }

    // --- OAuth를 거치지 않은 로그인

    @Test
    void loginWithoutAProviderHasUserIdAndRolesButNoInfo() {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin("member-1", Role.ADMIN));

        assertThat(principal.userId()).isEqualTo("member-1");
        assertThat(principal.getName()).isEqualTo("member-1");
        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
        assertThat(principal.info()).isNull();
        assertThat(principal.getAttributes()).isEmpty();
    }

    @Test
    void loginWithoutAProviderCanHaveNoRoles() {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin("member-1", Set.of()));

        assertThat(principal.getAuthorities()).isEmpty();
    }

    @Test
    void loginWithoutAProviderPrintsWithoutFailing() {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin("member-1", Role.USER));

        assertThat(principal.toString()).contains("member-1", "none");
    }

    @Test
    void loginWithoutAProviderSurvivesSessionSerialization() throws Exception {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin("member-1", Role.ADMIN));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(principal);
        }
        OAuthPrincipal restored;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            restored = (OAuthPrincipal) in.readObject();
        }

        assertThat(restored.userId()).isEqualTo("member-1");
        assertThat(restored.info()).isNull();
        assertThat(restored.getAuthorities()).hasToString(principal.getAuthorities().toString());
        assertThat(restored).isEqualTo(principal);
    }

    // 같은 회원이 OAuth로 들어오든 개발용 로그인으로 들어오든 같은 사람이다.
    @Test
    void sameMemberIsTheSamePrincipalHoweverTheyLoggedIn() {
        OAuthPrincipal viaProvider = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Set.of("USER")));
        OAuthPrincipal withoutProvider = new OAuthPrincipal(new OAuthLogin("member-1", Role.USER));
        OAuthPrincipal other = new OAuthPrincipal(new OAuthLogin("member-2", Role.USER));

        assertThat(withoutProvider).isEqualTo(viaProvider).hasSameHashCodeAs(viaProvider).isNotEqualTo(other);
        assertThat(viaProvider).isEqualTo(withoutProvider);
    }
}
