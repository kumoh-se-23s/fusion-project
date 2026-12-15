package service.internal;

import constant.AdminProjectSearchType;
import constant.ProjectState;
import exception.InvalidSearchTypeException;
import exception.NotFoundException;
import exception.NotMakerException;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.*;
import model.dto.ProjectData;
import model.dto.response.DataCollectionResponse;
import model.dto.response.SingleDataResponse;
import repository.*;
import service.BaseService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;


@RequiredArgsConstructor
public class AdminProjectQueryService extends BaseService {
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final CategoryRepository categoryRepository;
    private final RewardRepository rewardRepository;
    private final DonateRepository donateRepository;
    private final UserRoleRelationRepository userRoleRelationRepository;

    /**
     * 관리자용 프로젝트 조건 검색.
     *
     * @param title 제목 검색어
     * @param makerNickName 유저 닉네임
     * @param categoryName 카테고리명
     * @param stateList 프로젝트 상태 목록
     * @param limit 최대 조회 개수
     * @param searchType 정렬 기준
     * @return 프로젝트 목록
     * @throws NotFoundException 조회 결과가 없을 때
     * @throws NotMakerException 유저 역할 정보가 없을 때
     * @throws InvalidSearchTypeException 지원하지 않는 정렬 기준일 때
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
            AdminProjectSearchType projectSearchType = AdminProjectSearchType.fromString(searchType);
            List<ProjectState> projectStateList = ProjectState.fromStringList(stateList);

            Optional<Order> order = projectSearchType.getOrder();

            List<AppUser> makers = List.of();
            if (makerNickName != null && !makerNickName.isBlank()) {
                List<AppUser> users = userRepository.findByNickName(makerNickName);
                if (users.isEmpty()) {
                    throw new NotFoundException();
                }
                makers = userRoleRelationRepository.findByUsers(users)
                        .stream()
//                        .filter(u -> u.getRole().getRole() == Role.MAKER)  메이커로 굳이 필터링을 하지 않는다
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

            boolean isAchievementRate =
                    projectSearchType == AdminProjectSearchType.ASC_ACHIEVEMENT_RATE
                    || projectSearchType == AdminProjectSearchType.DESC_ACHIEVEMENT_RATE;

            boolean isSupporterCount = projectSearchType == AdminProjectSearchType.DESC_SUPPORTER_COUNT
                        || projectSearchType == AdminProjectSearchType.ASC_SUPPORTER_COUNT;
            if (isSupporterCount || isAchievementRate) {
                limitValue = null;
            }
            List<Project> projectList = projectRepository.findByFilter(
                    title,
                    makers,
                    categorys,
                    projectStateList,
                    limitValue,
                    order.map(Sort::by).orElse(Sort.defaultSort()));

            if (projectList.isEmpty()) {
                throw new NotFoundException();
            }



            if (order.isEmpty()) {
                if (isAchievementRate) {
                    projectList = sortByAchievementRate(projectList, projectSearchType, limit);
                } else if (isSupporterCount) {
                    projectList = sortBySupporterCount(projectList, projectSearchType, limit);
                } else {
                    throw new InvalidSearchTypeException("Not Implement Search Type");
                }
            }

            return DataCollectionResponse.<ProjectData>builder()
                    .datas(Serializer.toDataList(projectList, ProjectData.class))
                    .amount((long) projectList.size())
                    .build();
        });
    }
    /**
     * 프로젝트 목표 달성률 계산.
     */
    private BigDecimal achievementRate(Project project) {
        BigDecimal purpose = project.getPurposeAmount();
        if (purpose == null || purpose.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return project.getDonateAmount().divide(purpose, 4, RoundingMode.HALF_UP);
    }

    /**
     * 달성률 기준 프로젝트 정렬.
     */
    private List<Project> sortByAchievementRate(List<Project> projectList, AdminProjectSearchType projectSearchType, Integer limit) {
        Comparator<Project> comparator = Comparator.comparing(this::achievementRate);

        if (projectSearchType == AdminProjectSearchType.DESC_ACHIEVEMENT_RATE) {
            comparator = comparator.reversed();
        }
        if (limit == null) {
            limit = projectList.size();
        }
        return projectList.stream()
                .sorted(comparator)
                .limit(limit)
                .toList();
    }

    /**
     * 후원 건수 기준 프로젝트 정렬.
     */
    private List<Project> sortBySupporterCount(List<Project> projectList, AdminProjectSearchType projectSearchType, Integer limit) {
        List<Reward> rewardList = rewardRepository.findByProjects(projectList);
        List<Donate> donateList = donateRepository.findByRewards(rewardList);

        Map<Long, Long> countMap = donateList.stream()
                .collect(Collectors.groupingBy(
                        d -> d.getReward().getProject().getId(),
                        Collectors.counting()));

        Comparator<Project> comparator = Comparator.comparing(
                (Project p) -> countMap.getOrDefault(p.getId(), 0L));

        if (projectSearchType == AdminProjectSearchType.DESC_SUPPORTER_COUNT) {
            comparator = comparator.reversed();
        }
        if (limit == null) {
            limit = projectList.size();
        }
        return projectList.stream()
                .sorted(comparator)
                .limit(limit)
                .toList();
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
     * 승인 대기 프로젝트 목록 조회.
     *
     * @param limit 최대 조회 개수
     * @return 승인 대기 프로젝트 목록
     */
    public DataCollectionResponse<ProjectData> getPendingProject(Integer limit) {
        return tx.execute(true, () -> {
            List<Project> projectList = projectRepository.findByPending(limit);

            return DataCollectionResponse.<ProjectData>builder()
                    .datas(Serializer.toDataList(projectList, ProjectData.class))
                    .amount((long) projectList.size())
                    .build();
        });
    }
}
