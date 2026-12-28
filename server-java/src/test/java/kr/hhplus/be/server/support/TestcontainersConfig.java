package kr.hhplus.be.server.support;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트용 MySQL·Redis를 컨테이너로 띄운다. 개발용 DB·Redis(localhost:3306, 6379)는 건드리지 않는다.
 * 컨테이너는 테스트 실행 전체에서 하나씩만 쓰고, 끝나면 Testcontainers가 정리한다.
 */
@Configuration
public class TestcontainersConfig {

    private static final MySQLContainer<?> mysql = new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
            .withDatabaseName("hhplus_test")
            .withUsername("test")
            .withPassword("test")
            .withInitScript("sql/schema.sql");

    private static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:6.2.6-alpine"))
            .withExposedPorts(6379);

    static {
        mysql.start();
        redis.start();
    }

    @Bean
    public DynamicPropertyRegistrar containerProperties() {
        return registry -> {
            registry.add("spring.datasource.url",
                    () -> mysql.getJdbcUrl() + "?characterEncoding=UTF-8&serverTimezone=UTC");
            registry.add("spring.datasource.username", mysql::getUsername);
            registry.add("spring.datasource.password", mysql::getPassword);
            registry.add("spring.data.redis.host", redis::getHost);
            registry.add("spring.data.redis.port", redis::getFirstMappedPort);
        };
    }
}
