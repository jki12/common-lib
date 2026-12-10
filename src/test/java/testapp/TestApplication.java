package testapp;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

// com.jki 밖의 패키지에 둔다. 컴포넌트 스캔이 아니라 자동 설정으로 등록되는지 확인한다.
@SpringBootApplication
@EnableJpaAuditing
public class TestApplication {
}
