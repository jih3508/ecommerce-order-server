package kr.hhplus.be.server.domain.coupon.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import kr.hhplus.be.server.common.dto.ApiExceptionResponse;
import kr.hhplus.be.server.common.util.RedisKeysPrefix;
import kr.hhplus.be.server.domain.coupon.model.CreateCoupon;
import kr.hhplus.be.server.domain.coupon.model.DomainCoupon;
import kr.hhplus.be.server.domain.coupon.repository.CouponRepository;
import kr.hhplus.be.server.infrastructure.coupon.entity.Coupon;
import kr.hhplus.be.server.infrastructure.coupon.entity.CouponType;
import kr.hhplus.be.server.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("쿠폰 서비스 통합 테스트")
class CouponServiceIntegrationTest extends IntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(CouponServiceIntegrationTest.class);

    @Autowired
    private CouponService service;

    @Autowired
    private CouponRepository repository;

    @Autowired
    private RedisTemplate<String, Long> redisTemplate;

    private final String redisKey = RedisKeysPrefix.COUPON_KEY_PREFIX;

    @BeforeEach
    void setUp() {
        CreateCoupon createCoupon = CreateCoupon.builder()
                .couponNumber(UUID.randomUUID().toString())
                .type(CouponType.FLAT)
                .discountPrice(new BigDecimal(5_000))
                .quantity(0)
                .startDateTime(LocalDateTime.of(2025, 1, 30, 0, 0))
                .endDateTime(LocalDateTime.of(2025, 12, 30, 12, 12))
                .build();

        repository.create(createCoupon);


        createCoupon = CreateCoupon.builder()
                .couponNumber(UUID.randomUUID().toString())
                .type(CouponType.FLAT)
                .discountPrice(new BigDecimal(5_000))
                .quantity(100)
                .startDateTime(LocalDateTime.of(2025, 1, 30, 0, 0))
                .endDateTime(LocalDateTime.of(2025, 12, 30, 12, 12))
                .build();

        repository.create(createCoupon);

    }

    @Test
    @DisplayName("조회시 쿠폰이 없는 경우")
    void 조회_쿠폰X(){
        // given
        Long couponId = 100L;

        // when, then
        assertThatThrownBy(() -> service.getCoupon(couponId))
                .isInstanceOf(ApiExceptionResponse.class)
                .hasMessage("쿠폰이 없습니다.");

    }

    @Test
    @DisplayName("조회시 쿠폰이 있을 경우")
    void 조회_쿠폰O(){
        // given
        Long couponId = 1L;

        //when
        DomainCoupon coupon = service.getCoupon(couponId);

        //then
        assertThat(coupon).isNotNull();
    }

    @Test
    @DisplayName("발급시 발급 불가능 한 쿠폰을 발급 할때")
    void 발급_쿠폰X(){

        //given
        Long couponId = 1L;

        //when
        assertThatThrownBy(() -> service.issueCoupon(couponId))
                .isInstanceOf(ApiExceptionResponse.class)
                .hasMessage("발급할 쿠폰이 없습니다.");


    }

    @Test
    @DisplayName("발급할 쿠폰이 있을 경우 쿠폰을 발급 한다.")
    void 발급_쿠폰O(){
        //given
        Long couponId = 2L;
        DomainCoupon coupon = service.getCoupon(couponId);

        //when
        DomainCoupon result = service.issueCoupon(couponId);

        //then
        assertThat(result).isNotNull();
        assertThat(result.getQuantity()).isEqualTo(coupon.getQuantity() - 1);

    }

    @Test
    @DisplayName("쿠폰 개수가 부족할때 테스트")
    void 발급_쿠폰_개수_부족(){

        //given
        Long couponId = 1L;
        redisTemplate.opsForValue().set(RedisKeysPrefix.COUPON_KEY_PREFIX + couponId, 0L);

        //when
        assertThatThrownBy(() -> service.checkCouponCounter(couponId))
                .isInstanceOf(ApiExceptionResponse.class)
                .hasMessage("쿠폰 개수가 부족합니다.");
    }

    @Test
    @DisplayName("쿠폰 개수가 있을때 쿠폰을 차감 시킨다.")
    void 발급_쿠폰_개수_충분(){
        //given
        Long couponId = 1L;
        redisTemplate.opsForValue().set(RedisKeysPrefix.COUPON_KEY_PREFIX + couponId, 100L);

        //when
        service.checkCouponCounter(couponId);

        //then
        Long count = redisTemplate.opsForValue().get(RedisKeysPrefix.COUPON_KEY_PREFIX + couponId);
        assertThat(count).isEqualTo(99L);
    }

    @Test
    @DisplayName("쿠폰 원복 -> 개수 증가 테스트")
    void 발급_쿠폰_개수_증가(){
        //given
        Long couponId = 1L;
        redisTemplate.opsForValue().set(RedisKeysPrefix.COUPON_KEY_PREFIX + couponId, 100L);

        // when
        service.resetCouponCounter(couponId);


        // then
        Long count = redisTemplate.opsForValue().get(RedisKeysPrefix.COUPON_KEY_PREFIX + couponId);
        assertThat(count).isEqualTo(101L);
    }

    @Test
    @DisplayName("수량이 없을 때 온 발급 요청은 수량을 음수로 만들지 않아, 되돌린 쿠폰을 다시 발급할 수 있다.")
    void 발급_쿠폰_원복_후_재발급(){
        //given: 1개 남은 쿠폰을 한 요청이 가져가고, 다른 요청들은 수량 부족으로 실패
        Long couponId = 1L;
        redisTemplate.opsForValue().set(RedisKeysPrefix.COUPON_KEY_PREFIX + couponId, 1L);
        service.checkCouponCounter(couponId);
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> service.checkCouponCounter(couponId))
                    .isInstanceOf(ApiExceptionResponse.class);
        }

        // when: 먼저 가져간 요청이 발급에 실패해 수량을 되돌림
        service.resetCouponCounter(couponId);

        // then
        assertThat(redisTemplate.opsForValue().get(RedisKeysPrefix.COUPON_KEY_PREFIX + couponId)).isEqualTo(1L);
        assertThatCode(() -> service.checkCouponCounter(couponId)).doesNotThrowAnyException();
    }
}
