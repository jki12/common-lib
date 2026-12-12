package com.jki.common.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.web.filter.OncePerRequestFilter;

class OAuthLoginReloadAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OAuthLoginReloadAutoConfiguration.class));

    private final ApplicationContextRunner withReloader =
            runner.withBean(OAuthLoginReloader.class, () -> userId -> Optional.empty());

    @Test
    void doesNothingWithoutAReloader() {
        runner.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean("oAuthLoginReload"));
    }

    @Test
    void addsTheCustomizerWhenTheSiteHasAReloader() {
        withReloader.run(context -> assertThat(context).hasNotFailed().hasBean("oAuthLoginReload"));
    }

    // 필터가 빈이면 Spring Boot가 서블릿 필터로도 등록해서 요청마다 두 번 돈다.
    @Test
    void doesNotExposeTheFilterAsABean() {
        withReloader.run(context -> assertThat(context).doesNotHaveBean(OncePerRequestFilter.class));
    }

    @Test
    void doesNothingWhenSpringSecurityIsAbsent() {
        withReloader.withClassLoader(new FilteredClassLoader(HttpSecurity.class))
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean("oAuthLoginReload"));
    }

    @Test
    void doesNothingWhenTheServletApiIsAbsent() {
        withReloader.withClassLoader(new FilteredClassLoader(jakarta.servlet.Filter.class))
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean("oAuthLoginReload"));
    }
}
