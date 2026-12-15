package kr.hhplus.be.server.application.order.scheduler;

import kr.hhplus.be.server.application.order.OrderFacade;
import kr.hhplus.be.server.interfaces.sceduler.order.OrderScheduler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderSchedulerTest {

    @InjectMocks
    private OrderScheduler scheduler;

    @Mock
    private OrderFacade facade;

    @Test
    @DisplayName("매일 자정 스케줄러가 랭킹 갱신을 호출한다")
    void saveRank(){
        // when
        scheduler.makeRank();

        // then
        verify(facade, times(1)).updateRank();
    }
}
