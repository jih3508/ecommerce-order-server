package kr.hhplus.be.server.support;

import org.springframework.context.annotation.Configuration;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;

import java.time.Duration;
import java.util.Properties;
import java.util.List;

@Configuration
public class KafkaTestContainersConfig {

    private static final KafkaContainer kafkaContainer;

    static {
        kafkaContainer = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.4.0"))
                .withReuse(true)  // 컨테이너 재사용으로 테스트 속도 향상
                .withStartupTimeout(Duration.ofMinutes(2));  // 시작 타임아웃 설정
        // 애플리케이션 설정이 localhost:9092로 고정돼 있어 외부 접속용 리스너(컨테이너 9093)를 9092로 연결한다.
        // 컨테이너의 9092는 브로커 내부용이라 컨테이너 호스트 이름을 알려 주므로, 밖에서는 메시지를 주고받지 못한다
        kafkaContainer.setPortBindings(List.of("9092:9093"));
        kafkaContainer.start();
    }

    public static String getBootstrapServers() {
        return kafkaContainer.getBootstrapServers();
    }

    public AdminClient getAdminClient() {
        Properties props = new Properties();
        props.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, getBootstrapServers());
        return AdminClient.create(props);
    }
}