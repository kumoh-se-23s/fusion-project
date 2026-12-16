package repository;

import constant.Role;
import model.domain.UserRole;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public class UserRoleRepository extends BaseRepositoryImpl<UserRole, Long> {

    /**
     * 권한 열거형 값으로 권한 엔티티를 단건 조회합니다.
     *
     * @param role 조회할 권한
     * @return 일치하는 권한 정보
     */
    public Optional<UserRole> findByRole(Role role) {
        List<UserRole> result = find(Filter.builder()
                .conditions(Map.of("role", role))
                .limit(1)
                .build());

        if(result.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(result.getFirst());

    }
}
