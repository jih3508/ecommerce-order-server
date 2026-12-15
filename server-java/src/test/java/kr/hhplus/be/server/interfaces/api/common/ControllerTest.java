package kr.hhplus.be.server.interfaces.api.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.hhplus.be.server.application.coupon.CouponFacade;
import kr.hhplus.be.server.application.point.PointFacade;
import kr.hhplus.be.server.application.product.ProductFacade;
import kr.hhplus.be.server.interfaces.api.coupon.CouponController;
import kr.hhplus.be.server.interfaces.api.order.OrderController;
import kr.hhplus.be.server.interfaces.api.point.PointController;
import kr.hhplus.be.server.interfaces.api.product.ProductController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import kr.hhplus.be.server.domain.user.service.UserService;
import kr.hhplus.be.server.application.order.OrderFacade;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
        PointController.class,
        ProductController.class,
        OrderController.class,
        CouponController.class,
})
public abstract class ControllerTest {

    @Autowired
    public MockMvc mockMvc;

    @Autowired
    public ObjectMapper objectMapper;

    // 하위 테스트가 같이 쓰는 목. 하위 클래스에서 다시 선언하면 중복 오류가 나므로 여기서만 선언한다
    @MockitoBean
    protected PointFacade pointFacade;

    @MockitoBean
    protected ProductFacade productFacade;

    @MockitoBean
    protected CouponFacade couponFacade;

    @MockitoBean
    protected OrderFacade orderFacade;

    // UserValidationInterceptor가 필요로 함
    @MockitoBean
    protected UserService userService;


}
