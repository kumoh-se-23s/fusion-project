package repository;

import constant.ProjectState;
import model.domain.AppUser;
import model.domain.Category;
import model.domain.DenyProject;
import model.domain.Project;
import repository.manager.SQLExecutor;
import repository.manager.transaction.ConnectionHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ProjectRepository extends BaseRepositoryImpl<Project, Long> {
    // 리워드 변경과 목표금액 갱신을 프로젝트 단위로 직렬화한다.
    public boolean lockForRewardChange(Long projectId) {
        return !SQLExecutor.query(ConnectionHolder.get(),
                "SELECT project_id FROM PROJECT WHERE project_id = ? FOR UPDATE",
                List.of(projectId), rs -> rs.getLong(1)).isEmpty();
    }

    public void recalculatePurposeAmount(Long projectId) {
        int rows = SQLExecutor.update(ConnectionHolder.get(),
                "UPDATE PROJECT SET purpose_amount = (SELECT COALESCE(SUM(reward_per_amount * reward_max_quantity), 0) " +
                        "FROM REWARD WHERE project_fk = ?), updated_at = ?, version = version + 1 WHERE project_id = ?",
                List.of(projectId, LocalDateTime.now(), projectId));
        if (rows != 1) {
            throw new exception.TransactionException("프로젝트 목표금액 갱신에 실패했습니다.");
        }
    }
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
            AppUser maker,
            Category category,
            List<ProjectState> stateList,
            Integer limit,
            Sort sort
    ) {
        Filter filter = Filter.builder()
                .sort(sort)
                .limit(limit)
                .build();

        if (title != null && !title.isBlank()) {
            filter.and("title", title);
        }
        if (category != null) {
            filter.and("category", category);
        }
        if (!stateList.isEmpty()) {
            filter.and("state", stateList);
        }
        if (maker != null) {
            filter.and("maker", maker);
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
}
