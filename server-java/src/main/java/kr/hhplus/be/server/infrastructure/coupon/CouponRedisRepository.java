package kr.hhplus.be.server.infrastructure.coupon;

import java.util.List;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import kr.hhplus.be.server.common.util.RedisKeysPrefix;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CouponRedisRepository {

    private final RedisTemplate<String, Long> redisTemplate;

    // 남은 수량이 있을 때만 줄인다. 먼저 줄이고 나서 확인하면 수량이 음수로 내려가,
    // 발급 실패로 되돌린 수량(increaseCoupon)이 묻혀 남은 쿠폰을 아무도 받지 못한다
    private static final DefaultRedisScript<Long> DECREASE_SCRIPT = new DefaultRedisScript<>(
            "if tonumber(redis.call('get', KEYS[1]) or '0') > 0 then redis.call('decr', KEYS[1]) return 1 else return 0 end",
            Long.class);

    public Boolean decreaseCoupon(long couponId) {
        String key = RedisKeysPrefix.COUPON_KEY_PREFIX + couponId;
        Long decreased = redisTemplate.execute(DECREASE_SCRIPT, List.of(key));
        return decreased != null && decreased == 1L;
    }

    public void increaseCoupon(long couponId) {
        String key = RedisKeysPrefix.COUPON_KEY_PREFIX + couponId;
        redisTemplate.opsForValue().increment(key);
    }


}
