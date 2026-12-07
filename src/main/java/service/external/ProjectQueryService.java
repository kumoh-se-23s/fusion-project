package service.external;

import constant.AdminProjectSearchType;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 일반유저가 프로젝트룰 조회하는 서비스 클래스
 * @since 2026-11-08
 * @author 김민규
 * @version 1.1
 *
 * @version 1.0 기본 조회 기능 추가
 * @version 1.1 전체 필터링 조회 기능 추가
**/
@RequiredArgsConstructor
public class ProjectQueryService extends BaseService {
    private final ProjectRepository projectRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final DonateRepository donateRepository;
    private final UserRoleRelationRepository userRoleRelationRepository;

    private final static Set<ProjectState> ALLOWED_QUERY_STATE =
            EnumSet.of(
                    ProjectState.APPROVED,
                    ProjectState.IN_PROGRESS,
                    ProjectState.COMPLETED,
                    ProjectState.FAILED,
                    ProjectState.CANCELED
            );

     //6. 전체 프로젝트 조회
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

    //7. 프로젝트 필터링. 목록이 null이거나 비어 있으면 그 조건은 적용하지 않는다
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
    public SingleDataResponse<ProjectData> getProject(Long projectId) {
        return tx.execute(true, () -> {
            Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            return new SingleDataResponse<>(
                Serializer.toData(project, ProjectData.class)
            );
        });
    }

    public DataCollectionResponse<ProjectData> getAllProject(Integer limit) {
        return tx.execute(true, () -> {
            List<Project> projectList = projectRepository.findAll(limit);

            return DataCollectionResponse.<ProjectData>builder()
                    .datas(Serializer.toDataList(projectList, ProjectData.class))
                    .amount((long) projectList.size())
                    .build();
        });
    }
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
