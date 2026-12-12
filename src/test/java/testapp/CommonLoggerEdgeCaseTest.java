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

    @Autowired
    FinalService finalService;

    @Autowired
    ServiceWithFinalMethod withFinalMethod;

    @Autowired
    ServiceInheritingFinalMethod inheritingFinalMethod;

    @Service
    public static final class FinalService {

        public String hello() {
            return "hello";
        }
    }

    public static class WithFinalMethod {

        private final String greeting;

        public WithFinalMethod() {
            greeting = "hello";
        }

        public final String hello() {
            return greeting.toUpperCase();
        }
    }

    @Service
    public static class ServiceWithFinalMethod extends WithFinalMethod {
    }

    public static class ServiceBase extends WithFinalMethod {
    }

    @Service
    public static class ServiceInheritingFinalMethod extends ServiceBase {
    }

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

        @Bean
        FinalService finalService() {
            return new FinalService();
        }

        @Bean
        ServiceWithFinalMethod serviceWithFinalMethod() {
            return new ServiceWithFinalMethod();
        }

        @Bean
        ServiceInheritingFinalMethod serviceInheritingFinalMethod() {
            return new ServiceInheritingFinalMethod();
        }
    }

    @Test
    void exceptionFromTheServiceReachesTheCallerUnchanged() {
        IllegalStateException failure = new IllegalStateException("boom");

        assertThatThrownBy(() -> service.fail(failure)).isSameAs(failure);
    }

    @Test
    void executionTimeIsLoggedWhenTheCallFails(CapturedOutput output) {
        assertThatThrownBy(() -> service.fail(new IllegalStateException("boom")));

        assertThat(output).contains("[EchoService] - fail executionTime");
    }

    // --- 프록시를 만들 수 없는 클래스. 로깅에서 빼고 사이트는 그대로 돌게 한다.

    @Test
    void finalServiceClassWorksAndIsLeftOutOfTheLog(CapturedOutput output) {
        assertThat(finalService.hello()).isEqualTo("hello");

        assertThat(output).doesNotContain("[FinalService] - hello executionTime");
    }

    // final 메서드는 프록시 객체에서 실행된다. 프록시의 필드는 비어 있어서 NPE가 난다.
    @Test
    void finalMethodRunsOnTheRealObject() {
        assertThat(withFinalMethod.hello()).isEqualTo("HELLO");
    }

    @Test
    void inheritedFinalMethodRunsOnTheRealObject() {
        assertThat(inheritingFinalMethod.hello()).isEqualTo("HELLO");
    }

    @Test
    void classLeftOutOfTheLogIsReportedOnceAtStartup(CapturedOutput output) {
        assertThat(output).containsOnlyOnce("[FinalService] 실행 시간 로깅에서 제외")
                .containsOnlyOnce("[ServiceWithFinalMethod] 실행 시간 로깅에서 제외")
                .doesNotContain("[EchoService] 실행 시간 로깅에서 제외", "[AlreadyProxiedService] 실행 시간 로깅에서 제외");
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
