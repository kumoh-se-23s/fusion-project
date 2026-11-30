package service.external;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minihttp.packet.protocol.HttpStatus;
import constant.RedisKey;
import constant.SocialProvider;
import exception.AlreadyExistException;
import exception.InvalidException;
import exception.InvalidRequestException;
import exception.NotFoundException;
import exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import model.domain.AppUser;
import model.domain.SocialAccount;
import model.dto.PendingSocialLink;
import model.dto.SocialUserInfo;
import model.dto.response.DeleteResponse;
import model.dto.response.account.AuthorizationUrlResponse;
import model.dto.response.account.MySocialAccountResponse;
import model.dto.response.account.SocialAccountResponse;
import repository.LocalAccountRepository;
import repository.SocialAccountRepository;
import repository.UserRepository;
import service.BaseService;
import service.OAuthClient;
import util.RedisUtil;

import java.util.List;

@RequiredArgsConstructor
public class SocialAccountService extends BaseService {
    private final SocialAccountRepository socialAccountRepository;
    private final UserRepository userRepository;
    private final LocalAccountRepository localAccountRepository;
    private final OAuthClient oAuthClient;
    private final RedisUtil redisUtil;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 내 소셜 계정 조회 (GET /account/social) <br>
     * 로그인한 유저에게 연동된 소셜 계정 목록을 돌려준다
     *
     * @param userId 토큰에서 꺼낸 로그인한 유저 id (믿을 수 있는 값)
     * @return 소셜 계정 목록 (없으면 빈 목록)
     * @throws UnauthorizedException 토큰은 있지만 유저가 이미 사라짐 (401)
     */
    public MySocialAccountResponse getMySocialAccount(long userId) {
        return tx.execute(true, () -> {
            if (!userRepository.isExistById(userId)) {
                throw new UnauthorizedException();
            }

            List<SocialAccountResponse> socialAccounts = socialAccountRepository.findByUserId(userId).stream()
                    .map(socialAccount -> SocialAccountResponse.builder()
                            .socialAccountId(socialAccount.getId())
                            .userId(userId)
                            .socialProvider(socialAccount.getSocialProvider())
                            .build())
                    .toList();

            return MySocialAccountResponse.builder()
                    .socialAccounts(socialAccounts)
                    .build();
        });
    }

    /**
     * 소셜 계정 연동 1단계 (GET /account/social/{provider}/link-url) <br>
     * 연동할 소셜 제공자의 로그인 화면 주소를 돌려준다. 프론트는 이 주소로 이동하고,
     * 소셜 로그인이 끝나면 /auth/callback/{provider}에서 연동이 마무리된다
     *
     * @param userId   토큰에서 꺼낸 로그인한 유저 id (믿을 수 있는 값)
     * @param provider 소셜 제공자 (GOOGLE / KAKAO / NAVER)
     * @return 소셜 제공자 로그인 화면 주소
     * @throws UnauthorizedException 토큰은 있지만 유저가 이미 사라짐 (401)
     * @throws AlreadyExistException 이미 같은 제공자 계정을 연동함 (409)
     */
    public AuthorizationUrlResponse getLinkAuthorizationUrl(long userId, SocialProvider provider) {
        //소셜 화면까지 갔다가 돌아와서 실패하지 않도록, 미리 알 수 있는 실패는 여기서 막는다
        if (!userRepository.isExistById(userId)) {
            throw new UnauthorizedException();
        }
        if (socialAccountRepository.isExistByUserAndProvider(userId, provider)) {
            throw new AlreadyExistException("이미 연동된 소셜 계정입니다");
        }

        return AuthorizationUrlResponse.builder()
                .url(oAuthClient.getLinkAuthorizationUrl(provider, userId))
                .build();
    }

    /**
     * 소셜 계정 연동 확인 (POST /account/social/link?key={key}) <br>
     * 콜백(AuthService.handleCallback)은 연동을 바로 하지 않고 연동 대기 key를 붙여 front-link-url로 보낸다.
     * 프론트가 로그인한 유저의 토큰으로 이 key를 보내면, 연동을 시작한 유저와 같을 때만 연동한다 <br>
     * (공격자가 만든 연동 주소로 내가 소셜 로그인을 해도, 내 토큰으로 확인하면 유저가 달라 막힌다)
     *
     * @param userId 토큰에서 꺼낸 로그인한 유저 id (믿을 수 있는 값)
     * @param key    콜백이 front-link-url에 붙여 준 연동 대기 key (10분 동안, 한 번만 쓸 수 있다)
     * @return 생성된 소셜 계정 정보
     * @throws InvalidRequestException 없거나 만료된 key (400), 연동을 시작한 유저가 아님 (403)
     * @throws AlreadyExistException   이미 연동된 소셜 계정 (409)
     */
    public SocialAccountResponse confirmLink(long userId, String key) {
        //꺼내면서 바로 지운다(GETDEL). 다른 유저가 확인을 시도해도 key는 사라진다
        String json = redisUtil.getAndDelete(RedisKey.SOCIAL_LINK, key)
                .orElseThrow(() -> new InvalidRequestException("연동 시간이 지났습니다. 다시 시도해 주세요"));

        PendingSocialLink pendingLink;
        try {
            pendingLink = objectMapper.readValue(json, PendingSocialLink.class);
        } catch (JsonProcessingException e) {
            throw new InvalidException("Json을 처리하지 못함");
        }

        if (pendingLink.getUserId() == null || pendingLink.getUserId() != userId) {
            throw new InvalidRequestException("연동을 시작한 계정으로 로그인해 주세요", HttpStatus.FORBIDDEN);
        }

        SocialUserInfo socialUserInfo = SocialUserInfo.builder()
                .providerUserId(pendingLink.getProviderUserId())
                .build();

        return linkSocialAccount(userId, socialUserInfo, pendingLink.getSocialProvider());
    }

