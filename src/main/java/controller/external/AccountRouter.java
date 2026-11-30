package controller.external;

import auth.CurrentUser;
import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.Delete;
import com.minihttp.core.route.annotation.Depends;
import com.minihttp.core.route.annotation.Get;
import com.minihttp.core.route.annotation.Patch;
import com.minihttp.core.route.annotation.Path;
import com.minihttp.core.route.annotation.Post;
import com.minihttp.core.route.annotation.Query;
import constant.SocialProvider;
import model.dto.request.account.ChangePasswordRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.MyRoleResponse;
import model.dto.response.account.AuthorizationUrlResponse;
import model.dto.response.account.MySocialAccountResponse;
import model.dto.response.account.SocialAccountResponse;
import service.external.LocalAccountService;
import service.external.SocialAccountService;
import service.external.UserRoleService;
import service.external.UserService;

public class AccountRouter extends BaseRouter {
    private final UserService userService;
    private final LocalAccountService localAccountService;
    private final SocialAccountService socialAccountService;
    private final UserRoleService userRoleService;

    public AccountRouter(UserService userService, LocalAccountService localAccountService,
                         SocialAccountService socialAccountService, UserRoleService userRoleService) {
        super("/account");
        this.userService = userService;
        this.localAccountService = localAccountService;
        this.socialAccountService = socialAccountService;
        this.userRoleService = userRoleService;
    }

    @Delete("/{local_account_id}")
    public DeleteResponse deleteLocalAccount(@Depends(CurrentUser.class) Long userId,
                                             @Path("local_account_id") long localAccountId) {
        return userService.deleteLocalAccount(userId, localAccountId);
    }

    @Patch("/change-password")
    public IdResponse changePassword(@Depends(CurrentUser.class) Long userId, ChangePasswordRequest request) {
        return localAccountService.changePassword(userId, request);
    }

    @Get("/social")
    public MySocialAccountResponse getMySocialAccount(@Depends(CurrentUser.class) Long userId) {
        return socialAccountService.getMySocialAccount(userId);
    }

    /**
     * 소셜 계정 연동 시작 (GET /account/social/{provider}/link-url) <br>
     * 소셜 제공자 로그인 화면 주소를 JSON으로 돌려준다. 프론트가 그 주소로 이동하면
     * 소셜 로그인 후 /auth/callback/{provider}에서 연동이 끝나고 front-link-url로 돌아온다
     */
    @Get("/social/{provider}/link-url")
    public AuthorizationUrlResponse getLinkAuthorizationUrl(@Depends(CurrentUser.class) Long userId, SocialProvider provider) {
        return socialAccountService.getLinkAuthorizationUrl(userId, provider);
    }

    /**
     * 소셜 계정 연동 확인 (POST /account/social/link?key={key}) <br>
     * 콜백이 front-link-url에 붙여 준 key를 로그인한 본인의 토큰으로 보내야 연동된다 <br>
     * 연동을 시작한 유저와 토큰의 유저가 다르면 403, key가 없거나 만료면 400
     */
    @Post("/social/link")
    public SocialAccountResponse confirmLink(@Depends(CurrentUser.class) Long userId, @Query("key") String key) {
        return socialAccountService.confirmLink(userId, key);
    }

    @Delete("/social/{provider}/{social_account_id}")
    public DeleteResponse unlinkedSocialAccount(@Depends(CurrentUser.class) Long userId,
                                                @Path("social_account_id") long socialAccountId,
                                                SocialProvider provider) {
        return socialAccountService.unlinkedSocialAccount(userId, socialAccountId, provider);
    }

    /**
     * 내 권한 조회 (GET /account/role) <br>
     * 로그인한 유저가 가진 권한 목록(USER, MAKER, ADMIN ...)을 돌려준다
     */
    @Get("/role")
    public MyRoleResponse getMyRole(@Depends(CurrentUser.class) Long userId) {
        return userRoleService.getCurrentUserPermissions(userId);
    }
}
