package testapp;

import static org.assertj.core.api.Assertions.assertThat;

import com.jki.common.p6spy.P6SpySqlFormatter;
import com.p6spy.engine.spy.P6SpyOptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.jpa.repository.JpaRepository;

@SpringBootTest(properties = "logging.level.com.jki.common.aop=DEBUG")
@ExtendWith(OutputCaptureExtension.class)
class AutoConfigurationTest {

    @Autowired
    EchoService service;

    @Autowired
    JpaRepository<Object, Long> repository;

    @Test
    void logsExecutionTimeOfServiceInAnotherPackage(CapturedOutput output) {
        service.echo("value");

        assertThat(output).contains("[EchoService] - echo executionTime");
    }

    @Test
    void nullArgumentAndNullReturnDoNotBreakTheCall() {
        assertThat(service.echo(null)).isNull();
    }

    @Test
    void logsArgumentTypeWithoutItsValue(CapturedOutput output) {
        service.echo("s3cret-token");

        assertThat(output).contains("Type=String").doesNotContain("s3cret-token");
    }

    @Test
    void logsExecutionTimeOfJpaRepository(CapturedOutput output) {
        repository.count();

        assertThat(output).contains("count executionTime");
    }

    @Test
    void registersP6SpyFormatter() {
        assertThat(P6SpyOptions.getActiveInstance().getLogMessageFormat())
                .isEqualTo(P6SpySqlFormatter.class.getName());
    }
}
