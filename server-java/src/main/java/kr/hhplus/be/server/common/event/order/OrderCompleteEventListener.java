package kr.hhplus.be.server.common.event.order;

import kr.hhplus.be.server.domain.order.model.OrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderCompleteEventListener {

    private final ExternalDataTransmissionPublisher orderEventProducer;

    /*
     * 주문 트랜잭션이 커밋된 뒤에만 Kafka로 주문 이벤트를 발행한다.
     * 롤백된 주문은 이벤트가 나가지 않는다. 실제 외부 전송은 Kafka 컨슈머(ExternalDataTransmissionProcessor)가 재시도와 함께 처리한다.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, value = OrderEvent.class)
    public void handler(OrderEvent event) {
        log.info("주문 커밋 완료, 주문 이벤트 발행: {}", event.getOrder().getOrderNumber());
        orderEventProducer.sendOrderEvent(event);
    }
}
