package controller.external;

import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.Post;
import model.dto.response.test.DonateConcurrencyTestResponse;
import service.external.DonateConcurrencyTestService;

// 테스트용 라우터 (인증 없음, 운영 배포 전 제거)
public class TestRouter extends BaseRouter {

    private final DonateConcurrencyTestService donateConcurrencyTestService;

    public TestRouter(DonateConcurrencyTestService donateConcurrencyTestService) {
        super("/test");
        this.donateConcurrencyTestService = donateConcurrencyTestService;
    }

    // 잔여 수량 1개인 리워드에 2명이 동시에 후원하는 동시성 테스트 실행
    @Post("/donate-concurrency")
    public DonateConcurrencyTestResponse runDonateConcurrencyTest() {
        return donateConcurrencyTestService.run();
    }
}
