plugins {
    `java-library`
    `maven-publish`
}

group = "com.nhnacademy"
version = "1.0.0-RELEASE"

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
    val boot = platform("org.springframework.boot:spring-boot-dependencies:2.7.18")
    api(boot)
    annotationProcessor(boot)

    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    api("org.springframework.boot:spring-boot-starter-web")
    api("org.springframework.boot:spring-boot-starter-aop")
    api("org.springframework.boot:spring-boot-starter-validation")
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api("com.github.gavlyukovskiy:p6spy-spring-boot-starter:1.5.6")
}

publishing {
    publications { create<MavenPublication>("maven") { from(components["java"]) } }
    repositories {
        maven { url = uri("../common-lib-maven-repo/releases") }
    }
}
