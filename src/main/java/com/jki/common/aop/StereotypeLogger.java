package com.jki.common.aop;

import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;

@Aspect
public class StereotypeLogger extends CommonLogger {

    @Pointcut("within(*..*Controller) || within(@org.springframework.stereotype.Service *)")
    @Override
    protected void stereoTypePointCut() {
    }
}
