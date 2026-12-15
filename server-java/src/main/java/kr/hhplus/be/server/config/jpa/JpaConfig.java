package kr.hhplus.be.server.config.jpa;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@EnableJpaAuditing
// JPA 설정은 여기서만 한다(메인 클래스에 두면 @WebMvcTest 같은 슬라이스 테스트가 EntityManager를 찾다가 실패함)
@EnableJpaRepositories(basePackages = "kr.hhplus.be.server.infrastructure")
public class JpaConfig {

    @Bean
    public PlatformTransactionManager transactionManager() {
        return new JpaTransactionManager();
    }
}