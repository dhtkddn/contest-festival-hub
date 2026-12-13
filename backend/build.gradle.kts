plugins {
    java
    id("org.springframework.boot") version "4.1.3"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "kr.yeollimpyo"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87") // Argon2id
    implementation("org.flywaydb:flyway-mysql")
    implementation("org.apache.commons:commons-csv:1.14.1")
    implementation("io.github.openfeign.querydsl:querydsl-jpa:7.8.2")
    annotationProcessor("io.github.openfeign.querydsl:querydsl-apt:7.8:jpa")
    annotationProcessor("jakarta.persistence:jakarta.persistence-api")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0")
    runtimeOnly("com.mysql:mysql-connector-j")
    // 운영 수치를 Prometheus가 읽어 가게 한다. 주소는 MANAGEMENT_EXPOSE로 켤 때만 열린다(ADR-0026)
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")
    // 오류 수집. SENTRY_DSN이 없으면 아무것도 보내지 않는다
    implementation("io.sentry:sentry-spring-boot-4-starter:8.68.0")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-mysql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// 단위 테스트(빠름)와 통합 테스트(*IT, Docker 필요)를 나눈다.
tasks.test {
    useJUnitPlatform()
    exclude("**/*IT.class")
    systemProperty("user.timezone", "UTC") // 서버 시간대가 달라도 Asia/Seoul로 동작하는지 확인
}

val integrationTest by tasks.registering(Test::class) {
    description = "Runs integration tests (Testcontainers)."
    group = "verification"
    useJUnitPlatform()
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    include("**/*IT.class")
    systemProperty("user.timezone", "UTC") // 운영 서버(UTC)와 같은 조건에서 마감 시각 경계를 확인한다
    systemProperty("updateOpenApi", System.getProperty("updateOpenApi") ?: "false")
    shouldRunAfter(tasks.test)
}

tasks.check { dependsOn(integrationTest) }
