# 이커머스 주문·결제 서버 (Java · Spring Boot)

잔액 충전, 주문/결제, 선착순 쿠폰, 인기 상품 API를 가진 이커머스 백엔드입니다. **같은 자원에 요청이 동시에 몰려도 잔액·쿠폰·재고가 어긋나지 않게 하는 것**을 중심으로 설계했습니다.

> 항해 플러스 백엔드 8기(2025.03 ~ 2025.06, 10주) 개인 과제의 최종 버전을 별도 저장소로 옮긴 것입니다. 주차별 진행 과정은 [원본 저장소](https://github.com/jih3508/hanghea_plus_backend_8th)에 있습니다.

## 기술 스택

Java 17 · Spring Boot 3.4 · JPA · MySQL · Redis(Redisson) · Kafka · Testcontainers · MockMvc · k6 · Docker Compose · Prometheus

## 핵심 설계

### 1. 동시 요청 정합성
- 포인트·쿠폰·재고 각각에 동시 요청을 보내는 테스트를 먼저 작성해 문제를 재현한 뒤 고쳤습니다.
  - [OrderFacadeConcurrencyTest](server-java/src/test/java/kr/hhplus/be/server/application/order/OrderFacadeConcurrencyTest.java) · [CouponFacadeConcurrencyTest](server-java/src/test/java/kr/hhplus/be/server/application/coupon/CouponFacadeConcurrencyTest.java) · [PointFacadeConcurrencyTest](server-java/src/test/java/kr/hhplus/be/server/application/product/PointFacadeConcurrencyTest.java)
- 자원마다 락을 다르게 골랐습니다.
  - 포인트(잔액)·사용자 쿠폰: DB 비관적 락 ([PointJpaRepository](server-java/src/main/java/kr/hhplus/be/server/infrastructure/point/PointJpaRepository.java), [UserCouponJpaRepository](server-java/src/main/java/kr/hhplus/be/server/infrastructure/user/UserCouponJpaRepository.java))
  - 주문 재고 차감: 상품별 Redis 분산 락
- 분산 락은 Simple·Spin·Pub/Sub 세 방식을 같은 인터페이스로 구현하고, `@DistributedLock` 어노테이션과 AOP로 적용했습니다. 락 AOP를 트랜잭션보다 바깥에서 실행해 **커밋이 끝난 뒤 락이 풀리도록** 순서를 정했습니다.
  - 주문에는 Redisson(Pub/Sub) 락을 쓰고, 락 유지 시간을 고정하지 않아(watchdog) 트랜잭션이 길어져도 커밋 전에 락이 풀리지 않게 했습니다.
  - Simple·Spin 락은 비교용 구현입니다. 락 값에 요청마다 다른 토큰을 넣고, 해제할 때 Lua 스크립트로 "내 토큰일 때만 삭제"해 만료 뒤 남의 락을 지우지 않게 했습니다.
  - [domain/lock](server-java/src/main/java/kr/hhplus/be/server/domain/lock) · [common/lock](server-java/src/main/java/kr/hhplus/be/server/common/lock)

### 2. 커밋 뒤 후속 처리
- 주문 트랜잭션 안에서는 스프링 이벤트만 발행하고, `@TransactionalEventListener(AFTER_COMMIT)` 리스너가 **커밋이 끝난 뒤에만** Kafka로 주문 이벤트를 보냅니다. 롤백된 주문은 이벤트가 나가지 않습니다.
- 외부 전송은 Kafka 컨슈머가 맡고, 실패하면 `@RetryableTopic`으로 재시도합니다.
- 한계: 커밋 직후 Kafka 발행이 실패하면 이벤트가 유실될 수 있습니다. 이를 막으려면 Outbox 패턴(이벤트를 주문과 같은 트랜잭션으로 DB에 저장한 뒤 따로 발행)이 필요합니다.
  - [common/event/order](server-java/src/main/java/kr/hhplus/be/server/common/event/order)

### 3. Redis 활용
- 인기 상품 랭킹: Sorted Set ([ProductRankRedisRepository](server-java/src/main/java/kr/hhplus/be/server/infrastructure/product/ProductRankRedisRepository.java))
- 선착순 쿠폰 수량: Redis 원자적 감소
- 조회 캐시: Look-Aside 패턴

## 테스트

- 테스트 메서드 약 200개: 단위, 통합(Testcontainers로 MySQL·Redis·Kafka), E2E(MockMvc), 동시성
- 단위·컨트롤러 테스트는 Docker 없이 실행됩니다. 통합·동시성·E2E 테스트는 MySQL·Redis·Kafka를 Testcontainers로 직접 띄우므로 Docker만 켜져 있으면 됩니다(Kafka가 `localhost:9092`를 쓰므로 이 포트는 비워 두세요).
- k6 부하 테스트 스크립트: [docs/report/k6](docs/report/k6) (기준·피크·스파이크·스트레스 등)

## 설계 문서

| 문서 | 내용 |
|---|---|
| [요구사항 분석](docs/요구사항%20분석.md) | API 요구사항 |
| [ERD](docs/ERD.md) · [시퀀스](docs/시퀀스%20다이어그램.md) · [상태](docs/상태%20다이어그램.md) · [클래스](docs/클래스%20다이어그램.md) | 설계 다이어그램 |
| [분산 락 적용 보고서](docs/report/분산%20락%20적용%20보고서.md) | 락 키·범위 선정, 트랜잭션과 락 순서 |
| [캐시 적용 보고서](docs/report/캐시%20적용%20보고서.md) | 캐시 구간 선정, Look-Aside |
| [Redis 랭킹·쿠폰 설계](docs/report/Redis%20기반%20시스템%20설계%20및%20개선%20보고서.md) | Sorted Set 랭킹, 비동기 쿠폰 발급 |
| [Kafka 프로세스 개선](docs/report/카프카를%20활용한%20비즈니스%20프로세스%20개선%20보고서.md) | 주문·쿠폰 이벤트 분리 |
| [DB 성능 분석](docs/report/보고서.md) | 조회 병목, EXPLAIN ANALYZE |
| [성능 재측정 결과](docs/report/measure/README.md) | 인덱스·캐시 전후 비교, 원본 결과, 실행 방법 |
| [부하 테스트 계획](docs/report/부하%20테스트%20계획%20및%20실행%20보고서.md) | 대상 API, 시나리오, 목표 지표 |
| [장애 대응 보고서](docs/report/장애%20대응%20및%20성능%20분석%20보고서.md) | 가상 장애 3종(트래픽 급증, DB 커넥션 풀 고갈, Redis 장애) 대응 |
| [MSA 전환 설계](docs/report/MSA%20아키텍처%20보고서.md) | 서비스 분리 설계(문서) |

## 실행

```bash
cd server-java
docker-compose up -d      # MySQL, Redis, Kafka
./gradlew bootRun
./gradlew test            # Docker 필요(Testcontainers + docker-compose의 Redis·Kafka)
```

API 목록과 상세 실행 방법은 [server-java/README.md](server-java/README.md)에 있습니다.

## 정리 기록 (2026-12)

과제 제출 뒤 다시 읽으며 고친 것들입니다.

- 주문 이벤트가 커밋 전에 Kafka로 나가던 문제 → 커밋 뒤 발행으로 변경
- 주문 시 쿠폰 ID 자리에 상품 ID가 들어가고, 쿠폰이 사용 처리되지 않던 문제 → 수정, `is_used` 의미(1 = 사용함) 통일, (user_id, coupon_id) 유니크 제약 추가
- 쿠폰 발급 실패를 삼키고 성공으로 응답하던 문제 → 수량을 되돌린 뒤 예외 전파
- 주문이 두 번 저장되던 문제(`OrderService.create`) → 한 번만 저장
- 음수 금액 충전이 통과하던 문제(`DomainPoint.charge`) → 금액을 먼저 검증
- 요청 검증(`@Valid`)이 의존성 누락으로 동작하지 않던 문제 → `spring-boot-starter-validation` 추가
- 직접 만든 락이 남의 락을 지울 수 있던 문제 → 토큰 비교 후 삭제
- 주문번호 형식 오류, 할인 금액 누적 계산 오류, 결제 실패 시 랭킹을 잘못 깎던 코드 수정
- 깨져 있던 단위·컨트롤러 테스트 정리(경로 `/api` 반영, 중복 목 제거, 실제로 메서드를 호출하지 않던 테스트 수정)
