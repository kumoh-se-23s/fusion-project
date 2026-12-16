package service.internal;

import constant.Role;
import exception.AlreadyExistException;
import exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import model.domain.AppUser;
import model.domain.UserRole;
import model.domain.UserRoleRelation;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.UserRole.UserRoleResponse;
import repository.UserRepository;
import repository.UserRoleRelationRepository;
import repository.UserRoleRepository;
import service.BaseService;

import java.util.List;

@RequiredArgsConstructor
public class AdminUserRoleService extends BaseService {
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final UserRoleRelationRepository userRoleRelationRepository;

    /**
     * 특정 사용자에게 부여된 권한을 회수합니다.
     *
     * @param userId   대상 사용자 ID
     * @param roleName 회수할 권한
     * @return 삭제 결과 응답
     */
    public DeleteResponse removeRole(long userId, Role roleName) {
        return tx.execute(() -> {
            UserRole role = userRoleRepository.findByRole(roleName).orElseThrow(NotFoundException::new);

            UserRoleRelation relation = userRoleRelationRepository.findByUserAndRole(userId, role.getId()).orElseThrow(NotFoundException::new);

            boolean result = userRoleRelationRepository.delete(relation.getId());

            return new DeleteResponse(result);
        });
    }

    /**
     * 특정 사용자에게 새로운 권한을 부여합니다.
     *
     * @param userId   대상 사용자 ID
     * @param roleName 부여할 권한
     * @return 생성된 사용자-권한 연결 ID 응답
     */
    public IdResponse assignRole(long userId, Role roleName) {
        long relationId = tx.execute(() -> {
            AppUser user = userRepository.findById(userId).orElseThrow(NotFoundException::new);

            UserRole role = userRoleRepository.findByRole(roleName).orElseThrow(NotFoundException::new);

            if (userRoleRelationRepository.findByUserAndRole(userId, role.getId()).isPresent()) {
                throw new AlreadyExistException();
            }

            UserRoleRelation relation = UserRoleRelation.builder()
                    .user(user)
                    .role(role)
                    .build();

            return userRoleRelationRepository.create(relation).getId();

        });

        return new IdResponse(relationId);
    }

    /**
     * 특정 사용자가 보유한 권한 목록을 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 권한 목록 응답
     */
    public UserRoleResponse getRoleByUser(long userId) {
        return tx.execute(() -> {
            if (!userRepository.isExistById(userId)) {
                throw new NotFoundException();
            }

            List<UserRoleRelation> relations = userRoleRelationRepository.findByUserId(userId);

            List<Role> userRoleList = relations.stream().map(r -> r.getRole().getRole()).toList();

            return new UserRoleResponse(userRoleList);
        });
    }

    //Redis?


}
