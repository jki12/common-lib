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

## 배포

배포 파일은 [common-lib-maven-repo](https://github.com/jki12/common-lib-maven-repo)에 직접 올립니다.

1. `common-lib` 옆에 `common-lib-maven-repo`를 clone합니다.
2. `build.gradle.kts`의 `version`을 올립니다.
3. `common-lib`에서 `./gradlew publish`를 실행합니다.
4. `common-lib-maven-repo`에서 `git status`로 새 버전 폴더만 생겼는지 확인합니다.
5. `common-lib-maven-repo`에서 커밋하고 push합니다.

같은 버전으로 다시 `./gradlew publish`를 실행하면 기존 파일을 덮어씁니다.
