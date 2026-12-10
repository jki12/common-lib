package com.jki.common.aop;

import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;

@Aspect
public class RepositoryLogger extends CommonLogger {

    @Pointcut("execution(* org.springframework.data.jpa.repository.JpaRepository+.*(..))")
    @Override
    protected void stereoTypePointCut() {
    }
}
