package repository;

import model.domain.AppUser;
import model.domain.UserRoleRelation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public class UserRoleRelationRepository extends BaseRepositoryImpl<UserRoleRelation, Long> {

    /**
     * 사용자 ID와 권한 ID로 사용자-권한 연결 정보를 단건 조회합니다.
     *
     * @param userId 사용자 ID
     * @param roleId 권한 ID
     * @return 일치하는 사용자-권한 연결 정보
     */
    public Optional<UserRoleRelation> findByUserAndRole(long userId, long roleId) {
        List<UserRoleRelation> result = find(Filter.builder()
                .conditions(Map.of("user", userId, "role", roleId))
                .limit(1)
                .build());

        return result.stream().findFirst();
    }

    /**
     * 사용자 ID에 해당하는 모든 사용자-권한 연결 목록을 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자-권한 연결 목록
     */
    public List<UserRoleRelation> findByUserId(long userId) {

        return find(Filter.builder()
                .conditions(Map.of("user", userId))
                .build());
    }

    /**
     * 여러 사용자에 해당하는 사용자-권한 연결 목록을 조회합니다.
     *
     * @param users 조회할 사용자 목록
     * @return 사용자-권한 연결 목록
     */
    public List<UserRoleRelation> findByUsers(List<AppUser> users) {

        return find(Filter.builder()
                .conditions(Map.of("user", users))
                .build());
    }

}
