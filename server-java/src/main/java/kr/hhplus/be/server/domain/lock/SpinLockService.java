package kr.hhplus.be.server.domain.lock;

import org.springframework.data.redis.core.script.DefaultRedisScript;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@Slf4j
@RequiredArgsConstructor
public class SpinLockService implements LockServiceTemplate {


    private final RedisTemplate<String, String> redisTemplate;
    private static final long RETRY_DELAY_MS = 100L;
    private static final int MAX_RETRIES = 30;

    @Override
    public <T> T executeWithLock(String key, Long waitTime, Long leaseTime, TimeUnit timeUnit, LockCallback<T> callback) throws Throwable{
        log.debug("락 획득 시도: {}", key);
        String token = spinLock(key, leaseTime, timeUnit);
        try {
            return callback.doInLock();
        } finally {
            unLock(key, token);
        }
    }

    @Override
    public <T> T executeWithLockList(List<String> keys, Long waitTime, Long leaseTime, TimeUnit timeUnit, LockCallback<T> callback) throws Throwable{
        // 데드락 방지를 위해 키 정렬
        keys.sort(String.CASE_INSENSITIVE_ORDER);
        // 획득한 락과 토큰 (획득 순서 유지)
        Map<String, String> acquiredLocks = new LinkedHashMap<>();
        try {
            for (String key : keys) {
                log.debug("락 획득 시도: {}", key);
                // 획득에 성공한 락만 기록한다(실패하면 예외가 나고 finally에서 기록된 것만 해제)
                acquiredLocks.put(key, spinLock(key, leaseTime, timeUnit));
            }
            return callback.doInLock();
        } finally {
            releaseAllLocks(acquiredLocks);
        }
    }

    // 락을 얻을 때까지 RETRY_DELAY_MS 간격으로 최대 MAX_RETRIES번 다시 시도한다
    private String spinLock(String key, Long leaseTime, TimeUnit timeUnit) {
        for (int retryCount = 0; ; retryCount++) {
            String token = lock(key, leaseTime, timeUnit);
            if (token != null) {
                return token;
            }
            if (retryCount >= MAX_RETRIES) {
                throw new IllegalStateException("락 획득 시도 횟수 초과: " + key);
            }
            log.debug("Waiting for spin lock, key: {}, attempt: {}", key, retryCount + 1);
            try {
                Thread.sleep(RETRY_DELAY_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("락 획득 중 인터럽트 발생: " + key, e);
            }
        }
    }

    // 획득한 모든 락을 해제하는 헬퍼 메소드 (획득한 순서의 역순)
    private void releaseAllLocks(Map<String, String> acquiredLocks) {
        List<Map.Entry<String, String>> entries = new ArrayList<>(acquiredLocks.entrySet());
        Collections.reverse(entries);
        for (Map.Entry<String, String> entry : entries) {
            try {
                unLock(entry.getKey(), entry.getValue());
                log.debug("락 해제 완료: {}", entry.getKey());
            } catch (Exception e) {
                log.error("락 해제 중 오류 발생: {}", entry.getKey(), e);
            }
        }
        acquiredLocks.clear();
    }

    // 내가 건 락일 때만 지운다(값 비교 후 삭제를 Lua로 원자적으로 처리)
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private String lock(String key, Long leaseTime, TimeUnit timeUnit) {
        // 서버·스레드가 달라도 겹치지 않는 토큰을 값으로 저장한다
        String token = UUID.randomUUID().toString();
        boolean acquired = Boolean.TRUE.equals(redisTemplate.opsForValue()
                .setIfAbsent(key, token, leaseTime, timeUnit));
        return acquired ? token : null;
    }

    private void unLock(String key, String token){
        Long deleted = redisTemplate.execute(UNLOCK_SCRIPT, List.of(key), token);
        if (deleted == null || deleted == 0L) {
            log.warn("락이 이미 만료됐거나 다른 요청의 락이라 지우지 않음: {}", key);
        }
    }
}
