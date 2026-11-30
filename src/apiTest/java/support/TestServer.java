package support;

import com.minihttp.MiniHttp;
import com.minihttp.core.handler.Handler;
import com.minihttp.core.inject.Container;
import com.minihttp.core.route.BaseRouter;
import config.AppConfig;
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
import util.RedisUtil;

import java.util.List;

/**
 * App.main과 같은 구성으로 서버 핸들러를 만든다. 소켓은 열지 않고 요청 -> 응답을 메모리 안에서 처리한다.
 * DB와 Redis는 실제 개발 서버(apsode-linux-pc)를 그대로 쓴다. 소셜 서버(구글/카카오/네이버)는 {@link FakeSocialHttpClient}로 대신한다.
 *
 * <p>JVM 안에서 한 번만 만든다. AppConfig 생성 시 db.ddl-auto 설정에 따라 테이블이 다시 만들어진다.
 *
 * <p>라우터 목록, 미들웨어, 예외 핸들러는 App.main과 똑같이 유지해야 한다. App에 추가하면 여기에도 추가한다.
 */
public final class TestServer {
    public static final List<Class<? extends BaseRouter>> ROUTERS = List.of(
            // External Routers
            CategoryRouter.class,
            DonateRouter.class,
            ProjectLikeRouter.class,
            ProjectRouter.class,
            ReviewLikeRouter.class,
            ReviewRouter.class,
            RewardRouter.class,
            AccountRouter.class,
            AuthRouter.class,
            UserRouter.class,
            // Internal Routers
            AdminCategoryRouter.class,
            AdminDenyProjectRouter.class,
            AdminDonateRouter.class,
            AdminProjectRouter.class,
            AdminReviewRouter.class,
            AdminRewardRouter.class,
            AdminAccountRouter.class,
            AdminUserRoleRouter.class,
            AdminUserRouter.class
    );

    //콜백이 돌려보내는 프론트 주소. auth.properties 값 대신 테스트용 주소를 쓴다 (PropertiesFile은 시스템 프로퍼티를 먼저 본다)
    public static final String FRONT_URL = "http://front.test/login";
    public static final String FRONT_SIGNUP_URL = "http://front.test/signup";
    public static final String FRONT_LINK_URL = "http://front.test/link";

    private static TestServer instance;

    private final Container container;
    private final Handler handler;
    private final FakeSocialHttpClient socialHttpClient = new FakeSocialHttpClient();

    private TestServer() {
        System.setProperty("front-url", FRONT_URL);
        System.setProperty("front-signup-url", FRONT_SIGNUP_URL);
        System.setProperty("front-link-url", FRONT_LINK_URL);

        new AppConfig();

        this.container = Container.create();
        RedisUtil redisUtil = new RedisUtil();
        //소셜 서버(구글/카카오/네이버) 대신 테스트가 정한 응답을 돌려주는 가짜 HttpClient
        OAuthClient oAuthClient = new OAuthClient(
                redisUtil,
                this.socialHttpClient,
                AuthProperties.get("oauth.client-id", ""),
                AuthProperties.get("oauth.client-secret", ""),
                AuthProperties.get("oauth.redirect-uri", ""));
        this.container.provide(RedisUtil.class, redisUtil);
        this.container.provide(OAuthClient.class, oAuthClient);

        // 라우터와 서비스, 리포지토리를 테스트 쪽 컨테이너에서 만든다.
        // 그래야 로직 테스트가 HTTP 요청이 쓰는 것과 같은 서비스 인스턴스를 꺼내 쓸 수 있다.
        MiniHttp app = MiniHttp.create();
        for (Class<? extends BaseRouter> routerType : ROUTERS) {
            app.includeRouter(this.container.get(routerType));
        }
        this.handler = app
                //미들웨어와 예외 핸들러는 App.main과 똑같이 유지한다
                .middleware(CorsConfig.corsMiddleware())
                .exceptionHandler(BusinessException.class, new BusinessExceptionHandler())
                .exceptionHandler(AppException.class, new AppExceptionHandler())
                .exceptionHandler(StructureException.class, new StructureExceptionHandler())
                .exceptionHandler(DatabaseException.class, new DataBaseExceptionHandler())
                .buildHandler();
    }

    public static synchronized TestServer get() {
        if (instance == null) {
            instance = new TestServer();
        }
        return instance;
    }

    public Handler handler() {
        return this.handler;
    }

    /** 서비스, 리포지토리, 유틸 등 앱이 쓰는 것과 같은 인스턴스를 꺼낸다. */
    public <T> T bean(Class<T> type) {
        return this.container.get(type);
    }

    public ApiClient client() {
        return new ApiClient(this.handler);
    }

    /** 소셜 서버 응답을 정하는 가짜 HttpClient. 소셜 로그인 콜백 테스트에서 쓴다. */
    public FakeSocialHttpClient socialHttpClient() {
        return this.socialHttpClient;
    }
}
