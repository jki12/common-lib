package com.jki.common.aop;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import lombok.extern.slf4j.Slf4j;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.Advisor;
import org.springframework.aop.aspectj.AspectJExpressionPointcut;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.util.ClassUtils;

/**
 * 호출의 실행 시간을 INFO로, 인자와 반환값의 타입을 DEBUG로 남긴다.
 * 프록시를 만들 수 없는 클래스는 로깅에서 뺀다. 라이브러리를 추가했다고 사이트가 깨지면 안 된다.
 */
@Slf4j
final class CommonLogger implements MethodInterceptor {

    private CommonLogger() {
    }

    /** AspectJ 포인트컷 표현식에 맞는 빈의 호출을 기록하는 Advisor. */
    static Advisor advisor(String expression) {
        AspectJExpressionPointcut pointcut = new AspectJExpressionPointcut() {
            @Override
            public boolean matches(Class<?> beanClass) {
                return super.matches(beanClass) && canBeProxied(beanClass);
            }
        };
        pointcut.setExpression(expression);
        return new DefaultPointcutAdvisor(pointcut, new CommonLogger());
    }

    // final 클래스는 프록시를 만들다 시작이 실패한다.
    // final 메서드는 프록시 객체에서 그대로 실행되는데, 프록시의 필드는 비어 있어서 NPE가 난다.
    private static boolean canBeProxied(Class<?> beanClass) {
        // 이미 CGLIB 프록시인 빈은 원래 클래스를 본다. 생성된 클래스의 메서드는 모두 final이다.
        Class<?> type = ClassUtils.getUserClass(beanClass);
        if (type.isInterface() || Proxy.isProxyClass(type)) {
            return true;
        }
        if (!Modifier.isFinal(type.getModifiers()) && !hasFinalMethod(type)) {
            return true;
        }
        // Spring이 빈마다 한 번만 묻는다. 빈 하나에 한 줄이 남는다.
        log.info("[{}] 실행 시간 로깅에서 제외합니다. final 클래스이거나 final 메서드가 있습니다.", type.getSimpleName());
        return false;
    }

    private static boolean hasFinalMethod(Class<?> type) {
        for (Method method : type.getMethods()) {
            int modifiers = method.getModifiers();
            // getClass, wait, notify는 누구에게나 있는 Object의 final 메서드다.
            if (Modifier.isFinal(modifiers) && !Modifier.isStatic(modifiers)
                    && method.getDeclaringClass() != Object.class) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        String className = realClassName(invocation.getThis());
        Method method = invocation.getMethod();
        Object[] args = invocation.getArguments();

        log.debug("[{}] - call {} args({}) :", className, method.getName(), args.length);
        for (int i = 0; i < args.length; i++) {
            // 값은 찍지 않는다. 토큰이나 비밀번호가 로그에 남는다.
            log.debug("==================== args {} : ( Type={} ) ", i + 1, typeName(args[i]));
        }

        long startTime = System.currentTimeMillis();
        try {
            Object result = invocation.proceed();
            Class<?> returnType = method.getReturnType();
            log.debug("[{}] - {} return({}) : {}", className, method.getName(), returnType.getSimpleName(),
                    returnType.isPrimitive() ? result : typeName(result));
            return result;
        } finally {
            // 예외로 끝난 호출도 남긴다. 느리게 실패하는 호출을 찾을 수 있어야 한다.
            log.info("[{}] - {} executionTime : {} ms",
                    className, method.getName(), System.currentTimeMillis() - startTime);
        }
    }

    private static String typeName(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }

    private static String realClassName(Object target) {
        // Spring Data 리포지토리는 인터페이스 프록시다. 구현 클래스가 아니라 인터페이스 이름을 찍는다.
        if (AopUtils.isJdkDynamicProxy(target)) {
            return AopProxyUtils.proxiedUserInterfaces(target)[0].getSimpleName();
        }
        return ClassUtils.getUserClass(target).getSimpleName();
    }
}