    /**
     * 소셜 계정 연동 마무리 <br>
     * 연동 확인(confirmLink)에서 부른다. 로그인한 유저 본인에게 소셜 계정을 연결한다
     *
     * @param userId         연동을 확인한 로그인한 유저 id (연동을 시작한 유저와 같은지 confirmLink에서 확인함)
     * @param socialUserInfo 소셜 제공자가 준 유저 정보
     * @param provider       소셜 제공자 (GOOGLE / KAKAO / NAVER)
     * @return 생성된 소셜 계정 정보
     * @throws AlreadyExistException 이미 연동된 소셜 계정 (409)
     * @throws NotFoundException     유저가 없음
     */
    public SocialAccountResponse linkSocialAccount(long userId, SocialUserInfo socialUserInfo, SocialProvider provider) {
        String providerUserId = socialUserInfo.getProviderUserId();

        return tx.execute(() -> {
            AppUser appUser = userRepository.findById(userId).orElseThrow(NotFoundException::new);

            //같은 소셜 계정이 이미 (나 또는 다른 유저에게) 연동되어 있음
            if (socialAccountRepository.isExistSocialIdentity(provider, providerUserId)) {
                throw new AlreadyExistException("이미 연동된 소셜 계정입니다");
            }

            //이 유저는 같은 제공자 계정을 이미 하나 연동했음
            if (socialAccountRepository.isExistByUserAndProvider(userId, provider)) {
                throw new AlreadyExistException("이미 연동된 소셜 계정입니다");
            }

            SocialAccount socialAccount = socialAccountRepository.createSocialAccount(providerUserId, appUser, provider);

            return SocialAccountResponse.builder()
                    .socialAccountId(socialAccount.getId())
                    .userId(userId)
                    .socialProvider(provider)
                    .build();
        });
    }



    /**
     * 소셜 계정 연동 해제 <br>
     * 로그인한 유저 본인의 소셜 계정만 해제할 수 있다 <br>
     * 해제 후에도 로그인할 수단(로컬 계정 또는 다른 소셜 계정)이 하나는 남아 있어야 한다
     *
     * @param userId          토큰에서 꺼낸 로그인한 유저 id (믿을 수 있는 값)
     * @param socialAccountId 요청으로 들어온 소셜 계정 id (조작될 수 있는 값)
     * @param provider        소셜 제공자
     * @return DeleteResponse
     * @throws NotFoundException       없거나 남의 소셜 계정, 또는 제공자가 다름 (404)
     * @throws InvalidRequestException 마지막 로그인 수단이라 해제할 수 없음 (400)
     */
    public DeleteResponse unlinkedSocialAccount(long userId, long socialAccountId, SocialProvider provider) {
        return tx.execute(() -> {
            SocialAccount socialAccount = socialAccountRepository.findById(socialAccountId).orElseThrow(NotFoundException::new);

            //남의 계정이면 존재 여부를 알려 주지 않도록 403 대신 404
            if (!socialAccount.getAppUser().getId().equals(userId)) {
                throw new NotFoundException();
            }

            if (socialAccount.getSocialProvider() != provider) {
                throw new NotFoundException();
            }

            //마지막 로그인 수단을 지우면 다시 로그인할 수 없는 계정이 된다
            boolean hasLocalAccount = localAccountRepository.findByFk(socialAccount.getAppUser()).isPresent();
            boolean hasOtherSocialAccount = socialAccountRepository.findByUserId(userId).size() > 1;
            if (!hasLocalAccount && !hasOtherSocialAccount) {
                throw new InvalidRequestException("마지막 로그인 수단은 해제할 수 없습니다. 다른 로그인 수단을 먼저 연동해 주세요");
            }

            boolean result = socialAccountRepository.delete(socialAccountId);
            return new DeleteResponse(result);
        });
    }
}
