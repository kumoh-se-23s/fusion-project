package repository;

import model.Serializer;
import model.domain.AppUser;
import model.domain.UserRole;
import model.dto.UserData;
import model.dto.request.user.UpdateUserRequest;
import repository.BaseRepositoryImpl;
import repository.Filter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class UserRepository extends BaseRepositoryImpl<AppUser,Long> {

    /**
     * 사용자 데이터를 도메인 객체로 변환하여 새로운 사용자를 생성합니다.
     *
     * @param userData 생성할 사용자 데이터
     * @return 생성된 사용자 도메인 객체
     */
    public Optional<AppUser> createUser(UserData userData) {
        AppUser appUser = Serializer.toDomain(userData, AppUser.class);

        return Optional.of(create(appUser));
    }

    /**
     * 지정된 사용자의 정보를 부분 수정합니다.
     *
     * @param userId 수정할 사용자 ID
     * @param update 수정할 필드와 값의 맵
     * @return 수정된 사용자 ID
     */
    public Optional<Long> updateUser(long userId, Map<String, Object> update) {
        Optional<AppUser> updateResult = update(userId, update);

        return updateResult.map(AppUser::getId);
    }

    /**
     * 이메일로 사용자를 단건 조회합니다.
     *
     * @param email 조회할 이메일
     * @return 일치하는 사용자 정보
     */
    public Optional<AppUser> findByEmail(String email) {
         List<AppUser> result = find(Filter.builder()
                .conditions(Map.of("email", email))
                .limit(1)
                .build());

         if(result.isEmpty()) {
             return Optional.empty();
         }

         return Optional.of(result.get(0));
    }

    /**
     * 해당 이메일이 이미 등록되어 있는지 확인합니다.
     *
     * @param email 확인할 이메일
     * @return 존재하면 true, 아니면 false
     */
    public boolean isExistEmail(String email) {
        return isExist(Filter.builder()
                .conditions(Map.of("email", email))
                .build());
    }

    /**
     * 해당 휴대폰 번호가 이미 등록되어 있는지 확인합니다.
     *
     * @param phoneNumber 확인할 휴대폰 번호
     * @return 존재하면 true, 아니면 false
     */
    public boolean isExistPhoneNumber(String phoneNumber) {
        return isExist(Filter.builder()
                .conditions(Map.of("phone", phoneNumber))
                .build());
    }

    /**
     * 해당 닉네임이 이미 등록되어 있는지 확인합니다.
     *
     * @param nickname 확인할 닉네임
     * @return 존재하면 true, 아니면 false
     */
    public boolean isExistNickname(String nickname) {
        return isExist(Filter.builder()
                .conditions(Map.of("nickname", nickname))
                .build());
    }

    /**
     * 닉네임 부분 일치(LIKE) 조건으로 사용자 목록을 조회합니다.
     *
     * @param nickName 검색할 닉네임 키워드
     * @return 조건에 일치하는 사용자 목록
     */
    public List<AppUser> findByNickName(String nickName) {
        return find(Filter.builder()
                .likes(Map.of("nickname", nickName))
                .build()
        );
    }
}