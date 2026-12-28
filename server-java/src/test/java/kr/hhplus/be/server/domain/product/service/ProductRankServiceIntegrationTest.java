package kr.hhplus.be.server.domain.product.service;

import java.math.BigDecimal;
import kr.hhplus.be.server.infrastructure.product.entity.ProductCategory;
import kr.hhplus.be.server.domain.product.model.CreateProduct;
import kr.hhplus.be.server.domain.product.repository.ProductRepository;
import kr.hhplus.be.server.common.util.RedisKeysPrefix;
import kr.hhplus.be.server.domain.product.model.CreateProductRank;
import kr.hhplus.be.server.domain.product.model.DomainProductRank;
import kr.hhplus.be.server.domain.product.repository.ProductRankRepository;
import kr.hhplus.be.server.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("상품 랭킹 통합 테스트")
class ProductRankServiceIntegrationTest extends IntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(ProductRankServiceIntegrationTest.class);

    @Autowired
    private ProductRankService service;

    @Autowired
    private ProductRankRepository repository;

    @Autowired
    private RedisTemplate<String, Long> redisTemplate;

    private String redisKey = RedisKeysPrefix.PRODUCT_RANK_KEY_PREFIX;

    private DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");


    @Autowired
    private ProductRepository productRepository;

    @BeforeEach
    void setUp(){
        // 랭킹이 참조하는 상품 (id 1 ~ 9)
        for (int i = 1; i < 10; i++) {
            productRepository.create(CreateProduct.builder()
                    .name("상품" + i)
                    .productNumber("P" + i)
                    .price(BigDecimal.valueOf(1_000))
                    .category(ProductCategory.ETC)
                    .build());
        }
    }


    @Test
    @DisplayName("상품 이력 저장 테스트")
    void 상품_이력_저장(){
        //given
        CreateProductRank rank1 = new CreateProductRank(1L, 1, 1000);
        CreateProductRank rank2 = new CreateProductRank(2L, 2, 500);
        CreateProductRank rank3 = new CreateProductRank(3L, 3, 200);
        CreateProductRank rank4 = new CreateProductRank(4L, 4, 100);
        List<CreateProductRank> ranks = List.of(rank1, rank2, rank3, rank4);

        //when
        service.save(ranks);
        List<DomainProductRank> result = repository.findAllProductRank();

        //then
        assertThat(result).hasSize(4);


    }

    @Test
    @DisplayName("오늘 상품 이력 조회 테스트")
    void 상품_조회_테스트(){
        //given: 랭킹 조회는 Redis의 어제 날짜 키를 읽는다
        String yesterday = LocalDate.now().minusDays(1).format(DATE_FORMATTER);
        redisTemplate.opsForZSet().add(redisKey + yesterday, 1L, 100);
        redisTemplate.opsForZSet().add(redisKey + yesterday, 2L, 1000);
        redisTemplate.opsForZSet().add(redisKey + yesterday, 3L, 200);
        redisTemplate.opsForZSet().add(redisKey + yesterday, 4L, 500);

        // when
        List<DomainProductRank> result = service.todayProductRank();

        // then: 판매량이 많은 순서
        assertThat(result).extracting(DomainProductRank::getProductId).containsExactly(2L, 4L, 3L, 1L);
        assertThat(result).extracting(DomainProductRank::getRank).containsExactly(1, 2, 3, 4);
    }

    @Test
    @DisplayName("최근 3일 주문 데이터 가져오기 테스트")
    void 레디스_최근_3일(){
        //given
        LocalDate today = LocalDate.now();
        String yesterday = today.minusDays(1).format(DATE_FORMATTER);

        for (long i = 1; i < 10; i++) {
            redisTemplate.opsForZSet().add(redisKey + yesterday, i, i * 10);
        }


        // when
        List<DomainProductRank> result = service.todayProductRank();

        // then
        // 상위 5개만
        assertThat(result).extracting(DomainProductRank::getProductId).containsExactly(9L, 8L, 7L, 6L, 5L);

    }
}