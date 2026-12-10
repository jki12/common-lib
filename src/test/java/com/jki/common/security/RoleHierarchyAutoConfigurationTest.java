package com.jki.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class RoleHierarchyAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RoleHierarchyAutoConfiguration.class));

    private static Set<String> reachable(RoleHierarchy hierarchy, String... authorities) {
        List<SimpleGrantedAuthority> held = List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList();
        return hierarchy.getReachableGrantedAuthorities(held).stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "ROLE_USER        | ROLE_USER",
        "ROLE_ADMIN       | ROLE_ADMIN,ROLE_USER",
        "ROLE_SUPER_ADMIN | ROLE_SUPER_ADMIN,ROLE_ADMIN,ROLE_USER",
        // 기본 역할이 아닌 이름은 계층 밖이다. 비로그인 권한도 마찬가지다.
        "ROLE_GUEST       | ROLE_GUEST",
        "ROLE_ANONYMOUS   | ROLE_ANONYMOUS"
    })
    void higherRoleIncludesEveryLowerRoleAndNothingAbove(String held, String expected) {
        runner.run(context -> assertThat(reachable(context.getBean(RoleHierarchy.class), held))
                .containsExactlyInAnyOrder(expected.split(",")));
    }

    @Test
    void roleOutsideTheDefaultsIncludesNothingElse() {
        runner.run(context -> assertThat(reachable(context.getBean(RoleHierarchy.class), "ROLE_MANAGER"))
                .containsExactly("ROLE_MANAGER"));
    }

    @Test
    void noRoleIncludesNothing() {
        runner.run(context -> assertThat(reachable(context.getBean(RoleHierarchy.class))).isEmpty());
    }

    @Test
    void nameWithoutRolePrefixIsNotPartOfTheHierarchy() {
        runner.run(context -> assertThat(reachable(context.getBean(RoleHierarchy.class), "ADMIN"))
                .containsExactly("ADMIN"));
    }

    @Test
    void lowercaseNameIsNotPartOfTheHierarchy() {
        runner.run(context -> assertThat(reachable(context.getBean(RoleHierarchy.class), "ROLE_admin"))
                .containsExactly("ROLE_admin"));
    }

    @Test
    void sitesOwnHierarchyReplacesTheDefault() {
        RoleHierarchy sites = RoleHierarchyImpl.withDefaultRolePrefix().role("OWNER").implies("STAFF").build();

        runner.withBean(RoleHierarchy.class, () -> sites).run(context -> {
            assertThat(context).hasSingleBean(RoleHierarchy.class);
            assertThat(context.getBean(RoleHierarchy.class)).isSameAs(sites);
        });
    }

    @Test
    void doesNothingWhenSpringSecurityIsAbsent() {
        runner.withClassLoader(new FilteredClassLoader(RoleHierarchy.class))
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean("roleHierarchy"));
    }
}
