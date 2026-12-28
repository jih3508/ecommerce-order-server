package kr.hhplus.be.server.domain.order.model;

import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@ToString
@NoArgsConstructor // Kafka 컨슈머가 JSON에서 객체를 만들 때 필요하다
@AllArgsConstructor
@Builder
public class DomainOrderItem {

    private Long id;

    private Long orderId;

    private Long productId;

    private Long couponId;

    private BigDecimal totalPrice;

    private Integer quantity;
}
