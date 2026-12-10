package com.jki.common.security;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;

/**
 * SUPER_ADMIN > ADMIN > USER 계층을 등록한다.
 * Spring Security가 URL 규칙과 @PreAuthorize 양쪽에 이 빈을 쓴다.
 * 사이트가 RoleHierarchy 빈을 직접 등록하면 이 계층은 빠진다.
 */
@AutoConfiguration
@ConditionalOnClass(RoleHierarchy.class)
public class RoleHierarchyAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    static RoleHierarchy roleHierarchy() {
        RoleHierarchyImpl.Builder hierarchy = RoleHierarchyImpl.withDefaultRolePrefix();
        Role[] roles = Role.values();
        for (int i = roles.length - 1; i > 0; i--) {
            hierarchy.role(roles[i].name()).implies(roles[i - 1].name());
        }
        return hierarchy.build();
    }
}
