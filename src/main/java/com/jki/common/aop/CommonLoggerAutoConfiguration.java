package com.jki.common.aop;

import org.aspectj.lang.ProceedingJoinPoint;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.JpaRepository;

@AutoConfiguration
@ConditionalOnClass(ProceedingJoinPoint.class)
public class CommonLoggerAutoConfiguration {

    @Bean
    StereotypeLogger stereotypeLogger() {
        return new StereotypeLogger();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(JpaRepository.class)
    static class RepositoryLoggerConfiguration {

        @Bean
        RepositoryLogger repositoryLogger() {
            return new RepositoryLogger();
        }
    }
}
