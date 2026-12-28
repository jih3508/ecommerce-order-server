plugins {
	java
	id("org.springframework.boot") version "3.4.1"
	id("io.spring.dependency-management") version "1.1.7"
}

fun getGitHash(): String {
	return providers.exec {
		commandLine("git", "rev-parse", "--short", "HEAD")
	}.standardOutput.asText.get().trim()
}

group = "kr.hhplus.be"
version = getGitHash()

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(17)
	}
}

repositories {
	mavenCentral()
}

// Docker 29부터 API 1.44 미만 요청을 거부해 Spring Boot 3.4.1 기본 버전(1.20.4)으로는 컨테이너가 뜨지 않는다
extra["testcontainers.version"] = "1.21.4"

dependencyManagement {
	imports {
		mavenBom("org.springframework.cloud:spring-cloud-dependencies:2024.0.0")
	}
}

dependencies {
    // Spring
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-web")
	// @Valid 요청 검증을 실제로 동작시키려면 필요(없으면 검증 어노테이션이 무시됨)
	implementation("org.springframework.boot:spring-boot-starter-validation")

	// redis
	implementation("org.springframework.boot:spring-boot-starter-data-redis")
	implementation("org.redisson:redisson-spring-boot-starter:3.46.0")

	// lombok
	compileOnly("org.projectlombok:lombok")
	annotationProcessor("org.projectlombok:lombok")

	// kafka
	implementation("org.springframework.kafka:spring-kafka")
	implementation("org.apache.kafka:kafka-streams")
	implementation("com.fasterxml.jackson.core:jackson-databind")
	implementation ("org.apache.kafka:kafka-clients:3.8.0")


	//springdoc-openapi Swagger UI 추가
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.1.0")
	implementation("com.github.gavlyukovskiy:p6spy-spring-boot-starter:1.5.7")

    // DB
	runtimeOnly("com.mysql:mysql-connector-j")

	implementation("com.github.ben-manes.caffeine:caffeine:3.2.0")

	// Optional extensions
	implementation("com.github.ben-manes.caffeine:guava:3.2.0")
	implementation("com.github.ben-manes.caffeine:jcache:3.2.0")



}

// Test Dependencies
dependencies{
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:junit-jupiter")
	testImplementation("org.testcontainers:mysql")
	testImplementation("io.rest-assured:rest-assured:5.5.0")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")

	// Kafka 의존성
	testImplementation("org.testcontainers:kafka")
	testImplementation("org.springframework.kafka:spring-kafka-test")
}

tasks.withType<Test> {
	useJUnitPlatform()
	systemProperty("user.timezone", "UTC")
}
