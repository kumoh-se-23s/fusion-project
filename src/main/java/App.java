import Scheduler.ProjectExpiredScheduler;
import com.minihttp.MiniHttp;
import com.minihttp.config.ServerConfig;
import config.AppLifespan;
import config.AuthProperties;
import config.CorsConfig;
import controller.external.*;
import controller.internal.*;
import exception.AppException;
import exception.BusinessException;
import exception.DatabaseException;
import exception.StructureException;
import handler.AppExceptionHandler;
import handler.BusinessExceptionHandler;
import handler.DataBaseExceptionHandler;
import handler.StructureExceptionHandler;
import service.OAuthClient;
import service.internal.AdminProjectControlService;
import util.RedisUtil;

import java.net.http.HttpClient;


public class App {
    public static void main(String[] args) throws Exception {

        // 자동 주입이 안 되는 것만 직접 등록 (OAuthClient: HttpClient·String 생성자 인자)
        RedisUtil redisUtil = new RedisUtil();
        OAuthClient oAuthClient = new OAuthClient(
                redisUtil,
                HttpClient.newHttpClient(),
                AuthProperties.get("oauth.client-id", ""),
                AuthProperties.get("oauth.client-secret", ""),
                AuthProperties.get("oauth.redirect-uri", ""));

        MiniHttp.create()
                .provide(RedisUtil.class, redisUtil)
                .provide(OAuthClient.class, oAuthClient)
                .lifespan(new AppLifespan())
                .onStartup(ProjectExpiredScheduler::bind)
                .schedule(
                    ProjectExpiredScheduler.NAME,
                    ProjectExpiredScheduler.SCHEDULE,
                    ProjectExpiredScheduler::run
                )
                // External Routers
                .includeRouter(CategoryRouter.class)
                .includeRouter(DonateRouter.class)
                .includeRouter(ProjectLikeRouter.class)
                .includeRouter(ProjectRouter.class)
                .includeRouter(ReviewLikeRouter.class)
                .includeRouter(ReviewRouter.class)
                .includeRouter(RewardRouter.class)
                .includeRouter(AccountRouter.class)
                .includeRouter(AuthRouter.class)
                .includeRouter(UserRouter.class)
                .includeRouter(TestRouter.class)
                // Internal Routers
                .includeRouter(AdminCategoryRouter.class)
                .includeRouter(AdminDenyProjectRouter.class)
                .includeRouter(AdminDonateRouter.class)
                .includeRouter(AdminProjectRouter.class)
                .includeRouter(AdminReviewRouter.class)
                .includeRouter(AdminRewardRouter.class)
                .includeRouter(AdminAccountRouter.class)
                .includeRouter(AdminUserRoleRouter.class)
                .includeRouter(AdminUserRouter.class)
                .middleware(CorsConfig.corsMiddleware())
                .exceptionHandler(BusinessException.class, new BusinessExceptionHandler())
                .exceptionHandler(AppException.class, new AppExceptionHandler())
                .exceptionHandler(StructureException.class, new StructureExceptionHandler())
                .exceptionHandler(DatabaseException.class, new DataBaseExceptionHandler())
                .run(ServerConfig.builder()
                                 .listen(8080)
                                 .logHandledExceptions(true)
                                 .build());
    }
}
