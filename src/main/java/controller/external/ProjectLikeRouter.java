package controller.external;

import auth.CurrentUser;
import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import model.dto.request.like.LikeRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import service.external.ProjectLikeService;


public class ProjectLikeRouter extends BaseRouter {
    private final ProjectLikeService projectLikeService;

    public ProjectLikeRouter(ProjectLikeService projectLikeService) {
        this.projectLikeService = projectLikeService;
        super("/project/like");
    }

    /**
     * 프로젝트 좋아요/싫어요 등록 API.
     *
     * @param dto 좋아요 타입 정보
     * @param projectId 프로젝트 ID
     * @param userId 유저 ID
     * @return 생성된 좋아요 ID
     */
    @Post("/{project_id}")
    public IdResponse createProjectLike(LikeRequest dto, @Path("project_id") Long projectId, @Depends(CurrentUser.class) Long userId) {
        return projectLikeService.createProjectLike(projectId, userId, dto);
    }

    /**
     * 프로젝트 좋아요/싫어요 수정 API.
     *
     * @param dto 변경할 좋아요 타입 정보
     * @param projectId 프로젝트 ID
     * @param userId 유저 ID
     * @return 수정된 좋아요 ID
     */
    @Patch("/{project_id}")
    public IdResponse updateProjectLike(LikeRequest dto, @Path("project_id") Long projectId, @Depends(CurrentUser.class) Long userId) {
        return projectLikeService.editProjectLike(projectId, userId, dto);
    }
    /**
     * 프로젝트 좋아요/싫어요 취소 API.
     *
     * @param projectId 프로젝트 ID
     * @param userId 유저 ID
     * @return 삭제 성공 여부
     */
    @Delete("/{project_id}")
    public DeleteResponse deleteProjectLike(@Path("project_id") Long projectId, @Depends(CurrentUser.class) Long userId) {
        return projectLikeService.deleteProjectLike(projectId, userId);
    }


}
