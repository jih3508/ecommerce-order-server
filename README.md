# 이커머스 주문·결제 서버 (Java · Spring Boot)

잔액 충전, 주문/결제, 선착순 쿠폰, 인기 상품 API를 가진 이커머스 백엔드입니다. **같은 자원에 요청이 동시에 몰려도 잔액·쿠폰·재고가 어긋나지 않게 하는 것**을 중심으로 설계했습니다.

> 항해 플러스 백엔드 8기(2025.03 ~ 2025.06, 10주) 개인 과제의 최종 버전을 별도 저장소로 옮긴 것입니다. 주차별 진행 과정은 [원본 저장소](https://github.com/jih3508/hanghea_plus_backend_8th)에 있습니다.

## 기술 스택

Java 17 · Spring Boot 3.4 · JPA · MySQL · Redis(Redisson) · Kafka · Testcontainers · REST Assured · k6 · Docker Compose · Prometheus

## 핵심 설계

### 1. 동시 요청 정합성
- 포인트·쿠폰·재고 각각에 동시 요청을 보내는 테스트를 먼저 작성해 문제를 재현한 뒤 고쳤습니다.
  - [OrderFacadeConcurrencyTest](server-java/src/test/java/kr/hhplus/be/server/application/order/OrderFacadeConcurrencyTest.java) · [CouponFacadeConcurrencyTest](server-java/src/test/java/kr/hhplus/be/server/application/coupon/CouponFacadeConcurrencyTest.java) · [PointFacadeConcurrencyTest](server-java/src/test/java/kr/hhplus/be/server/application/product/PointFacadeConcurrencyTest.java)
- 자원마다 락을 다르게 골랐습니다.
  - 포인트(잔액)·사용자 쿠폰: DB 비관적 락 ([PointJpaRepository](server-java/src/main/java/kr/hhplus/be/server/infrastructure/point/PointJpaRepository.java), [UserCouponJpaRepository](server-java/src/main/java/kr/hhplus/be/server/infrastructure/user/UserCouponJpaRepository.java))
  - 주문 재고 차감: 상품별 Redis 분산 락
- 분산 락은 Simple·Spin·Pub/Sub 세 방식을 같은 인터페이스로 구현하고, `@DistributedLock` 어노테이션과 AOP로 적용했습니다. 락 AOP를 트랜잭션보다 바깥에서 실행해 **커밋이 끝난 뒤 락이 풀리도록** 순서를 정했습니다.
  - [domain/lock](server-java/src/main/java/kr/hhplus/be/server/domain/lock) · [common/lock](server-java/src/main/java/kr/hhplus/be/server/common/lock)

### 2. 커밋 뒤 후속 처리
- 주문 완료 뒤 외부 데이터 전송은 `@TransactionalEventListener(AFTER_COMMIT)`로 커밋 뒤 비동기 처리해, 롤백된 주문이 밖으로 나가지 않게 했습니다.
- 이후 주문 이벤트를 Kafka로 발행하도록 바꿨습니다.
  - [common/event/order](server-java/src/main/java/kr/hhplus/be/server/common/event/order)

### 3. Redis 활용
- 인기 상품 랭킹: Sorted Set ([ProductRankRedisRepository](server-java/src/main/java/kr/hhplus/be/server/infrastructure/product/ProductRankRedisRepository.java))
- 선착순 쿠폰 수량: Redis 원자적 감소
- 조회 캐시: Look-Aside 패턴

## 테스트

- 테스트 메서드 약 200개: 단위, 통합(Testcontainers로 MySQL·Kafka), E2E(REST Assured), 동시성
- k6 부하 테스트 스크립트: [docs/report/k6](docs/report/k6) (기준·피크·스파이크·스트레스 등)

## 설계 문서

| 문서 | 내용 |
|---|---|
| [요구사항 분석](docs/요구사항%20분석.md) | API 요구사항 |
| [ERD](docs/ERD.md) · [시퀀스](docs/시퀌스%20다이어그램.md) · [상태](docs/상태%20다이어그램.md) · [클래스](docs/클래스%20다이어그램.md) | 설계 다이어그램 |
| [분산 락 적용 보고서](docs/report/분산%20락%20적용%20보고서.md) | 락 키·범위 선정, 트랜잭션과 락 순서 |
| [캐시 적용 보고서](docs/report/캐시%20적용%20보고서.md) | 캐시 구간 선정, Look-Aside |
| [Redis 랭킹·쿠폰 설계](docs/report/Redis기반%20시스템%20설계및%20계선%20보고서.md) | Sorted Set 랭킹, 비동기 쿠폰 발급 |
| [Kafka 프로세스 개선](docs/report/카프카를%20활용한%20비즈니스%20프로세스%20개선%20보고서.md) | 주문·쿠폰 이벤트 분리 |
| [DB 성능 분석](docs/report/보고서.md) | 조회 병목, EXPLAIN ANALYZE |
| [부하 테스트 계획](docs/report/%20부하%20테스트%20계획%20및%20실행%20보고서.md) | 대상 API, 시나리오, 목표 지표 |
| [장애 대응 보고서](docs/report/장애%20대응%20및%20성능%20분석%20보고서.md) | 가상 장애 3종(트래픽 급증, DB 커넥션 풀 고갈, Redis 장애) 대응 |
| [MSA 전환 설계](docs/report/MSA%20아키텍처%20보고서.md) | 서비스 분리 설계(문서) |

## 실행

```bash
cd server-java
docker-compose up -d      # MySQL, Redis, Kafka
./gradlew bootRun
./gradlew test            # Docker 필요(Testcontainers)
```

API 목록과 상세 실행 방법은 [server-java/README.md](server-java/README.md)에 있습니다.
