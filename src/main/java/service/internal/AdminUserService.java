package service.internal;

import constant.Role;
import constant.RedisKey;
import exception.AlreadyExistException;
import exception.InvalidRequestException;
import exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import model.domain.AppUser;
import model.domain.UserRole;
import model.domain.UserRoleRelation;
import model.dto.request.user.AdminUpdateUserRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.user.AdminUserListResponse;
import model.dto.response.user.AdminUserResponse;
import repository.Filter;
import repository.UserRepository;
import repository.UserRoleRelationRepository;
import repository.UserRoleRepository;
import service.BaseService;
import util.RedisUtil;

import java.util.List;

@RequiredArgsConstructor
public class AdminUserService extends BaseService {
    private static final int BAD_REQUEST = 400;

    private final UserRepository userRepository;
    private final RedisUtil redisUtil;

    /**
     * 전체 사용자 목록을 조회합니다.
     *
     * @param limit 조회 개수 상한 (null이면 전체 조회, 1 이상)
     * @return 사용자 목록 응답
     */
    public AdminUserListResponse getAllUsers(Integer limit) {
        if (limit != null && limit <= 0) {
            throw new InvalidRequestException("limit은 1 이상이어야 합니다");
        }

        return tx.execute(true, () -> {
            List<AppUser> users = userRepository.find(Filter.builder()
                    .limit(limit)
                    .build());

            return AdminUserListResponse.builder()
                    .users(users.stream().map(this::toUserResponse).toList())
                    .build();
        });
    }

    /**
     * 특정 사용자의 상세 정보를 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 관리자용 사용자 정보 응답
     */
    public AdminUserResponse getUser(long userId) {
        return tx.execute(true, () -> {
            AppUser user = userRepository.findById(userId).orElseThrow(NotFoundException::new);
            return toUserResponse(user);
        });
    }

    /**
     * AppUser 도메인 객체를 관리자용 사용자 응답 DTO로 변환합니다.
     *
     * @param user 변환할 사용자 도메인 객체
     * @return 관리자용 사용자 정보 응답
     */
    private AdminUserResponse toUserResponse(AppUser user) {
        return AdminUserResponse.builder()
                .userId(user.getId())
                .name(user.getName())
                .nickname(user.getNickname())
                .email(user.getEmail())
                .postalCode(user.getPostal())
                .address(user.getAddress())
                .phone(user.getPhone())
                .createdAt(user.getCreatedAt())
                .build();
    }

    /**
     * 관리자 권한으로 사용자 정보를 중복 검증 후 부분 수정합니다.
     *
     * @param userId  수정할 사용자 ID
     * @param request 수정할 사용자 정보 요청
     * @return 수정된 사용자 ID 응답
     */
    public IdResponse editUser(long userId, AdminUpdateUserRequest request) {
        return tx.execute(() -> {
            AppUser user = userRepository.findById(userId).orElseThrow(NotFoundException::new);

            //값을 보냈고, 지금 값과 다를 때만 중복 검사 (안 보냈으면 null)
            String nickname = request.getNickname();
            if (nickname != null
                    && !nickname.equals(user.getNickname())
                    && userRepository.isExistNickname(nickname)) {
                throw new AlreadyExistException("이미 사용 중인 닉네임입니다");
            }

            String email = request.getEmail();
            if (email != null
                    && !email.equals(user.getEmail())
                    && userRepository.isExistEmail(email)) {
                throw new AlreadyExistException("이미 사용 중인 이메일입니다");
            }

            Long updateResult = userRepository.updateUser(userId, request.toUpdateMap()).orElseThrow(NotFoundException::new);

            return new IdResponse(updateResult);
        });
    }

    /**
     * 사용자를 삭제하고 Redis에 저장된 해당 사용자의 토큰을 제거합니다.
     *
     * @param userId 삭제할 사용자 ID
     * @return 삭제 결과 응답
     */
    public DeleteResponse deleteUser(long userId) {
        DeleteResponse response = tx.execute(() -> {
            if (!userRepository.isExistById(userId)) {
                throw new NotFoundException();
            }

            boolean result = userRepository.delete(userId);
            return new DeleteResponse(result);
        });

        redisUtil.delete(RedisKey.ACCESS, userId);
        redisUtil.delete(RedisKey.REFRESH, userId);

        return response;
    }
}
