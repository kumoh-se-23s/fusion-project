package controller.external;

import auth.CurrentUser;
import com.minihttp.core.response.ImageResponse;
import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import com.minihttp.packet.protocol.HttpStatus;
import model.dto.DenyProjectData;
import model.dto.ProjectData;
import model.dto.request.project.CreateProjectRequest;
import model.dto.request.project.EditProjectRequest;
import model.dto.response.*;
import model.dto.response.project.ProjectRewardResponse;
import service.external.ProjectMakerService;
import service.external.ProjectQueryService;

import java.util.List;


public class ProjectRouter extends BaseRouter {
    private final ProjectMakerService projectMakerService;
    private final ProjectQueryService projectQueryService;

    public ProjectRouter(
            ProjectMakerService projectMakerService,
            ProjectQueryService projectQueryService) {

        this.projectMakerService = projectMakerService;
        this.projectQueryService = projectQueryService;
        super("/project");
    }

    /**
     * 프로젝트 등록 API.
     *
     * @param userId 메이커 ID
     * @param dto 프로젝트 생성 정보
     * @return 생성된 프로젝트 ID
     */
    @Post()
    public IdResponse createProject(@Depends(CurrentUser.class) Long userId, CreateProjectRequest dto) {
        return projectMakerService.createProject(userId, dto);
    }

    /**
     * 프로젝트 단건 조회 API.
     *
     * @param projectId 프로젝트 ID
     * @return 프로젝트 상세 정보
     */
    @Get("/{project_id}")
    public SingleDataResponse<ProjectData> getProject(@Path("project_id") Long projectId) {
        return projectQueryService.getProject(projectId);
    }

    /**
     * 전체 프로젝트 목록 조회 API.
     *
     * @param limit 최대 조회 개수
     * @return 프로젝트 목록
     */
    @Get()
    public DataCollectionResponse<ProjectData> getAllProjects(@Query(value = "limit", required = false) Integer limit) {
        return projectQueryService.getAllProject(limit);
    }


    /**
     * 조건별 프로젝트 검색 API.
     *
     * @param title 제목 검색어
     * @param makerName 메이커 닉네임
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

        return projectQueryService.getAllProject(
                title,
                makerName,
                categoryName,
                stateList,
                limit,
                searchType
        );
    }
    /**
     * 내가 후원한 프로젝트 목록 조회 API.
     *
     * @param userId 유저 ID
     * @return 후원한 프로젝트 목록
     */
    @Get("/my-donate")
    public DataCollectionResponse<ProjectData> getMyDonateProject(@Depends(CurrentUser.class) Long userId) {
        return projectQueryService.getUserDonateProject(userId);
    }
    /**
     * 내가 등록한 프로젝트 목록 조회 API.
     *
     * @param userId 메이커 ID
     * @return 프로젝트 목록
     */
    @Get("/my")
    public DataCollectionResponse<ProjectData> getMyCreatedProject(@Depends(CurrentUser.class) Long userId) {
        return projectMakerService.getMakerProject(userId);
    }
    /**
     * 내 프로젝트 거절 사유 목록 조회 API.
     *
     * @param userId 메이커 ID
     * @return 거절 사유 목록
     */
    @Get("/my-deny")
    public DataCollectionResponse<DenyProjectData> getMyDenyProject(@Depends(CurrentUser.class) Long userId) {
        return projectMakerService.getAllDenyProjects(userId);
    }
    /**
     * 프로젝트 리워드별 후원자 배송지 조회 API.
     *
     * @param userId 메이커 ID
     * @param projectId 프로젝트 ID
     * @return 리워드별 후원자 배송지 정보
     */
    @Get("/donate-user-address/{project_id}")
    public SingleDataResponse<ProjectRewardResponse> getProjectDonateAddress(@Depends(CurrentUser.class) Long userId, @Path("project_id") Long projectId) {
        return projectMakerService.getProjectDonateAddress(userId, projectId);
    }
    /**
     * 프로젝트 대표 이미지 조회 API.
     *
     * @param projectId 프로젝트 ID
     * @return WebP 이미지 응답
     */
    @Get("/image/{project_id}")
    public ImageResponse getImage(@Path("project_id") Long projectId) {
        return ImageResponse.WebpResponse(HttpStatus.OK, projectQueryService.getProjectImage(projectId).getImageBytes());
    }
    /**
     * 프로젝트 수정 API.
     *
     * @param userId 메이커 ID
     * @param projectId 프로젝트 ID
     * @param dto 수정할 프로젝트 정보
     * @return 수정된 프로젝트 ID
     */
    @Patch("/{project_id}")
    public IdResponse updateProject(@Depends(CurrentUser.class) Long userId, @Path("project_id") long projectId, EditProjectRequest dto) {
        return projectMakerService.editProject(userId, projectId, dto);
    }

    /**
     * 내 프로젝트 삭제 API.
     *
     * @param userId 메이커 ID
     * @param projectId 프로젝트 ID
     * @return 삭제 성공 여부
     */
    @Delete("/my/{project_id}")
    public DeleteResponse deleteProject(@Depends(CurrentUser.class) Long userId, @Path("project_id") long projectId) {
        return projectMakerService.deleteMakerSelfProject(userId, projectId);
    }

}
