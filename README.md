# common-lib

Spring Boot 프로젝트에서 공통으로 쓰는 코드를 모은 라이브러리입니다.

| common-lib | Spring Boot | Java |
|---|---|---|
| 2.x | 4.x | 17 이상 |

## 사용

`build.gradle.kts`에 저장소와 의존성을 추가합니다.

```kotlin
repositories {
    mavenCentral()
    maven("https://raw.githubusercontent.com/jki12/common-lib-maven-repo/main/releases") {
        content { includeGroup("com.jki") }
    }
}

dependencies {
    implementation("com.jki:common:<version>")
}
```

`content { includeGroup("com.jki") }`는 이 저장소에서 `com.jki` 그룹만 받도록 제한합니다.

common-lib는 다른 의존성을 끌어오지 않습니다. 아래 표의 기능에 필요한 starter는 사이트가 직접 선언합니다.

## 들어 있는 기능

| 기능 | 동작하는 조건 |
|---|---|
| `*Controller`와 `@Service`의 실행 시간 로깅 | `spring-boot-starter-aspectj`가 있다 |
| `JpaRepository`의 실행 시간 로깅 | 위 조건에 더해 Spring Data JPA가 있다 |
| p6spy SQL 로그 포맷 | p6spy와 Hibernate가 있다 |
| OAuth 로그인 | `spring-boot-starter-security-oauth2-client`가 있고 `OAuthLoginHandler` 빈이 있다 |
| 로그인한 회원의 역할과 정지 여부를 요청마다 다시 읽기 | 위 조건에 더해 `OAuthLoginReloader` 빈이 있다 |
| 기본 역할 `USER`, `ADMIN`, `SUPER_ADMIN`의 계층 | Spring Security가 있다 |
| `BaseEntity` | 엔티티가 상속한다. 사이트에 `@EnableJpaAuditing`이 있어야 시각이 채워진다 |
| `CommonResponse` | 조건 없음 |

로깅은 인자와 반환값의 타입만 남깁니다. 값은 남기지 않습니다. 실행 시간은 INFO로, 인자와 반환값의 타입은 DEBUG로 남습니다. 예외로 끝난 호출의 실행 시간도 남습니다.

`final` 클래스와 `final` 메서드가 있는 클래스는 로깅에서 빠집니다. 프록시를 만들 수 없기 때문입니다. 빠진 클래스의 이름은 시작할 때 INFO 로그로 알립니다.

기능을 끄려면 `spring.autoconfigure.exclude`에 자동 설정 클래스를 적습니다.

```yaml
spring:
  autoconfigure:
    exclude: com.jki.common.aop.CommonLoggerAutoConfiguration
```

자동 설정 클래스는 `CommonLoggerAutoConfiguration`, `P6SpyAutoConfiguration`, `OAuthAutoConfiguration`, `OAuthLoginReloadAutoConfiguration`, `RoleHierarchyAutoConfiguration`입니다.

## OAuth 로그인

구글, 디스코드, 카카오를 지원합니다.

1. `spring-boot-starter-security-oauth2-client`와 `spring-boot-starter-webmvc`를 추가합니다.
2. 각 provider의 개발자 콘솔에 리다이렉트 주소 `{사이트 주소}/login/oauth2/code/{google|discord|kakao}`를 등록합니다.
3. `application.yml`에 client id와 secret을 적습니다. registration 이름은 `google`, `discord`, `kakao`여야 합니다.

    ```yaml
    spring:
      security:
        oauth2:
          client:
            registration:
              kakao:
                client-id: ${KAKAO_CLIENT_ID}
                client-secret: ${KAKAO_CLIENT_SECRET}
    ```

4. `OAuthLoginHandler`를 구현해서 빈으로 등록합니다. 회원을 찾거나 만들고 회원 식별자와 역할을 돌려줍니다.

    ```java
    @Component
    class MemberOAuthHandler implements OAuthLoginHandler {

        @Override
        public OAuthLogin onLogin(OAuthUserInfo info) {
            Member member = members.findByProviderAndProviderId(info.provider(), info.providerId())
                    .orElseGet(() -> members.save(Member.from(info)));
            return new OAuthLogin(member.getId().toString(), Set.of(member.getRole()));
        }
    }
    ```

5. 컨트롤러에서 로그인한 사용자를 받습니다.

    ```java
    @GetMapping("/me")
    MemberDto me(@AuthenticationPrincipal OAuthPrincipal principal) {
        return memberService.find(principal.userId());
    }
    ```

로그인은 `/oauth2/authorization/kakao`로 보내면 시작합니다.

### 역할로 접근 제한

