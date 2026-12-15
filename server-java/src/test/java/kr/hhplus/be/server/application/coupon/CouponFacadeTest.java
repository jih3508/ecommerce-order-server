package kr.hhplus.be.server.application.coupon;

import kr.hhplus.be.server.common.dto.ApiExceptionResponse;
import kr.hhplus.be.server.domain.coupon.model.DomainCoupon;
import kr.hhplus.be.server.domain.user.model.DomainUserCoupon;
import kr.hhplus.be.server.infrastructure.coupon.entity.Coupon;
import kr.hhplus.be.server.infrastructure.coupon.entity.CouponType;
import kr.hhplus.be.server.domain.coupon.service.CouponService;
import kr.hhplus.be.server.domain.user.model.DomainUser;
import kr.hhplus.be.server.infrastructure.user.entity.User;
import kr.hhplus.be.server.infrastructure.user.entity.UserCoupon;
import kr.hhplus.be.server.domain.user.service.UserCouponService;
import kr.hhplus.be.server.domain.user.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponFacadeTest {

    @InjectMocks
    private CouponFacade facade;

    @Mock
    private CouponService service;

    @Mock
    private UserService userService;

    @Mock
    private UserCouponService userCouponService;


    @Test
    @DisplayName("발급시 없는 회원 처리")
    void 발급_없는_회원(){

        CouponIssueCommand command = mock(CouponIssueCommand.class);
        //given, when
        when(userService.findById(anyLong())).thenThrow(new ApiExceptionResponse(HttpStatus.NOT_FOUND, "없는 사용자 입니다."));

        // then
        assertThatThrownBy(()-> facade.issue(command)).isInstanceOf(ApiExceptionResponse.class);
        verify(service, never()).issueCoupon(anyLong());
        verify(userCouponService, never()).issue(any(),any());
    }

    @Test
    @DisplayName("쿠폰 발급 개수가 보족해서 오류가 날 경우")
    void 쿠폰_개수_부족(){

        // given
        CouponIssueCommand command = CouponIssueCommand.builder()
                .userId(1L)
                .couponId(1L)
                .build();

        DomainUser user = DomainUser.builder()
                .id(1L)
                .userId("test")
                .name("테스터")
                .build();


        Coupon coupon = Coupon.builder()
                .id(1L)
                .couponNumber(UUID.randomUUID().toString())
                .type(CouponType.FLAT)
                .discountPrice(new BigDecimal(5_000))
                .quantity(0)
                .startDateTime(LocalDateTime.of(2025, 1, 30, 0, 0))
                .endDateTime(LocalDateTime.of(2025, 3, 30, 12, 12))
                .build();

        // when
        // Redis 수량 차감 단계에서 수량이 부족하면 바로 실패한다
        doThrow(new ApiExceptionResponse(HttpStatus.BAD_REQUEST, "쿠폰 개수가 부족합니다."))
                .when(service).checkCouponCounter(1L);

        // then
        assertThatThrownBy(()-> facade.issue(command)).isInstanceOf(ApiExceptionResponse.class);
        verify(userCouponService, never()).issue(any(),any());

    }

    @Test
    @DisplayName("쿠폰 정상 발급")
    void 쿠폰_발급(){
        // given
        CouponIssueCommand command = CouponIssueCommand.builder()
                .userId(1L)
                .couponId(1L)
                .build();

        DomainUser user = DomainUser.builder()
                .id(1L)
                .userId("test")
                .name("테스터")
                .build();


        DomainCoupon coupon = DomainCoupon.builder()
                .id(1L)
                .couponNumber(UUID.randomUUID().toString())
                .type(CouponType.FLAT)
                .discountPrice(new BigDecimal(5_000))
                .quantity(1000)
                .startDateTime(LocalDateTime.of(2025, 1, 30, 0, 0))
                .endDateTime(LocalDateTime.of(2025, 3, 30, 12, 12))
                .build();


        // when
        when(userService.findById(1L)).thenReturn(user);
        facade.issue(command);

        // then
        verify(service, times(1)).checkCouponCounter(1L);
        verify(userCouponService, times(1)).issue(1L, 1L);
        verify(service, never()).resetCouponCounter(anyLong());
    }

    @Test
    @DisplayName("쿠폰 발급 중 실패하면 Redis 수량을 되돌리고 예외를 그대로 던진다")
    void 쿠폰_발급_실패시_수량_복구(){
        // given
        CouponIssueCommand command = CouponIssueCommand.builder()
                .userId(1L)
                .couponId(1L)
                .build();
        when(userService.findById(1L)).thenThrow(new ApiExceptionResponse(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."));

        // when & then
        assertThatThrownBy(() -> facade.issue(command)).isInstanceOf(ApiExceptionResponse.class);
        verify(service, times(1)).resetCouponCounter(1L);
        verify(userCouponService, never()).issue(any(), any());

    }


    @Test
    void 사용자_쿠폰_조회() {
        // given
        Long userId = 1L;
        User user = mock(User.class);

        DomainUserCoupon coupon1 = DomainUserCoupon.builder()
                .id(101L)
                .couponId(101L)
                .isUsed(false)
                .couponNumber("COUPON101")
                .type(CouponType.FLAT)
                .discountPrice(new BigDecimal("1000"))
                .rate(null)
                .build();

        DomainUserCoupon coupon2 = DomainUserCoupon.builder()
                .id(102L)
                .couponId(102L)
                .isUsed(true)
                .couponNumber("COUPON102")
                .type(CouponType.RATE)
                .discountPrice(null)
                .rate(10)
                .build();

        DomainUserCoupon coupon3 = DomainUserCoupon.builder()
                .id(103L)
                .couponId(103L)
                .isUsed(false)
                .couponNumber("COUPON103")
                .type(CouponType.FLAT)
                .discountPrice(new BigDecimal("2000"))
                .rate(null)
                .build();


        when(userCouponService.getUserCoupons(userId)).thenReturn(List.of(coupon1, coupon2, coupon3));

        // when
        List<CouponMeCommand> result = facade.getMeCoupons(userId);

        // then
        assertThat(result).hasSize(3);

        assertThat(result).extracting("couponId").containsExactly(101L, 102L, 103L);
        assertThat(result).extracting("couponNumber").containsExactly("COUPON101", "COUPON102", "COUPON103");
        assertThat(result).extracting("type").containsExactly(CouponType.FLAT, CouponType.RATE, CouponType.FLAT);
        assertThat(result).extracting("isUsed").containsExactly(false, true, false);

        verify(userCouponService).getUserCoupons(userId);
    }
}