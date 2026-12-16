package controller.internal;

import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import model.dto.DenyProjectData;
import model.dto.request.deny_project.DenyProjectRequest;
import model.dto.response.DataCollectionResponse;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.SingleDataResponse;
import service.internal.AdminDenyProjectControlService;
import service.internal.AdminDenyProjectQueryService;


public class AdminDenyProjectRouter extends BaseRouter {
    private final AdminDenyProjectControlService adminDenyProjectControlService;
    private final AdminDenyProjectQueryService adminDenyProjectQueryService;

    public AdminDenyProjectRouter(
            AdminDenyProjectControlService adminDenyProjectControlService,
            AdminDenyProjectQueryService adminDenyProjectQueryService) {
        this.adminDenyProjectControlService = adminDenyProjectControlService;
        this.adminDenyProjectQueryService = adminDenyProjectQueryService;
        super("/internal/project/deny");
    }

    /**
     * 프로젝트 거절 및 사유 등록 API.
     *
     * @param projectId 프로젝트 ID
     * @param dto 거절 사유 정보
     * @return 생성된 거절 이력 ID
     */
    @Post("/{project_id}")
    public IdResponse createDenyProject(@Path("project_id") long projectId, DenyProjectRequest dto) {
        return adminDenyProjectControlService.createDenyProject(projectId, dto);
    }

    /**
     * 프로젝트 거절 이력 단건 조회 API.
     *
     * @param denyProjectId 거절 이력 ID
     * @return 거절 이력 정보
     */
    @Get("/{deny_project_id}")
    public SingleDataResponse<DenyProjectData> getDenyProject(@Path("deny_project_id") long denyProjectId) {
        return adminDenyProjectQueryService.getDenyProject(denyProjectId);

    }

    /**
     * 전체 프로젝트 거절 이력 조회 API.
     *
     * @param limit 최대 조회 개수
     * @return 거절 이력 목록
     */
    @Get()
    public DataCollectionResponse<DenyProjectData> getAllDenyProject(@Query("limit") Integer limit) {
        return adminDenyProjectQueryService.getAllDenyProject(limit);
    }

    /**
     * 프로젝트별 거절 사유 목록 조회 API.
     *
     * @param projectId 프로젝트 ID
     * @return 거절 이력 목록
     */
    @Get("/reason/{project_id}")
    public DataCollectionResponse<DenyProjectData> getAllDenyProjectByProject(@Path("project_id") long projectId) {
        return adminDenyProjectQueryService.getDenyProjectByProject(projectId);
    }

    /**
     * 프로젝트 거절 사유 수정 API.
     *
     * @param denyProjectId 거절 이력 ID
     * @param dto 수정할 거절 사유
     * @return 수정된 거절 이력 ID
     */
    @Patch("/{deny_project_id}")
    public IdResponse updateDenyProject(@Path("deny_project_id") long denyProjectId, DenyProjectRequest dto) {
        return adminDenyProjectControlService.editDenyProject(denyProjectId, dto);
    }

    /**
     * 프로젝트 거절 이력 삭제 API.
     *
     * @param denyProjectId 거절 이력 ID
     * @return 삭제 성공 여부
     */
    @Delete("/{deny_project_id}")
    public DeleteResponse deleteDenyProject(@Path("deny_project_id") long denyProjectId) {
        return adminDenyProjectControlService.deleteDenyProject(denyProjectId);
    }
}
