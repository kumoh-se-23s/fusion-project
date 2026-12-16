package service.external;

import constant.Role;
import lombok.RequiredArgsConstructor;
import model.domain.UserRoleRelation;
import model.dto.response.MyRoleResponse;
import repository.UserRoleRelationRepository;
import service.BaseService;

import java.util.List;

@RequiredArgsConstructor
public class UserRoleService extends BaseService {
    private final UserRoleRelationRepository userRoleRelationRepository;

    /**
     * 현재 사용자가 보유한 권한 목록을 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 권한 목록 응답
     */
    public MyRoleResponse getCurrentUserPermissions(long userId) {
        return tx.execute(true, () -> {
            List<UserRoleRelation> relations = userRoleRelationRepository.findByUserId(userId);

            List<Role> userRoleList = relations.stream().map(r -> r.getRole().getRole()).toList();

            return new MyRoleResponse(userRoleList);
        });
    }
}
