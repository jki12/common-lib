# common-lib

Spring Boot 프로젝트에서 공통으로 쓰는 코드를 모은 라이브러리입니다.

- Spring Boot 4.x
- Java 17 이상

## 설치

```kotlin
repositories {
    mavenCentral()
    maven("https://raw.githubusercontent.com/jki12/common-lib-maven-repo/main/releases") {
        content { includeGroup("com.jki") }   // 이 저장소에서는 com.jki만 받는다
    }
}

dependencies {
    implementation("com.jki:common:<version>")
}
```

common-lib는 다른 의존성을 끌어오지 않습니다. 아래 기능에 필요한 starter는 사이트가 직접 선언합니다.

## 기능

| 기능 | 켜지는 조건 |
|---|---|
| `*Controller`, `@Service` 실행 시간 로깅 | `spring-boot-starter-aspectj` |
| `JpaRepository` 실행 시간 로깅 | 위 조건과 Spring Data JPA |
| p6spy SQL 로그 포맷 | p6spy와 Hibernate |
| [OAuth 로그인](#oauth-로그인) | `spring-boot-starter-security-oauth2-client`와 `OAuthLoginHandler` 빈 |
| [역할 계층](#역할) | Spring Security |
| `BaseEntity` | 엔티티가 상속. 사이트에 `@EnableJpaAuditing` 필요 |
| `CommonResponse` | 없음 |

로깅은 인자와 반환값의 타입만 남깁니다. 값은 남기지 않습니다.

기능을 끄려면 `spring.autoconfigure.exclude`에 아래 클래스를 적습니다.

| 끄려는 기능 | 클래스 |
|---|---|
| 로깅 | `com.jki.common.aop.CommonLoggerAutoConfiguration` |
| p6spy | `com.jki.common.p6spy.P6SpyAutoConfiguration` |
| OAuth 로그인 | `com.jki.common.oauth.OAuthAutoConfiguration` |
| 역할 계층 | `com.jki.common.security.RoleHierarchyAutoConfiguration` |

## OAuth 로그인

구글, 디스코드, 카카오를 지원합니다.

### 1. 리다이렉트 주소 등록

provider의 개발자 콘솔에 `{사이트 주소}/login/oauth2/code/{google|discord|kakao}`를 등록합니다.

### 2. client id와 secret 설정

registration 이름은 `google`, `discord`, `kakao` 중 하나여야 합니다. 엔드포인트와 기본 scope는 라이브러리가 채웁니다.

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

### 3. 핸들러 구현

회원을 찾거나 만들고, 회원 식별자와 역할을 돌려줍니다.

```java
@Component
class MemberOAuthHandler implements OAuthLoginHandler {

    @Override
    public OAuthLogin onLogin(OAuthUserInfo info) {
        Member member = members.findByProviderAndProviderId(info.provider(), info.providerId())
                .orElseGet(() -> members.save(Member.from(info)));
        return new OAuthLogin(member.getId().toString(), member.getRole());
    }
}
```

### 4. 로그인한 사용자 받기

```java
@GetMapping("/me")
MemberDto me(@AuthenticationPrincipal OAuthPrincipal principal) {
    return memberService.find(principal.userId());
}
```

로그인은 `/oauth2/authorization/kakao`로 보내면 시작합니다.

## 역할

| `Role` | 뜻 |
|---|---|
| `USER` | 회원 |
| `ADMIN` | 관리자 |
| `SUPER_ADMIN` | 최고 관리자 |

- 높은 역할은 낮은 역할을 포함합니다.
- 로그인하지 않은 방문자에게는 역할이 없습니다. 공개 주소는 `permitAll()`로 엽니다.

회원 엔티티에는 이름으로 저장합니다.

```java
@Enumerated(EnumType.STRING)   // ORDINAL은 쓰지 않는다
private Role role;
```

보안 설정은 공개 주소만 적고 나머지는 막습니다.

```java
http.authorizeHttpRequests(requests -> requests
        .requestMatchers("/", "/posts/**", "/login/**").permitAll()
        .requestMatchers("/admin/**").hasRole("ADMIN")   // ADMIN과 SUPER_ADMIN이 통과한다
        .anyRequest().authenticated());
```

메서드에는 `@EnableMethodSecurity`를 붙이고 `@PreAuthorize("hasRole('ADMIN')")`를 씁니다. 같은 계층이 적용됩니다.

| 요청자 | `permitAll()` | `authenticated()` | `hasRole('USER')` | `hasRole('ADMIN')` | `hasRole('SUPER_ADMIN')` |
|---|:-:|:-:|:-:|:-:|:-:|
| 로그인 안 함 | O | X | X | X | X |
| 역할 없는 회원 | O | O | X | X | X |
| `USER` | O | O | O | X | X |
| `ADMIN` | O | O | O | O | X |
| `SUPER_ADMIN` | O | O | O | O | O |

다른 역할 체계가 필요하면 `RoleHierarchy` 빈을 직접 등록합니다. 그러면 기본 계층은 빠집니다.

## 주의할 점

**회원 식별**

- 회원은 `provider`와 `providerId`의 조합으로 식별합니다. 이메일은 없을 수 있습니다.
- 이메일로 계정을 묶으려면 `emailVerified`가 `true`인지 먼저 확인합니다.

**역할**

- 역할은 로그인 시점의 값입니다. 바꿔도 다시 로그인하기 전에는 반영되지 않습니다.
- 역할 이름은 대소문자를 구분합니다. `hasRole('admin')`은 `ADMIN`과 맞지 않습니다.
- `MANAGER` 같은 기본 역할이 아닌 이름은 계층에 들어가지 않습니다.
- 공개 주소에서 로그인하지 않은 방문자의 `OAuthPrincipal`은 null입니다.

**provider**

- OpenID Connect는 지원하지 않습니다. scope에 `openid`를 넣으면 시작할 때 실패합니다.
- 카카오는 scope 기본값이 없습니다. 카카오 콘솔의 동의항목을 따릅니다.

## provider 추가

1. `OAuthProvider`에 상수를 추가합니다. 엔드포인트, 기본 scope, `parse`를 적습니다.
2. provider 문서의 예시 응답을 `src/test/resources/oauth/{registrationId}.json`에 넣습니다. 없으면 테스트가 실패합니다.
3. `OAuthProviderTest`에 기대하는 `OAuthUserInfo`를 적습니다.

## 배포

배포 파일은 [common-lib-maven-repo](https://github.com/jki12/common-lib-maven-repo)에 직접 올립니다.

1. `common-lib` 옆에 `common-lib-maven-repo`를 clone합니다.
2. `build.gradle.kts`의 `version`을 올립니다.
3. `common-lib`에서 `./gradlew publish`를 실행합니다.
4. `common-lib-maven-repo`에서 `git status`로 새 버전 폴더만 생겼는지 확인합니다.
5. 커밋하고 push합니다.

같은 버전으로 다시 publish하면 기존 파일을 덮어씁니다.
