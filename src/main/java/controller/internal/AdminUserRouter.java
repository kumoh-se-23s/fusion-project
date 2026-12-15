package controller.internal;

import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.Delete;
import com.minihttp.core.route.annotation.Get;
import com.minihttp.core.route.annotation.Patch;
import com.minihttp.core.route.annotation.Path;
import com.minihttp.core.route.annotation.Query;
import model.dto.request.user.AdminUpdateUserRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.user.AdminUserListResponse;
import model.dto.response.user.AdminUserResponse;
import service.internal.AdminUserService;

/**
 * 관리자 전용 유저 CRUD 라우터 (/internal/user)
 *
 * <p>TODO
 * <ul>
 *   <li>[미구현] 유저 생성 (POST /internal/user): AdminUserService에 생성 메서드가 아직 없다.</li>
 * </ul>
 */
public class AdminUserRouter extends BaseRouter {
    private final AdminUserService adminUserService;

    /**
     * AdminUserRouter 생성자입니다.
     *
     * @param adminUserService 관리자 유저 서비스
     */
    public AdminUserRouter(AdminUserService adminUserService) {
        super("/internal/user");
        this.adminUserService = adminUserService;
    }

    /**
     * 전체 사용자 목록을 조회합니다.
     *
     * @param limit 조회 개수 상한 (생략 시 전체 조회)
     * @return 사용자 목록 응답
     */
    @Get()
    public AdminUserListResponse getAllUsers(@Query(value = "limit", required = false) Integer limit) {
        return adminUserService.getAllUsers(limit);
    }

    /**
     * 특정 사용자의 상세 정보를 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 상세 정보 응답
     */
    @Get("/{user_id}")
    public AdminUserResponse getUser(@Path("user_id") long userId) {
        return adminUserService.getUser(userId);
    }

    /**
     * 특정 사용자의 정보를 수정합니다.
     *
     * @param userId  수정할 사용자 ID
     * @param request 수정할 사용자 정보 요청
     * @return 수정된 사용자 ID 응답
     */
    @Patch("/{user_id}")
    public IdResponse editUser(@Path("user_id") long userId, AdminUpdateUserRequest request) {
        return adminUserService.editUser(userId, request);
    }

    /**
     * 특정 사용자를 삭제합니다.
     *
     * @param userId 삭제할 사용자 ID
     * @return 삭제 결과 응답
     */
    @Delete("/{user_id}")
    public DeleteResponse deleteUser(@Path("user_id") long userId) {
        return adminUserService.deleteUser(userId);
    }
}