기본 역할은 `Role`의 세 개입니다. 높은 역할은 낮은 역할을 모두 포함합니다.

| `Role` | 뜻 |
|---|---|
| `USER` | 회원 |
| `ADMIN` | 관리자 |
| `SUPER_ADMIN` | 최고 관리자 |

역할은 로그인한 회원에게만 붙습니다. 로그인하지 않은 방문자에게는 역할이 없고, 공개 주소는 `permitAll()`로 엽니다.

회원 엔티티에는 역할 하나를 이름으로 저장합니다. `EnumType.ORDINAL`은 쓰지 않습니다.

```java
@Enumerated(EnumType.STRING)
private Role role;
```

핸들러는 그 역할을 돌려줍니다.

```java
return new OAuthLogin(member.getId().toString(), member.getRole());
```

사이트의 보안 설정은 공개 주소만 적고 나머지는 기본으로 막습니다.

```java
http.authorizeHttpRequests(requests -> requests
        .requestMatchers("/", "/posts/**", "/login/**").permitAll()
        .requestMatchers("/admin/**").hasRole("ADMIN")   // ADMIN과 SUPER_ADMIN이 통과한다
        .anyRequest().authenticated());
```

메서드에 걸려면 사이트 설정에 `@EnableMethodSecurity`를 붙이고 `@PreAuthorize("hasRole('ADMIN')")`를 씁니다. 같은 계층이 적용됩니다.

| 요청자 | `permitAll()` | `authenticated()` | `hasRole('USER')` | `hasRole('ADMIN')` | `hasRole('SUPER_ADMIN')` |
|---|---|---|---|---|---|
| 로그인 안 함 | 허용 | 거부 | 거부 | 거부 | 거부 |
| 역할 없는 회원 | 허용 | 허용 | 거부 | 거부 | 거부 |
| `USER` | 허용 | 허용 | 허용 | 거부 | 거부 |
| `ADMIN` | 허용 | 허용 | 허용 | 허용 | 거부 |
| `SUPER_ADMIN` | 허용 | 허용 | 허용 | 허용 | 허용 |

역할을 쓸 때 주의할 점입니다.

- 역할 이름은 대소문자를 구분합니다. `hasRole('admin')`은 `ADMIN`과 맞지 않습니다.
- `MANAGER` 같은 기본 역할이 아닌 이름은 계층에 들어가지 않습니다. `hasRole('USER')`도 통과하지 못합니다.
- 역할 이름 앞뒤에 공백이 있거나 이름이 `ROLE_`뿐이면 `OAuthLogin`이 `IllegalArgumentException`을 던집니다.
- 공개 주소에서 로그인하지 않은 방문자의 `@AuthenticationPrincipal OAuthPrincipal`은 null입니다.
- 다른 역할 체계가 필요하면 `RoleHierarchy` 빈을 직접 등록합니다. 그러면 기본 계층은 빠집니다. `OAuthLogin`은 문자열 역할도 받습니다.

### 역할 변경과 정지를 바로 반영

기본으로는 역할이 로그인 시점의 값입니다. 회원의 역할을 바꾸거나 회원을 정지해도 그 회원이 다시 로그인하기 전에는 반영되지 않습니다.

바로 반영하려면 `OAuthLoginReloader`를 구현해서 빈으로 등록합니다. 보안 설정에 필터를 끼우는 코드는 필요 없습니다.

```java
@Component
class MemberLoginReloader implements OAuthLoginReloader {

    @Override
    public Optional<OAuthLogin> reload(String userId) {
        return members.findById(Long.valueOf(userId))
                .filter(member -> !member.isSuspended())
                .map(member -> new OAuthLogin(userId, member.getRole()));
    }
}
```

로그인한 요청마다 한 번 호출됩니다. 로그인하지 않은 요청에는 호출되지 않습니다.

| `reload`의 결과 | 처리 |
|---|---|
| 역할이 세션과 같다 | 그대로 통과합니다 |
| 역할이 세션과 다르다 | 그 요청부터 새 역할로 판단합니다. 다시 로그인하지 않아도 됩니다 |
| 비어 있는 `Optional` | 세션을 끊고 사이트의 `AuthenticationEntryPoint`로 넘깁니다. 그 뒤로는 로그인하지 않은 방문자입니다 |
| 예외, `null`, 다른 회원의 `userId` | 요청을 통과시키지 않습니다 |

