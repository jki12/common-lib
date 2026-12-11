package com.jki.common.oauth;

import jakarta.servlet.Filter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/** 사이트가 OAuthLoginReloader 빈을 등록했을 때만 동작한다. */
@AutoConfiguration
@ConditionalOnClass({HttpSecurity.class, AuthorizationFilter.class, Filter.class})
@ConditionalOnBean(OAuthLoginReloader.class)
public class OAuthLoginReloadAutoConfiguration {

    // Spring Security가 Customizer<HttpSecurity> 빈을 사이트의 모든 SecurityFilterChain에 적용한다.
    // 필터를 빈으로 두지 않는다. 빈으로 두면 서블릿 필터로도 한 번 더 등록된다.
    @Bean
    Customizer<HttpSecurity> oAuthLoginReload(OAuthLoginReloader reloader) {
        return http -> http.addFilterBefore(new OAuthLoginReloadFilter(reloader), AuthorizationFilter.class);
    }
}
