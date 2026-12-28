package kr.hhplus.be.server.domain.point.service;

import org.springframework.transaction.annotation.Transactional;
import kr.hhplus.be.server.common.dto.ApiExceptionResponse;
import kr.hhplus.be.server.domain.point.model.DomainPoint;
import kr.hhplus.be.server.domain.point.model.UpdatePoint;
import kr.hhplus.be.server.domain.point.repository.PointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class PointService {

    private final PointRepository repository;

    /*
     * method: getPoint
     * description: 포인트 조회
     */

    public DomainPoint getPoint(Long userID) {

        // 단순 조회는 잠그지 않는다(읽기 전용 트랜잭션에서 for update를 쓰면 MySQL이 거부한다)
        return repository.findByUserId(userID)
                .orElseThrow(() -> new ApiExceptionResponse(HttpStatus.NOT_FOUND, "포인트를 찾을 수 없습니다."));
    }

    /*
     * method: getPointForUpdate
     * description: 충전·사용 전에 행을 잠그고 조회
     */
    private DomainPoint getPointForUpdate(Long userID) {
        return repository.findByUserIdLock(userID)
                .orElseThrow(() -> new ApiExceptionResponse(HttpStatus.NOT_FOUND, "포인트를 찾을 수 없습니다."));
    }

    /*
     * method: charge
     * description: 포인트 충전
     */
    @Transactional
    public DomainPoint charge(Long userID, BigDecimal amount) {

        DomainPoint point = this.getPointForUpdate(userID);

        point.charge(amount);

        return repository.update(
                UpdatePoint.builder()
                        .pointId(point.getId())
                        .point(point.getPoint())
                        .build()
        );
    }

    /*
     * method: use
     * description: 포인트 사용
     */

    @Transactional
    public DomainPoint use(Long userID, BigDecimal amount) {
        DomainPoint point = this.getPointForUpdate(userID);
        point.use(amount);

        return repository.update(
                UpdatePoint.builder()
                        .pointId(point.getId())
                        .point(point.getPoint())
                        .build()
        );
    }

    public DomainPoint create(Long userId) {
        return repository.create(userId);
    }
}