- 로그인한 요청마다 회원 조회가 한 번 생깁니다. 부담이 되면 `reload` 안에서 캐시합니다.
- 정지된 회원은 공개 주소로 온 요청에서도 한 번은 로그인 요구 응답을 받습니다.
- `SecurityFilterChain`이 여러 개면 모두에 적용됩니다.
- `Callable`이나 `DeferredResult`를 돌려주는 주소는 요청 하나에 두 번 호출됩니다. 서블릿 컨테이너가 응답을 쓰려고 같은 요청을 한 번 더 보내고, 그때도 권한 검사를 받기 때문입니다.
- 역할이 바뀐 요청에서는 Spring Security가 `Authentication.toBuilder()`로 인증 객체를 새로 만듭니다. 사이트가 직접 만든 `Authentication` 타입은 `toBuilder()`를 재정의하지 않으면 그 요청에서 다른 타입이 됩니다. 타입으로 분기하지 말고 `OAuthPrincipal`로 판단합니다.

### OAuth 없이 로그인시키기

개발용 로그인이나 테스트처럼 OAuth를 거치지 않는 로그인은 `OAuthPrincipal`을 직접 만듭니다. 컨트롤러는 OAuth 로그인과 똑같이 `@AuthenticationPrincipal OAuthPrincipal`로 받습니다.

```java
OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin(member.getId().toString(), member.getRole()));

SecurityContext context = SecurityContextHolder.createEmptyContext();
context.setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
SecurityContextHolder.setContext(context);
new HttpSessionSecurityContextRepository().saveContext(context, request, response);
```

- 이렇게 만든 principal의 `info()`는 null입니다.
- 비밀번호 없는 로그인이 운영에서 열리지 않게 `@Profile("!prod")` 같은 조건을 사이트가 직접 겁니다. 라이브러리는 개발용 로그인 주소를 만들지 않습니다.

### 알아둘 점

- 회원은 `provider`와 `providerId`의 조합으로 식별합니다. 이메일은 없을 수 있습니다.
- 이메일로 계정을 묶으려면 `emailVerified`가 `true`인지 먼저 확인합니다.
- provider를 부르는 호출에는 연결 3초, 읽기 5초 제한이 있습니다. 넘기면 로그인 실패로 끝납니다. 토큰 발급 쪽을 바꾸려면 `OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest>` 빈을 직접 등록합니다.
- scope에 `openid`를 넣으면 시작할 때 실패합니다. OpenID Connect 로그인은 지원하지 않습니다. `ClientRegistrationRepository`를 직접 구현해서 등록 목록을 주지 않으면 검사하지 못하고 경고 로그만 남깁니다.
- provider 응답의 식별자가 문자열이나 정수가 아니면 로그인 실패로 끝납니다.
- 카카오는 scope 기본값이 없습니다. 카카오 콘솔에서 설정한 동의항목을 따릅니다.
- client id는 `application.yml`, 환경 변수, 명령행 인자로 줍니다. 앱 시작 뒤에 추가되는 프로퍼티 소스는 보지 못합니다.
- 키가 없는 환경에서도 서버가 떠야 하면 `application.yml`에 적지 않고 환경 변수 `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENT_ID`와 `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENT_SECRET`으로 줍니다. 변수가 없으면 그 provider만 빠집니다. `client-id: ${KAKAO_CLIENT_ID:}`처럼 빈 값이 들어가면 시작할 때 실패합니다.
- 라이브러리가 넣은 기본값은 `/actuator/env`의 `jkiOAuthDefaults`에서 볼 수 있습니다. 같은 키를 `application.yml`에 적으면 사이트 값이 이깁니다.
- `OAuthLoginHandler`에서 `AuthenticationException`을 던지면 로그인을 막습니다.

### provider 추가

1. `OAuthProvider`에 상수를 추가합니다. 엔드포인트, 기본 scope, `parse`를 적습니다.
2. provider 문서의 예시 응답을 `src/test/resources/oauth/{registrationId}.json`에 넣습니다. 이 파일이 없으면 테스트가 실패합니다.
3. `OAuthProviderTest`에 기대하는 `OAuthUserInfo`를 적은 테스트를 추가합니다.

## 배포

배포 파일은 [common-lib-maven-repo](https://github.com/jki12/common-lib-maven-repo)에 직접 올립니다.

1. `common-lib` 옆에 `common-lib-maven-repo`를 clone합니다.
2. `build.gradle.kts`의 `version`을 올립니다.
3. `common-lib`에서 `./gradlew publish`를 실행합니다. 테스트가 먼저 돌고, 실패하면 배포되지 않습니다.
4. `common-lib-maven-repo`에서 `git status`로 새 버전 폴더만 생겼는지 확인합니다.
5. `common-lib-maven-repo`에서 커밋하고 push합니다.

같은 버전으로 다시 `./gradlew publish`를 실행하면 기존 파일을 덮어씁니다.
