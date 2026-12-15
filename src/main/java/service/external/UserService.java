package service.external;

import constant.Role;
import exception.AlreadyExistException;
import exception.InvalidException;
import exception.InvalidRequestException;
import exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import model.domain.AppUser;
import model.domain.LocalAccount;
import model.domain.UserRole;
import model.domain.UserRoleRelation;
import model.dto.request.user.LocalSignUpRequest;
import model.dto.request.user.UpdateUserRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.TokenResponse;
import model.dto.response.account.AvailableResponse;
import model.dto.response.user.MyInfoResponse;
import model.dto.response.user.UserPublicResponse;
import repository.LocalAccountRepository;
import repository.UserRepository;
import repository.UserRoleRelationRepository;
import repository.UserRoleRepository;
import service.BaseService;
import util.AccountUtil;
import util.ValidationUtil;

import java.security.NoSuchAlgorithmException;
import java.security.spec.InvalidKeySpecException;

@RequiredArgsConstructor
public class UserService extends BaseService {
    private static final int BAD_REQUEST = 400;

    private final ValidationUtil validationUtil;
    private final LocalAccountRepository localAccountRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final UserRoleRelationRepository userRoleRelationRepository;
    private final AccountUtil accountUtil;
    private final AuthService authService;

    /**
     * 로컬 회원가입을 처리하고 기본 권한 부여 후 토큰 쌍을 발급합니다.
     *
     * @param request 로컬 회원가입 요청 정보
     * @return 발급된 액세스/리프레시 토큰 응답
     */
    public TokenResponse localSignUp(LocalSignUpRequest request) {
        validateSignUp(request);

        long userId = tx.execute(() -> {
            if (localAccountRepository.isExistLoginId(request.getLoginId())) {
                throw new AlreadyExistException("이미 사용 중인 아이디입니다");
            }
            if (userRepository.isExistNickname(request.getNickname())) {
                throw new AlreadyExistException("이미 사용 중인 닉네임입니다");
            }
            if (userRepository.isExistEmail(request.getEmail())) {
                throw new AlreadyExistException("이미 사용 중인 이메일입니다");
            }

            AppUser user = userRepository.create(AppUser.builder()
                    .name(request.getName())
                    .nickname(request.getNickname())
                    .email(request.getEmail())
                    .postal(request.getPostalCode())
                    .address(request.getAddress())
                    .phone(request.getPhone())
                    .build());

            String salt = accountUtil.generateSalt();
            try {
                localAccountRepository.createLocalAccount(user, request.getLoginId(), accountUtil.hash(request.getPassword(), salt), salt);
            } catch (NoSuchAlgorithmException e) {
                throw new InvalidException("알고리즘을 못 찾음");
            } catch (InvalidKeySpecException e) {
                throw new InvalidException("설정 값이 잘못됨");
            }

            //기본 권한(USER) 부여. USER 권한 데이터가 없으면 서버 설정 문제이므로 롤백
            UserRole userRole = userRoleRepository.findByRole(Role.USER)
                    .orElseThrow(() -> new NotFoundException("기본 권한(USER)이 없습니다"));
            userRoleRelationRepository.create(UserRoleRelation.builder()
                    .user(user)
                    .role(userRole)
                    .build());

            return user.getId();
        });

        //가입이 커밋된 뒤에 토큰을 만든다 (가입이 실패하면 Redis에 토큰이 남지 않도록)
        return authService.issueTokenPair(userId);
    }

    /**
     * 회원가입 요청의 필수 입력값이 비어 있지 않은지 검증합니다.
     *
     * @param request 로컬 회원가입 요청 정보
     */
    private void validateSignUp(LocalSignUpRequest request) {
        if (isBlank(request.getLoginId()) || isBlank(request.getPassword())
                || isBlank(request.getName()) || isBlank(request.getNickname()) || isBlank(request.getEmail())) {
            throw new InvalidRequestException("아이디, 비밀번호, 이름, 닉네임, 이메일은 꼭 입력해야 합니다");
        }
    }

