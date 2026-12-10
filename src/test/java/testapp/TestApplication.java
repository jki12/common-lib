package testapp;

import java.lang.reflect.Proxy;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.JpaRepository;

// com.jki 밖의 패키지에 둔다. 컴포넌트 스캔이 아니라 자동 설정으로 등록되는지 확인한다.
@SpringBootApplication
public class TestApplication {

    // DB 없이 JpaRepository 구현체를 흉내 낸다.
    @Bean
    @SuppressWarnings("unchecked")
    JpaRepository<Object, Long> fakeRepository() {
        return (JpaRepository<Object, Long>) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {JpaRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "count" -> 0L;
                    case "hashCode" -> 1;
                    case "equals" -> proxy == args[0];
                    case "toString" -> "fakeRepository";
                    default -> null;
                });
    }
}
