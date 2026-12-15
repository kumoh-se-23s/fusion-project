package controller.internal;

import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.Delete;
import com.minihttp.core.route.annotation.Get;
import com.minihttp.core.route.annotation.Path;
import com.minihttp.core.route.annotation.Post;
import constant.Role;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.UserRole.UserRoleResponse;
import service.internal.AdminUserRoleService;

/**
 * 관리자 전용 유저별 권한 라우터 (/internal/user/{user_id}/role)
 */
public class AdminUserRoleRouter extends BaseRouter {
    private final AdminUserRoleService adminUserRoleService;

    /**
     * AdminUserRoleRouter 생성자입니다.
     *
     * @param adminUserRoleService 관리자 유저 권한 서비스
     */
    public AdminUserRoleRouter(AdminUserRoleService adminUserRoleService) {
        super("/internal/user");
        this.adminUserRoleService = adminUserRoleService;
    }

    /**
     * 특정 사용자가 보유한 권한 목록을 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 권한 목록 응답
     */
    @Get("/{user_id}/role")
    public UserRoleResponse getRoleByUser(@Path("user_id") long userId) {
        return adminUserRoleService.getRoleByUser(userId);
    }

    /**
     * 특정 사용자에게 권한을 부여합니다.
     *
     * @param userId 권한을 부여할 사용자 ID
     * @param role   부여할 권한
     * @return 생성된 사용자-권한 연결 ID 응답
     */
    @Post("/{user_id}/role/{role}")
    public IdResponse assignRole(@Path("user_id") long userId, @Path("role") Role role) {
        return adminUserRoleService.assignRole(userId, role);
    }

    /**
     * 특정 사용자의 권한을 회수합니다.
     *
     * @param userId 권한을 회수할 사용자 ID
     * @param role   회수할 권한
     * @return 삭제 결과 응답
     */
    @Delete("/{user_id}/role/{role}")
    public DeleteResponse removeRole(@Path("user_id") long userId, @Path("role") Role role) {
        return adminUserRoleService.removeRole(userId, role);
    }
}
