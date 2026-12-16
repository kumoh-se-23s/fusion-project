package controller.internal;

import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import model.dto.ProjectData;
import model.dto.request.project.AdminProjectRequest;
import model.dto.response.DataCollectionResponse;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.SingleDataResponse;
import service.internal.AdminProjectControlService;
import service.internal.AdminProjectQueryService;

import java.util.List;

public class AdminProjectRouter extends BaseRouter {
    private final AdminProjectControlService adminProjectControlService;
    private final AdminProjectQueryService adminProjectQueryService;

    public AdminProjectRouter(
            AdminProjectControlService adminProjectControlService,
            AdminProjectQueryService adminProjectQueryService) {

        this.adminProjectControlService = adminProjectControlService;
        this.adminProjectQueryService = adminProjectQueryService;
        super("/internal/project");
    }

    /**
     * 관리자 프로젝트 등록 API.
     *
     * @param dto 프로젝트 생성 정보
     * @return 생성된 프로젝트 ID
     */
    @Post()
    public IdResponse createProject(AdminProjectRequest dto) {
        return adminProjectControlService.createProject(dto);
    }

    /**
     * 관리자 프로젝트 단건 조회 API.
     *
     * @param projectId 프로젝트 ID
     * @return 프로젝트 상세 정보
     */
    @Get("/{project_id}")
    public SingleDataResponse<ProjectData> getProject(@Path("project_id") Long projectId) {
        return adminProjectQueryService.getProject(projectId);
    }

    /**
     * 관리자 프로젝트 전체 목록 조회 API.
     *
     * @param limit 최대 조회 개수
     * @return 프로젝트 목록
     */
    @Get()
    public DataCollectionResponse<ProjectData> getAllProjects(@Query(value = "limit", required = false) Integer limit) {
        return adminProjectQueryService.getAllProject(limit);
    }

    /**
     * 승인 대기 프로젝트 목록 조회 API.
     *
     * @param limit 최대 조회 개수
     * @return 승인 대기 프로젝트 목록
     */
    @Get("/pending")
    public DataCollectionResponse<ProjectData> getPendingProjects(@Query(value = "limit", required = false) Integer limit) {
        return adminProjectQueryService.getPendingProject(limit);
    }

    /**
     * 관리자 프로젝트 조건 검색 API.
     *
     * @param title 제목 검색어
     * @param makerName 유저 닉네임
     * @param categoryName 카테고리명
     * @param stateList 프로젝트 상태 목록
     * @param limit 최대 조회 개수
     * @param searchType 정렬 기준
     * @return 프로젝트 목록
     */
    @Get("/search")
    public DataCollectionResponse<ProjectData> getFilterProjects(
        @Query(value = "title", required = false) String title,
        @Query(value = "maker_name", required = false) String makerName,
        @Query(value = "category_name", required = false) String categoryName,
        @Query(value = "state_names", required = false) List<String> stateList,
        @Query(value = "limit", required = false) Integer limit,
        @Query(value = "search_type", required = false) String searchType) {

        return adminProjectQueryService.getAllProject(
                title,
                makerName,
                categoryName,
                stateList,
                limit,
                searchType
        );
    }

    /**
     * 관리자 프로젝트 수정 API.
     *
     * @param projectId 프로젝트 ID
     * @param dto 수정할 프로젝트 정보
     * @return 수정된 프로젝트 ID
     */
    @Patch("/{project_id}")
    public IdResponse updateProject(@Path("project_id") long projectId, AdminProjectRequest dto) {
        return adminProjectControlService.editProject(projectId, dto);
    }

    /**
     * 프로젝트 승인 처리 API.
     *
     * @param projectId 프로젝트 ID
     * @return 승인된 프로젝트 ID
     */
    @Patch("/approve/{project_id}")
    public IdResponse approveProject(@Path("project_id") long projectId) {
        return adminProjectControlService.updateProjectApprove(projectId);
    }


    /**
     * 관리자 프로젝트 삭제 API.
     *
     * @param projectId 프로젝트 ID
     * @return 삭제 성공 여부
     */
    @Delete("/{project_id}")
    public DeleteResponse deleteProject(@Path("project_id") long projectId) {
        return adminProjectControlService.deleteProject(projectId);
    }

    /**
     * 프로젝트 좋아요/싫어요 일괄 삭제 API.
     *
     * @param projectId 프로젝트 ID
     * @return 삭제 성공 여부
     */
    @Delete("/like/{project_id}")
    public DeleteResponse deleteProjectLikes(@Path("project_id") long projectId) {
        return adminProjectControlService.deleteProjectAllLikes(projectId);
    }
}
