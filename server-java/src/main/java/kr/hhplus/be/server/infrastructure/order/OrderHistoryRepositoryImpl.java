package kr.hhplus.be.server.infrastructure.order;

import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronization;
import lombok.extern.slf4j.Slf4j;
import kr.hhplus.be.server.domain.order.model.CreateOrderProductHistory;
import kr.hhplus.be.server.domain.order.model.DomainOrderProductHistory;
import kr.hhplus.be.server.domain.order.repository.OrderProductHistoryRepository;
import kr.hhplus.be.server.domain.order.vo.OrderHistoryProductGroupVo;
import kr.hhplus.be.server.infrastructure.order.entity.OrderProductHistory;
import kr.hhplus.be.server.infrastructure.product.ProductRankRedisRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderHistoryRepositoryImpl implements OrderProductHistoryRepository {

    private final OrderProductHistoryJpaRepository repository;

    private final ProductRankRedisRepository redisRepository;

    @Override
    public DomainOrderProductHistory create(CreateOrderProductHistory create) {
        DomainOrderProductHistory history = repository.save(OrderProductHistory.create(create)).toDomain();
        increaseRankAfterCommit(create);
        return history;
    }

    /*
     * method: increaseRankAfterCommit
     * description: 주문이 커밋된 뒤에만 Redis 랭킹을 올린다. Redis는 DB와 같이 롤백되지 않아, 먼저 올리면 실패한 주문도 판매량에 남는다
     */
    private void increaseRankAfterCommit(CreateOrderProductHistory create) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            redisRepository.save(create);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    redisRepository.save(create);
                } catch (RuntimeException e) {
                    // 주문은 이미 커밋됐으므로 랭킹 반영 실패를 주문 실패로 돌려주지 않는다
                    log.error("상품 랭킹 반영 실패: {}", create, e);
                }
            }
        });
    }

    @Override
    public List<OrderHistoryProductGroupVo> findGroupByProductIdThreeDays() {
        LocalDateTime today = LocalDateTime.now();
        LocalDateTime startDate = today.minusDays(3)
                .withHour(0)
                .withMinute(0)
                .withSecond(0)
                .withNano(0);

        return repository.findGroupByProductIdThreeDays(startDate);
    }

    @Override
    public List<DomainOrderProductHistory> findByOrderId(Long orderId) {
        return repository.findByOrderId(orderId)
                .stream().map(OrderProductHistory::toDomain).toList();
    }
}
