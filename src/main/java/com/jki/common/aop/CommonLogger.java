package com.jki.common.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.util.ClassUtils;

@Aspect
@Slf4j
public abstract class CommonLogger {
  // 포인트컷이 클래스패스에 없는 타입을 가리키면 Spring이 애스펙트 전체를 조용히 무시한다.
  // 그래서 대상별 하위 클래스가 각자 포인트컷을 정한다.
  @Pointcut
  protected abstract void stereoTypePointCut();


  /**
   * 타겟 메서드의 실행시간을 로깅.
   *
   * @param joinPoint : 타겟 메서드
   * @return Object : 타겟 메서드의 리턴값
   * @throws Throwable : 타겟 메서드의 예외
   */
  @Around("stereoTypePointCut()")
  public Object logExecutionTime(ProceedingJoinPoint joinPoint) throws Throwable {
    long startTime = System.currentTimeMillis();
    Object result = joinPoint.proceed();
    long endTime = System.currentTimeMillis();

    long executionTime = endTime - startTime;
    String className = getRealClassName(joinPoint);
    String methodName = joinPoint.getSignature().getName();

    log.info("[{}] - {} executionTime : {} ms", className, methodName, executionTime);
    return result;
  }

  /**
   * 타겟 메서드의 인자값을 로깅.
   *
   * @param joinPoint : 타겟 메서드
   */
  @Before("stereoTypePointCut()")
  public void logArguments(JoinPoint joinPoint) {

    String className = getRealClassName(joinPoint);
    String methodName = joinPoint.getSignature().getName();
    Object[] args = joinPoint.getArgs();

    log.debug("[{}] - call {} args({}) :", className, methodName, args.length);
    for (int i = 0; i < args.length; i++) {
      // 값은 찍지 않는다. 토큰이나 비밀번호가 로그에 남는다.
      log.debug("==================== args {} : ( Type={} ) ", i + 1, typeName(args[i]));
    }
  }

  /**
   * 타겟 메서드의 리턴값을 로깅.
   *
   * @param joinPoint : 타겟 메서드
   * @param result    : 타겟 메서드의 리턴값
   */
  @AfterReturning(value = "stereoTypePointCut()", returning = "result")
  public void logReturnValue(JoinPoint joinPoint, Object result) {
    String className = getRealClassName(joinPoint);
    String methodName = joinPoint.getSignature().getName();
    Class<?> returnType = ((MethodSignature) joinPoint.getSignature()).getReturnType();

    if (returnType.isPrimitive()) {
      log.debug("[{}] - {} return({}) : {}", className, methodName, returnType.getSimpleName(),
          result);
      return;
    }
    log.debug("[{}] - {} return({}) : {}", className, methodName, returnType.getSimpleName(),
        typeName(result));
  }

  private String typeName(Object value) {
    return value == null ? "null" : value.getClass().getSimpleName();
  }

  private String getRealClassName(JoinPoint joinPoint) {
    Object target = joinPoint.getTarget();
    // Spring Data 리포지토리는 인터페이스 프록시다. 구현 클래스가 아니라 인터페이스 이름을 찍는다.
    if (AopUtils.isJdkDynamicProxy(target)) {
      return AopProxyUtils.proxiedUserInterfaces(target)[0].getSimpleName();
    }
    return ClassUtils.getUserClass(target).getSimpleName();
  }
}
