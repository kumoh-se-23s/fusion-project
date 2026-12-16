package service.external;

import constant.ProjectSearchType;
import constant.ProjectState;
import constant.Role;
import exception.EmptyImageException;
import exception.InvalidStateException;
import exception.NotFoundException;
import exception.NotMakerException;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.*;
import model.dto.ProjectData;
import model.dto.response.DataCollectionResponse;
import model.dto.response.ImageData;
import model.dto.response.SingleDataResponse;
import repository.*;
import service.BaseService;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Stream;


@RequiredArgsConstructor
public class ProjectQueryService extends BaseService {
    private final ProjectRepository projectRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final DonateRepository donateRepository;
    private final UserRoleRelationRepository userRoleRelationRepository;

    //검색 허용할 프로젝트 상태 Set
    private final static Set<ProjectState> ALLOWED_QUERY_STATE =
            EnumSet.of(
                    ProjectState.APPROVED,
                    ProjectState.IN_PROGRESS,
                    ProjectState.COMPLETED,
                    ProjectState.FAILED,
                    ProjectState.CANCELED
            );

    /**
     * 전체 프로젝트 목록 조회.
     *
     * @return 전체 프로젝트 목록
     */
    public DataCollectionResponse<ProjectData> getAllProject() {
        return tx.execute(true, () -> {
            List<ProjectData> dtos = new ArrayList<>();

            for (Project project : projectRepository.findAllOrderByCreatedAt()) {
                dtos.add(Serializer.toData(project, ProjectData.class));
            }

            return DataCollectionResponse.<ProjectData>builder()
                    .datas(dtos)
                    .amount((long) dtos.size())
                    .build();
        });
    }

    /**
     * 조건별 프로젝트 필터링 조회.
     *
     * @param title 제목 검색어
     * @param makerNickName 메이커 닉네임
     * @param categoryName 카테고리명
     * @param stateList 프로젝트 상태 목록
     * @param limit 최대 조회 개수
     * @param searchType 정렬 기준
     * @return 프로젝트 목록
     * @throws InvalidStateException 허용되지 않는 상태가 포함된 경우
     * @throws NotFoundException 유저나 카테고리가 없을 때
     * @throws NotMakerException 메이커 권한이 없는 유저일 때
     */
    public DataCollectionResponse<ProjectData> getAllProject(
            String title,
            String makerNickName,
            String categoryName,
            List<String> stateList,
            Integer limit,
            String searchType) {
        return tx.execute(true, () -> {

            Integer limitValue = limit;

            ProjectSearchType projectSearchType = ProjectSearchType.fromString(searchType);
            List<ProjectState> projectStateList = ProjectState.fromStringList(stateList);

            if (!ALLOWED_QUERY_STATE.containsAll(projectStateList)) {
                throw new InvalidStateException();
            }
            if (!projectSearchType.getProjectStateList().isEmpty()) {
                if (!projectSearchType.getProjectStateList().containsAll(projectStateList)) {
                    throw new InvalidStateException();
                }
            }

            Order order = projectSearchType.getOrder();
            List<AppUser> makers = List.of();
            if (makerNickName != null && !makerNickName.isBlank()) {
                List<AppUser> users = userRepository.findByNickName(makerNickName);
                if (users.isEmpty()) {
                    throw new NotFoundException();
                }
                makers = userRoleRelationRepository.findByUsers(users)
                        .stream()
                        .filter(u -> u.getRole().getRole() == Role.MAKER)
                        .map(UserRoleRelation::getUser)
                        .distinct()
                        .toList();

                if (makers.isEmpty()) {
                    throw new NotMakerException();
                }
            }

            List<Category> categorys = List.of();
            if (categoryName != null && !categoryName.isBlank()) {
                categorys = categoryRepository.findByName(categoryName);

                if(categorys.isEmpty()) {
                    throw new NotFoundException();
                }
            }

            if (projectSearchType == ProjectSearchType.ASC_END_DATE) {
                limitValue = null;
            }

            List<Project> projectList = projectRepository.findByFilter(
                title,
                makers,
                categorys,
                projectStateList,
                limitValue,
                Sort.by(order)
            );

            if (projectSearchType == ProjectSearchType.ASC_END_DATE) {
                projectList = sortByEndDate(projectList, limit);
            }

            return DataCollectionResponse.<ProjectData>builder()
                    .datas(Serializer.toDataList(projectList, ProjectData.class))
                    .amount((long) projectList.size())
                    .build();
        });
    }
    /**
     * 프로젝트 단건 조회.
     *
     * @param projectId 프로젝트 ID
     * @return 프로젝트 상세 정보
     * @throws NotFoundException 프로젝트가 없을 때
     */
    public SingleDataResponse<ProjectData> getProject(Long projectId) {
        return tx.execute(true, () -> {
            Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            return new SingleDataResponse<>(
                Serializer.toData(project, ProjectData.class)
            );
        });
    }

    /**
     * 전체 프로젝트 목록 조회.
     *
     * @param limit 최대 조회 개수
     * @return 프로젝트 목록
     */
    public DataCollectionResponse<ProjectData> getAllProject(Integer limit) {
        return tx.execute(true, () -> {
            List<Project> projectList = projectRepository.findAll(limit);

            return DataCollectionResponse.<ProjectData>builder()
                    .datas(Serializer.toDataList(projectList, ProjectData.class))
                    .amount((long) projectList.size())
                    .build();
        });
    }
    /**
     * 유저가 후원한 프로젝트 목록 조회.
     *
     * @param userId 유저 ID
     * @return 후원한 프로젝트 목록
     */
    public DataCollectionResponse<ProjectData> getUserDonateProject(Long userId) {
        return tx.execute(true, () -> {
            List<Donate> userDonateList = donateRepository.findByUserId(userId);

            List<Project> projectList = userDonateList.stream()
                    .map(donate -> donate.getReward().getProject())
                    .toList();

            return DataCollectionResponse.<ProjectData>builder()
                    .datas(Serializer.toDataList(projectList, ProjectData.class))
                    .amount((long) projectList.size())
                    .build();
        });
    }

    /**
     * 프로젝트 대표 이미지 조회.
     *
     * @param projectId 프로젝트 ID
     * @return 이미지 데이터
     * @throws NotFoundException 프로젝트가 없을 때
     * @throws EmptyImageException 이미지가 없을 때
     */
    public ImageData getProjectImage(Long projectId) {
        return tx.execute(true, () -> {
            Project project = projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            if (project.getImgFile() == null || project.getImgFile().length == 0) {
                throw new EmptyImageException();
            }
            return new ImageData(project.getImgFile());
        });
    }

    /**
     * 마감 전 프로젝트만 필터링 후 limit 적용.
     */
    private List<Project> sortByEndDate(List<Project> projectList, Integer limit) {
        LocalDateTime now = LocalDateTime.now();

        Stream<Project> stream = projectList.stream()
                                            .filter(p -> p.getEndDate() != null && p.getEndDate().isAfter(now));

        if (limit != null && limit > 0) {
            stream = stream.limit(limit);
        }

        return stream.toList();
    }

}
