package testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

@SpringBootTest(properties = "logging.level.com.jki.common.aop=DEBUG")
@ExtendWith(OutputCaptureExtension.class)
class CommonLoggerEdgeCaseTest {

    @Autowired
    EchoService service;

    @Autowired
    AlreadyProxiedService alreadyProxied;

    @Service
    public static class AlreadyProxiedService {

        public String hello() {
            return "hello";
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        // 다른 라이브러리가 먼저 프록시로 감싼 빈을 흉내 낸다.
        @Bean
        AlreadyProxiedService alreadyProxiedService() {
            ProxyFactory factory = new ProxyFactory(new AlreadyProxiedService());
            factory.setProxyTargetClass(true);
            return (AlreadyProxiedService) factory.getProxy();
        }
    }

    @Test
    void exceptionFromTheServiceReachesTheCallerUnchanged() {
        IllegalStateException failure = new IllegalStateException("boom");

        assertThatThrownBy(() -> service.fail(failure)).isSameAs(failure);
    }

    @Test
    void voidMethodIsLogged(CapturedOutput output) {
        service.nothing();

        assertThat(output).contains("[EchoService] - nothing executionTime");
    }

    @Test
    void primitiveZeroIsReturnedAndLogged(CapturedOutput output) {
        assertThat(service.zero()).isZero();
        assertThat(output).contains("zero return(int) : 0");
    }

    @Test
    void nullBetweenOtherArgumentsIsLoggedAsNull(CapturedOutput output) {
        assertThat(service.first("a", null, 3)).isEqualTo("a");
        assertThat(output).contains("args 1 : ( Type=String )", "args 2 : ( Type=null )", "args 3 : ( Type=Integer )");
    }

    @Test
    void argumentWhoseToStringThrowsDoesNotBreakTheCall() {
        Object hostile = new Object() {
            @Override
            public String toString() {
                throw new IllegalStateException("toString must not be called");
            }
        };

        assertThat(service.echo(hostile)).isSameAs(hostile);
    }

    @Test
    void returnValueWhoseToStringThrowsDoesNotBreakTheCall() {
        Object hostile = new Object() {
            @Override
            public String toString() {
                throw new IllegalStateException("toString must not be called");
            }
        };

        assertThat(service.first(hostile, 1, 2)).isSameAs(hostile);
    }

    @Test
    void largeArgumentIsNotWrittenToTheLog(CapturedOutput output) {
        String large = "x".repeat(1_000_000);

        service.echo(large);

        assertThat(output.getOut().length()).isLessThan(100_000);
    }

    @Test
    void beanThatIsAlreadyAProxyIsLoggedUnderItsOwnName(CapturedOutput output) {
        assertThat(alreadyProxied.hello()).isEqualTo("hello");
        assertThat(output).contains("[AlreadyProxiedService] - hello executionTime");
    }
}
