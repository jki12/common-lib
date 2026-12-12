package testapp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 로그 레벨이 INFO인 사이트. 실행 시간만 보이고 인자와 반환값 줄은 보이지 않는다.
 * 레벨을 적지 않으면 다른 테스트가 DEBUG로 바꾼 값이 같은 JVM에 남아서 결과가 실행 순서에 따라 달라진다.
 */
@SpringBootTest(properties = "logging.level.com.jki.common.aop=INFO")
@ExtendWith(OutputCaptureExtension.class)
class CommonLoggerDefaultLevelTest {

    @Autowired
    EchoService service;

    @Test
    void executionTimeIsLoggedAtInfo(CapturedOutput output) {
        service.echo("value");

        assertThat(output).contains("[EchoService] - echo executionTime");
    }

    @Test
    void argumentAndReturnLinesAreNotLoggedWithoutDebug(CapturedOutput output) {
        service.echo("value");

        assertThat(output).doesNotContain("call echo args", "echo return(");
    }
}