    /**
     * 문자열이 null이거나 공백만 포함되어 있는지 확인합니다.
     *
     * @param value 검사할 문자열
     * @return 비어 있으면 true, 아니면 false
     */
    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * 로그인한 사용자의 본인 정보를 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 본인 정보 응답
     */
    public MyInfoResponse getUser(long userId) {
        return tx.execute(true, () -> {
            AppUser user = userRepository.findById(userId).orElseThrow(NotFoundException::new);
            return MyInfoResponse.builder()
                    .userId(user.getId())
                    .name(user.getName())
                    .nickname(user.getNickname())
                    .email(user.getEmail())
                    .postalCode(user.getPostal())
                    .address(user.getAddress())
                    .phone(user.getPhone())
                    .createdAt(user.getCreatedAt())
                    .build();
        });
    }

    /**
     * 특정 사용자의 공개 정보(ID, 닉네임)를 조회합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 공개 정보 응답
     */
    public UserPublicResponse getUserById(long userId) {
        return tx.execute(true, () -> {
            AppUser user = userRepository.findById(userId).orElseThrow(NotFoundException::new);
            return UserPublicResponse.builder()
                    .userId(user.getId())
                    .nickname(user.getNickname())
                    .build();
        });
    }

    /**
     * 로그인한 사용자의 정보를 검증 후 부분 수정합니다.
     *
     * @param userId  수정할 사용자 ID
     * @param request 수정할 사용자 정보 요청
     * @return 수정된 사용자 ID 응답
     */
    public IdResponse updateMyInfo(long userId, UpdateUserRequest request) {
        return tx.execute(() -> {
            AppUser user = userRepository.findById(userId).orElseThrow(NotFoundException::new);

            //닉네임을 보냈고, 지금 내 닉네임과 다를 때만 중복 검사 (안 보냈으면 null)
            String nickname = request.getNickname();
            if (nickname != null
                    && !nickname.equals(user.getNickname())
                    && userRepository.isExistNickname(nickname)) {
                throw new AlreadyExistException("이미 사용 중인 닉네임입니다");
            }

            String phoneNum = request.getPhone();
            if(!validationUtil.isValidPhone(phoneNum)) {
                throw new InvalidRequestException("휴대폰 번호 형식이 올바르지 않습니다. (예: 010-1234-5678)");
            }

            if(phoneNum != null && !phoneNum.equals(user.getPhone()) && userRepository.isExistPhoneNumber(phoneNum)) {
                throw new AlreadyExistException("이미 사용 중인 휴대폰 번호입니다.");
            }

            String postalCode = request.getPostalCode();
            if(!validationUtil.isPostalCode(postalCode)) {
                throw new InvalidRequestException("우편번호 형식이 올바르지 않습니다.");
            }

            Long updateResult = userRepository.updateUser(userId, request.toUpdateMap()).orElseThrow(NotFoundException::new);

            return new IdResponse(updateResult);
        });
    }

    /**
     * 본인 소유 여부를 확인한 뒤 로컬 계정과 사용자를 삭제합니다.
     *
     * @param userId         로그인한 사용자 ID
     * @param localAccountId 삭제할 로컬 계정 ID
     * @return 삭제 결과 응답
     */
    public DeleteResponse deleteLocalAccount(long userId, long localAccountId) {
        return tx.execute(() -> {
            LocalAccount localAccount = localAccountRepository.findById(localAccountId).orElseThrow(NotFoundException::new);

            //남의 계정이면 존재 여부를 알려 주지 않도록 403 대신 404
            if (!localAccount.getUser().getId().equals(userId)) {
                throw new NotFoundException();
            }

            boolean result = userRepository.delete(userId);
            return new DeleteResponse(result);
        });
    }


    /**
     * 이메일의 사용 가능 여부를 확인합니다.
     *
     * @param email 확인할 이메일
     * @return 이메일 사용 가능 여부 응답
     */
    public AvailableResponse isEmailAvailable(String email) {
        return tx.execute(true, () -> {
            boolean result = userRepository.isExistEmail(email);
            return new AvailableResponse(!result);
        });
    }

    /**
     * 닉네임의 사용 가능 여부를 확인합니다.
     *
     * @param nickname 확인할 닉네임
     * @return 닉네임 사용 가능 여부 응답
     */
    public AvailableResponse isNicknameAvailable(String nickname) {
        return tx.execute(true, () -> {
            boolean result = userRepository.isExistNickname(nickname);
            return new AvailableResponse(!result);
        });
    }
}
