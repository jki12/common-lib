plugins {
    `java-library`
    `maven-publish`
}

group = "com.jki"
version = "2.1.0"

java {
    toolchain { languageVersion = JavaLanguageVersion.of(17) }
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:all,-processing")
}

repositories { mavenCentral() }

dependencies {
    val boot = platform("org.springframework.boot:spring-boot-dependencies:4.2.0")
    compileOnly(boot)
    annotationProcessor(boot)

    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    // 쓰는 쪽 프로젝트가 가진 것만 동작하도록 전부 compileOnly로 둔다.
    compileOnly("org.springframework.boot:spring-boot-autoconfigure")
    compileOnly("org.springframework:spring-aop")
    compileOnly("org.aspectj:aspectjweaver")
    compileOnly("org.slf4j:slf4j-api")
    compileOnly("jakarta.annotation:jakarta.annotation-api")
    compileOnly("jakarta.persistence:jakarta.persistence-api")
    compileOnly("org.springframework.data:spring-data-jpa")
    compileOnly("org.hibernate.orm:hibernate-core")
    compileOnly("com.github.gavlyukovskiy:p6spy-spring-boot-starter:2.1.0")
    compileOnly("org.springframework.security:spring-security-oauth2-client")
    compileOnly("org.springframework.security:spring-security-config")
    compileOnly("org.springframework.security:spring-security-web")
    compileOnly("jakarta.servlet:jakarta.servlet-api")

    testImplementation(boot)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-aspectj")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc")
    testImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
    testRuntimeOnly("com.h2database:h2")
    testImplementation("p6spy:p6spy:3.9.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }

// 테스트가 깨진 jar가 배포되지 않게 한다.
tasks.withType<PublishToMavenRepository>().configureEach { dependsOn(tasks.test) }

publishing {
    publications { create<MavenPublication>("maven") { from(components["java"]) } }
    repositories {
        maven { url = uri("../common-lib-maven-repo/releases") }
    }
}
