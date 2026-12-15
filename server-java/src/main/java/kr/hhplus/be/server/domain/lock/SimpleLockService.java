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
public class SimpleLockService implements LockServiceTemplate {

    private final RedisTemplate<String, String> redisTemplate;

    @Override
    public <T> T executeWithLock(String key, Long waitTime, Long leaseTime, TimeUnit timeUnit ,LockCallback<T> callback) throws Throwable{
        log.debug("락 획득 시도: {}", key);
        // SETNX(값이 없을 때만 저장)로 한 번만 시도한다
        String token = lock(key, leaseTime, timeUnit);
        if (token == null) {
            throw new IllegalStateException("Failed to acquire Simple lock for key: " + key);
        }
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
                String token = lock(key, leaseTime, timeUnit);
                if (token == null) {
                    // 실패하면 finally에서 이미 획득한 락만 해제된다
                    throw new IllegalStateException("Failed to acquire Simple lock for key: " + key);
                }
                acquiredLocks.put(key, token);
            }
            return callback.doInLock();
        } finally {
            releaseAllLocks(acquiredLocks);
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
