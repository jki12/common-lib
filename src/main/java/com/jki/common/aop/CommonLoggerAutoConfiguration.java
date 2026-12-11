package com.jki.common.aop;

import org.aspectj.lang.ProceedingJoinPoint;
import org.springframework.aop.Advisor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.JpaRepository;

@AutoConfiguration
@ConditionalOnClass(ProceedingJoinPoint.class)
public class CommonLoggerAutoConfiguration {

    @Bean
    Advisor stereotypeLogger() {
        return CommonLogger.advisor("within(*..*Controller) || within(@org.springframework.stereotype.Service *)");
    }

    // 포인트컷이 클래스패스에 없는 타입을 가리키면 안 된다. JPA가 있을 때만 등록한다.
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(JpaRepository.class)
    static class RepositoryLoggerConfiguration {

        @Bean
        Advisor repositoryLogger() {
            return CommonLogger.advisor(
                    "execution(* org.springframework.data.jpa.repository.JpaRepository+.*(..))");
        }
    }
}
