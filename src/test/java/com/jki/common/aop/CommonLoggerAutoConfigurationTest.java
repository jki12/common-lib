package com.jki.common.aop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.jpa.repository.JpaRepository;

class CommonLoggerAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CommonLoggerAutoConfiguration.class));

    @Test
    void registersBothLoggersWhenJpaIsPresent() {
        runner.run(context -> assertThat(context)
                .hasBean("stereotypeLogger")
                .hasBean("repositoryLogger"));
    }

    @Test
    void skipsRepositoryLoggerWhenJpaIsAbsent() {
        runner.withClassLoader(new FilteredClassLoader(JpaRepository.class))
                .run(context -> assertThat(context)
                        .hasBean("stereotypeLogger")
                        .doesNotHaveBean("repositoryLogger"));
    }
}
