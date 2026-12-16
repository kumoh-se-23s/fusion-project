package controller.external;

import auth.CurrentUser;
import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.Depends;
import com.minihttp.core.route.annotation.Get;
import com.minihttp.core.route.annotation.Header;
import com.minihttp.core.route.annotation.Patch;
import com.minihttp.core.route.annotation.Path;
import com.minihttp.core.route.annotation.Post;
import com.minihttp.core.route.annotation.Query;
import model.dto.request.user.CreateSocialUserRequest;
import model.dto.request.user.LocalSignUpRequest;
import model.dto.request.user.UpdateUserRequest;
import model.dto.response.IdResponse;
import model.dto.response.TokenResponse;
import model.dto.response.account.AvailableResponse;
import model.dto.response.user.MyInfoResponse;
import model.dto.response.user.UserPublicResponse;
import service.external.SocialAuthService;
import service.external.UserService;

/**
 * 회원 정보(프로필) API 라우터 (/user)
 */
public class UserRouter extends BaseRouter {
    private final UserService userService;
    private final SocialAuthService socialAuthService;

    /**
     * UserRouter 생성자입니다.
     *
     * @param userService       유저 서비스
     * @param socialAuthService 소셜 인증 서비스
     */
    public UserRouter(UserService userService, SocialAuthService socialAuthService) {
        super("/user");
        this.userService = userService;
        this.socialAuthService = socialAuthService;
    }

    /**
     * 로컬 유저 회원가입을 처리합니다.
     *
     * @param request 로컬 회원가입 요청 정보
     * @return 발급된 액세스/리프레시 토큰 응답
     */
    @Post("/local-register")
    public TokenResponse localSignUp(LocalSignUpRequest request) {
        return userService.localSignUp(request);
    }

    /**
     * 소셜 유저 회원가입을 처리합니다.
     *
     * @param key     소셜 회원가입 인증 키
     * @param request 소셜 회원가입 요청 정보
     * @param cookie  요청 쿠키 헤더
     * @return 발급된 액세스/리프레시 토큰 응답
     */
    @Post("/social-register")
    public TokenResponse socialSignUp(@Query("key") String key, CreateSocialUserRequest request,
                                      @Header(value = "cookie", required = false) String cookie) {
        return socialAuthService.socialSignUp(key, request, cookie);
    }

    /**
     * 이메일 사용 가능 여부를 확인합니다.
     *
     * @param email 확인할 이메일
     * @return 이메일 사용 가능 여부 응답
     */
    @Get("/check-email")
    public AvailableResponse checkEmail(@Query("email") String email) {
        return userService.isEmailAvailable(email);
    }

    /**
     * 닉네임 사용 가능 여부를 확인합니다.
     *
     * @param nickname 확인할 닉네임
     * @return 닉네임 사용 가능 여부 응답
     */
    @Get("/check-nickname")
    public AvailableResponse checkNickname(@Query("nickname") String nickname) {
        return userService.isNicknameAvailable(nickname);
    }

    /**
     * 로그인한 사용자의 본인 정보를 조회합니다.
     *
     * @param userId 인증된 사용자 ID
     * @return 본인 정보 응답
     */
    @Get("/me")
    public MyInfoResponse getMyInfo(@Depends(CurrentUser.class) Long userId) {
        return userService.getUser(userId);
    }

    /**
     * 로그인한 사용자의 본인 정보를 수정합니다.
     *
     * @param userId  인증된 사용자 ID
     * @param request 수정할 사용자 정보 요청
     * @return 수정된 사용자 ID 응답
     */
    @Patch("/me")
    public IdResponse updateMyInfo(@Depends(CurrentUser.class) Long userId, UpdateUserRequest request) {
        return userService.updateMyInfo(userId, request);
    }

    /**
     * 특정 사용자의 공개 프로필 정보를 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 공개 정보 응답
     */
    @Get("/{user_id}")
    public UserPublicResponse getUserById(@Path("user_id") long userId) {
        return userService.getUserById(userId);
    }
}
