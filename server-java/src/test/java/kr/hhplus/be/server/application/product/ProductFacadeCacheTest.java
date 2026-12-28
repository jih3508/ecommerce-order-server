package kr.hhplus.be.server.application.product;

import org.junit.jupiter.api.AfterEach;
import kr.hhplus.be.server.domain.product.model.DomainProductRank;
import kr.hhplus.be.server.domain.product.service.ProductRankService;
import kr.hhplus.be.server.infrastructure.product.entity.ProductCategory;
import kr.hhplus.be.server.support.RedisCleanup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
class ProductFacadeCacheTest{

    private static final Logger log = LoggerFactory.getLogger(ProductFacadeCacheTest.class);
    @Autowired
    private ProductFacade productFacade;

    @Autowired
    private RedisCleanup redisCleanup;

    @MockitoBean
    private ProductRankService productRankService;

    @BeforeEach
    @AfterEach // 캐시를 남기면 다른 테스트의 랭킹 조회에 섞인다
    void setUp() {
        redisCleanup.flushAll();
    }

    @Test
    @DisplayName("todayProductRank 메서드 캐시 적용 테스트")
    public void 상품_랭킹_캐시() {
        // given: mock 데이터 준비
        List<DomainProductRank> mockRanks = new ArrayList<>();
        when(productRankService.todayProductRank()).thenReturn(mockRanks);

        // when: 동일한 메서드를 여러 번 호출
        productFacade.todayProductRank(); // 첫 번째 호출 - 캐시 저장
        productFacade.todayProductRank(); // 두 번째 호출 - 캐시에서 조회
        List<DomainProductRank> result = productFacade.todayProductRank(); // 세 번째 호출 - 캐시에서 조회

        log.info(result.toString());

        // then: 서비스는 한 번만 호출되어야 함 (캐시가 적용되었기 때문)
        verify(productRankService, times(1)).todayProductRank();
    }

    @Test
    @DisplayName("캐시에서 읽은 상품 랭킹도 원래 타입과 값으로 돌아온다")
    public void 상품_랭킹_캐시_역직렬화() {
        // given: 비어 있지 않은 랭킹
        DomainProductRank rank = DomainProductRank.builder()
                .productId(1L).productName("상품1").price(new BigDecimal("1000"))
                .category(ProductCategory.FOOD).rank(1).totalQuantity(150)
                .build();
        when(productRankService.todayProductRank()).thenReturn(List.of(rank));
        productFacade.todayProductRank(); // 캐시 저장

        // when: 캐시에서 조회
        List<DomainProductRank> cached = productFacade.todayProductRank();

        // then
        verify(productRankService, times(1)).todayProductRank();
        assertThat(cached.get(0)).usingRecursiveComparison().isEqualTo(rank);
    }

}
