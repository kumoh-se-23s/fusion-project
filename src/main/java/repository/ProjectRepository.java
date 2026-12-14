package repository;

import constant.ProjectState;
import model.domain.AppUser;
import model.domain.Category;
import model.domain.Project;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ProjectRepository extends BaseRepositoryImpl<Project, Long> {
    public Optional<Project> updateByApprove(Long projectId) {
        return update(projectId, Map.of(
                "state", ProjectState.APPROVED,
                "updatedAt", LocalDateTime.now()
        ));
    }
    public Optional<Project> updateByDonateAmount(Long projectId, BigDecimal amount) {
        return update(projectId, Map.of(
                "donateAmount", amount,
                "updatedAt", LocalDateTime.now()
        ));
    }
    public Optional<Project> updateByPending(Long projectId) {
        return update(projectId, Map.of(
                "state", ProjectState.PENDING_APPROVAL,
                "updatedAt", LocalDateTime.now()
        ));
    }
    public Optional<Project> updateByLike(Long projectId, Long likeCount) {
        return update(projectId, Map.of("likeCount", likeCount));
    }
    public Optional<Project> updateByDislike(Long projectId, Long dislikeCount) {
        return update(projectId, Map.of("dislikeCount", dislikeCount));
    }
    public List<Project> findAllOrderByCreatedAt() {
        return find(Filter.builder()
                .sort(Sort.by(Order.desc("createdAt")))
                .build()
        );
    }
    public List<Project> findByUserId(Long userId) {
        return find(Filter.builder()
                .conditions(Map.of("maker", userId))
                .build()
        );
    }
    public List<Project> findByFilter(
            String title,
            List<AppUser> makers,
            List<Category> categorys,
            List<ProjectState> stateList,
            Integer limit,
            Sort sort
    ) {
        Filter filter = Filter.builder()
                .sort(sort)
                .limit(limit)
                .build();

        if (title != null && !title.isBlank()) {
            filter.like("title", title);
        }
        if (!categorys.isEmpty()) {
            filter.and("category", categorys);
        }
        if (!stateList.isEmpty()) {
            filter.and("state", stateList);
        }
        if (!makers.isEmpty()) {
            filter.and("maker", makers);
        }

        return find(filter);
    }

    public List<Project> findByPending(Integer limit) {
        return find(Filter.builder()
                .conditions(Map.of("state", ProjectState.PENDING_APPROVAL))
                .limit(limit)
                .build()
        );
    }

    public List<Project> findByCategory(List<Category> categoryList) {
        return find(Filter.builder()
                .conditions(Map.of("category", categoryList))
                .build()
        );
    }

    public List<Project> findExpired(LocalDateTime now) {
        return find(Filter.builder()
                    .conditions(Map.of("state", ProjectState.IN_PROGRESS))
                    .build())
            .stream()
            .filter(project -> !project.getEndDate().isAfter(now))
            .toList();
    }

    public List<Project> findReadyToOpen(LocalDateTime now) {
        return find(Filter.builder()
                    .conditions(Map.of("state", ProjectState.APPROVED))
                    .build())
            .stream()
            .filter(project -> !project.getStartDate().isAfter(now))
            .toList();
    }
}
