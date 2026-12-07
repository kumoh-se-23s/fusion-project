package controller.external;

import auth.CurrentUser;
import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.Depends;
import com.minihttp.core.route.annotation.Get;
import com.minihttp.core.route.annotation.Header;
import com.minihttp.core.route.annotation.Post;
import com.minihttp.core.route.annotation.Query;
import com.minihttp.packet.HttpResponse;
import com.minihttp.packet.protocol.HttpStatus;
import constant.SocialProvider;
import exception.UnauthorizedException;
import model.dto.AccountData;
import model.dto.response.TokenResponse;
import model.dto.response.account.AvailableResponse;
import service.OAuthClient;
import service.external.AuthService;
import service.external.LocalAccountService;

/**
 * 인증 관련 API 라우터 (/auth)
 *
 * <p>TODO 남은 문제점
 * <ol>
 *   <li>[미구현] 소셜 로그인 1단계(로그인 화면 주소, buildAuthorizationUrl), 2단계(콜백, handleCallback) 엔드포인트</li>
 *   <li>[미구현] 소셜 회원가입 엔드포인트 (SocialAuthService.socialSignUp 사용)</li>
 *   <li>[확인] 노션 명세의 소셜 로그인 경로는 /social-login/{provider} 이다. 코드와 노션 중 하나로 맞춘다.</li>
 * </ol>
 */
public class AuthRouter extends BaseRouter {
    private final AuthService authService;
    private final LocalAccountService localAccountService;

    public AuthRouter(AuthService authService, LocalAccountService localAccountService) {
        super("/auth");
        this.authService = authService;
        this.localAccountService = localAccountService;
    }

    @Post("/local-login")
    public TokenResponse localLogin(AccountData accountData) {
        return authService.localLogin(accountData);
    }

    /**
     * 소셜 로그인 (POST /auth/social-login?code={code}) <br>
     * 소셜 로그인 콜백이 프론트로 넘겨준 일회용 code를 토큰으로 바꿔 준다 <br>
     * code는 카카오/구글 확인을 통과한 사람만 받을 수 있고, 10분 뒤나 한 번 쓰면 사라진다
     * @param code 콜백에서 받은 일회용 로그인 키
     * @return access / refresh 토큰
     */
    @Post("/social-login")
    public TokenResponse socialLogin(@Query("code") String code,
                                     @Header(value = "cookie", required = false) String cookie) {
        //콜백이 code와 같은 값으로 심은 social_login_code 쿠키가 있어야 한다 (프론트는 credentials 포함으로 요청)
        return authService.exchangeLoginCode(code, cookie);
    }

    /**
     * 소셜 로그인 시작 (GET /auth/build-url?socialProvider={provider}) <br>
     * 브라우저가 직접 이동하는 주소다. 소셜 로그인 화면으로 302 이동시키면서 state를 HttpOnly 쿠키로 심는다
     */
    @Get("/build-url")
    public HttpResponse buildAuthorizationUrl(SocialProvider socialProvider) {
        OAuthClient.AuthorizationRequest authorizationRequest = authService.buildAuthorizationUrl(socialProvider);

        HttpResponse response = new HttpResponse(HttpStatus.FOUND);
        response.header().set("Location", authorizationRequest.url());
        response.header().set("Set-Cookie", authService.stateCookie(socialProvider, authorizationRequest.state()));

        return response;
    }

    /**
     * 소셜 로그인 콜백 (GET /auth/callback/{provider}) <br>
     * 소셜이 브라우저를 이 주소로 보낸다. 성공/실패 모두 프론트 주소로 302 이동시키고 state 쿠키를 지운다 <br>
     * 사용자가 동의 화면에서 취소하면 code 없이 error=access_denied만 오므로 code, state, error는 모두 선택값이다
     */
    @Get("/callback/{provider}")
    public HttpResponse handleCallBack(SocialProvider provider,
                                       @Query(value = "code", required = false) String code,
                                       @Query(value = "state", required = false) String state,
                                       @Query(value = "error", required = false) String error,
                                       @Header(value = "cookie", required = false) String cookie) {
        AuthService.CallbackResult result = authService.handleCallback(provider, code, state, error, cookie);

        HttpResponse response = new HttpResponse(HttpStatus.FOUND);
        response.header().set("Location", result.location());
        response.header().add("Set-Cookie", authService.expiredStateCookie(provider));
        //로그인/회원가입 성공이면 프론트 주소에 붙인 code/key와 같은 값의 쿠키도 심는다
        if (result.cookie() != null) {
            response.header().add("Set-Cookie", result.cookie());
        }

        return response;
    }

    /**
     * 토큰 재발급 (POST /auth/refresh) <br>
     * Authorization 헤더의 Bearer refresh 토큰을 검증하고 새 access / refresh 토큰 쌍을 발급한다
     * @param authorization Authorization 헤더 (Bearer {refreshToken})
     * @return 새 access / refresh 토큰
     */
    @Post("/refresh")
    public TokenResponse refresh(@Header(value = "Authorization", required = false) String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new UnauthorizedException();
        }
        String refreshToken = authorization.substring("Bearer ".length()).trim();
        return authService.refresh(refreshToken);
    }

    /**
     * 로그아웃 (POST /auth/logout) <br>
     * 로그인한 본인의 토큰만 지운다
     * @param userId 토큰에서 꺼낸 로그인한 유저 id
     */
    @Post("/logout")
    public void logout(@Depends(CurrentUser.class) Long userId) {
        authService.logout(userId);
    }

    @Get("/check-login-id")
    public AvailableResponse checkDuplicateLoginId(@Query("login_id") String loginId) {
        return localAccountService.checkDuplicateLoginId(loginId);
    }
}
