package service.external;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import config.AuthProperties;
import constant.SocialProvider;
import constant.RedisKey;
import exception.*;
import model.domain.AppUser;
import model.domain.LocalAccount;
import model.domain.SocialAccount;
import model.dto.AccountData;
import model.dto.PendingSocialLink;
import model.dto.SocialUserInfo;
import model.dto.request.account.DeleteAccountRequest;
import model.dto.response.TokenResponse;
import repository.LocalAccountRepository;
import repository.SocialAccountRepository;
import repository.UserRepository;
import service.BaseService;
import service.OAuthClient;
import util.AccountUtil;
import util.CookieUtil;
import util.JwtTokenProvider;
import util.RedisUtil;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.security.spec.InvalidKeySpecException;
import java.util.Optional;
import java.util.UUID;

public class AuthService extends BaseService {
    //소셜 로그인 콜백에서 만든 키는 10분 동안만 유효
    private static final int SOCIAL_KEY_EXPIRE_SECONDS = 600;

    private final JwtTokenProvider jwtTokenProvider;
    private final AccountUtil accountUtil;
    private final LocalAccountRepository localAccountRepository;
    private final UserRepository userRepository;
    private final OAuthClient oAuthClient;
    private final SocialAccountRepository socialAccountRepository;

    private final RedisUtil redisUtil;

    private final ObjectMapper objectMapper = new ObjectMapper();
    //외부(SocialAuthService, 테스트)에서도 쿠키 이름을 참조할 수 있게 auth.properties에서 읽어 둔다
    public static final String LOGIN_CODE_COOKIE_NAME = AuthProperties.get("LOGIN_CODE_COOKIE_NAME");
    public static final String SIGNUP_KEY_COOKIE_NAME = AuthProperties.get("SIGNUP_KEY_COOKIE_NAME");

    public AuthService(JwtTokenProvider jwtTokenProvider, AccountUtil accountUtil, LocalAccountRepository localAccountRepository, UserRepository userRepository, RedisUtil redisUtil, OAuthClient oAuthClient,
                       SocialAccountRepository socialAccountRepository) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.accountUtil = accountUtil;
        this.localAccountRepository = localAccountRepository;
        this.userRepository = userRepository;
        this.redisUtil = redisUtil;
        this.oAuthClient = oAuthClient;
        this.socialAccountRepository = socialAccountRepository;
    }

    /**
     * 로컬 로그인 (POST /auth/local-login)
     *
     * @param accountData 로그인 아이디, 비밀번호
     * @return access / refresh 토큰
     */
    public TokenResponse localLogin(AccountData accountData) {

        if (accountData.getPassword() == null) {
            throw new InvalidRequestException("비밀번호를 입력해야 합니다.");
        }

        return tx.execute(true, () -> {
            try {
                LocalAccount localAccount = localAccountRepository.findByLoginId(accountData.getLoginId())
                        .orElseThrow(AccountException::new);

                String salt = localAccount.getSalt();
                String savedPassword = localAccount.getPassword();

                if (!accountUtil.matches(accountData.getPassword(), salt, savedPassword)) {
                    throw new PasswordMisMatchException();
                }

                //토큰에는 로컬 계정 id가 아니라 유저 id를 넣는다 (다른 API가 모두 유저 id로 사용자를 찾음)
                //Redis 저장도 회원가입과 같은 방식(키: access/refresh + userId, 값: jti)으로 맞춘다
                return issueTokenPair(localAccount.getUser().getId());
            } catch (NoSuchAlgorithmException e) {
                throw new InvalidException("알고리즘을 찾지 못함");
            } catch (InvalidKeySpecException e) {
                throw new InvalidException("설정 값이 잘못됨");
            }
        });
    }

    /**
     * 소셜 로그인 1단계: 소셜 제공자(카카오/구글 등) 로그인 화면 주소를 만든다 <br>
     * 라우터는 이 state를 stateCookie로 브라우저에 심고, 콜백에서 비교한다
     */
    public OAuthClient.AuthorizationRequest buildAuthorizationUrl(SocialProvider socialProvider) {
        return oAuthClient.getAuthorizationUrl(socialProvider);
    }

    /**
     * 로그인 state를 브라우저에 심는 Set-Cookie 값 <br>
     * HttpOnly(스크립트가 못 읽음), SameSite=Lax(소셜에서 콜백으로 돌아오는 이동에는 실린다), 콜백 경로에서만 보낸다 <br>
     * redirect-uri가 https면 Secure도 붙인다
     */
    public String stateCookie(SocialProvider socialProvider, String state) {
        return CookieUtil.build(
                AuthProperties.get("STATE_COOKIE_NAME"),
                state,
                AuthProperties.get("STATE_COOKIE_PATH"),
                OAuthClient.STATE_EXPIRE_SECONDS,
                isSecure(socialProvider));
    }

    //콜백이 끝나면 state 쿠키를 지운다 (Max-Age=0)
    public String expiredStateCookie(SocialProvider socialProvider) {
        return CookieUtil.build(
                AuthProperties.get("STATE_COOKIE_NAME"),
                "",
                AuthProperties.get("STATE_COOKIE_PATH"),
                0,
                isSecure(socialProvider));
    }

    //redirect-uri가 https면 쿠키에 Secure를 붙인다 (로컬 http 개발 환경에서는 붙이지 않는다)
    private boolean isSecure(SocialProvider socialProvider) {
        return AuthProperties.get(socialProvider.name().toLowerCase() + ".redirect-uri").startsWith("https://");
    }

    /**
     * 콜백 처리 결과
     * @param location 이동할 프론트 주소
     * @param cookie   함께 심을 Set-Cookie 값 (로그인 code 또는 회원가입 key 쿠키). 없으면 null
     */
    public record CallbackResult(String location, String cookie) {
        static CallbackResult redirect(String location) {
            return new CallbackResult(location, null);
        }
    }

    /**
     * 소셜 로그인 2단계: 소셜 제공자가 돌려준 code로 유저 정보를 받아 온다 <br>
     * 로그인: 이미 가입한 유저면 로그인 키를, 처음 온 유저면 회원가입 키를 Redis에 저장하고 프론트 주소를 돌려준다 <br>
     * 연동: 바로 연동하지 않고 연동 대기 키를 저장한다. 로그인한 본인이 POST /account/social/link?key=로 확인해야 연동된다 <br>
     * 이 주소는 브라우저가 직접 들어오므로 실패해도 JSON 에러를 보여 주지 않고, 프론트 주소에 error, message를 붙여 돌려보낸다
     * <ul>
     *   <li>INVALID_STATE: state가 없음/만료/다른 제공자의 state (front-url로 보낸다), 또는 로그인을 시작한 브라우저가 아님</li>
     *   <li>ACCESS_DENIED: 사용자가 소셜 동의 화면에서 취소함</li>
     *   <li>ALREADY_EXISTS: 이미 가입된 이메일, 또는 이미 연동된 소셜 계정</li>
     *   <li>SOCIAL_LOGIN_FAILED: 인가 code 만료/잘못됨, 필수 값(고유 ID, 이메일, 이름) 없음, 소셜이 보낸 그 밖의 error</li>
     *   <li>SOCIAL_SERVER_ERROR: 소셜 서버 오류, 통신 실패</li>
     * </ul>
     * DB 오류 등 그 밖의 서버 오류는 리다이렉트로 덮지 않고 그대로 던진다
     *
     * @param socialProvider 콜백 경로의 소셜 제공자
     * @param code           소셜이 준 인가 code (취소하면 없다)
     * @param state          소셜이 돌려준 state
     * @param error          소셜이 준 error (취소하면 access_denied). 성공하면 없다
     * @param cookieHeader   요청의 Cookie 헤더 (로그인은 state 쿠키가 있어야 한다)
     * @return 이동할 프론트 주소 (로그인/회원가입은 front-url / front-signup-url, 연동은 front-link-url)와,
     *         로그인/회원가입 성공이면 프론트 주소에 붙인 code/key와 같은 값의 쿠키
     */
    public CallbackResult handleCallback(SocialProvider socialProvider, String code, String state, String error, String cookieHeader) {
        //state는 한 번만 쓸 수 있다. 없거나 만료, 다른 제공자의 state면 실패
        String purpose;
        try {
            purpose = oAuthClient.consumeState(state, socialProvider);
        } catch (UnauthorizedException e) {
            return CallbackResult.redirect(errorRedirectUrl(AuthProperties.get("front-url"), "INVALID_STATE", "로그인 시간이 지났습니다. 다시 시도해 주세요"));
        }

        boolean isLink = purpose.startsWith(OAuthClient.STATE_PURPOSE_LINK_PREFIX);
        String failureUrl = isLink ? AuthProperties.get("front-link-url") : AuthProperties.get("front-url");

        //로그인: build-url에서 심은 쿠키의 state와 같아야 한다
        //(다른 사람이 자기 소셜 계정으로 받은 콜백 주소를 보내 와도, 내 브라우저에는 그 state 쿠키가 없으므로 막힌다)
        //연동은 시작이 XHR이라 쿠키 대신 확인 단계(POST /account/social/link)에서 막는다
        if (!isLink && !CookieUtil.matches(cookieHeader, AuthProperties.get("STATE_COOKIE_NAME"), state)) {
            return CallbackResult.redirect(errorRedirectUrl(failureUrl, "INVALID_STATE", "로그인을 시작한 브라우저에서 다시 시도해 주세요"));
        }

        //소셜 동의 화면에서 취소하면 code 없이 error만 온다 (구글/카카오/네이버 모두 access_denied)
        if (error != null && !error.isBlank()) {
            if ("access_denied".equals(error)) {
                return CallbackResult.redirect(errorRedirectUrl(failureUrl, "ACCESS_DENIED", "소셜 로그인을 취소했습니다"));
            }
            return CallbackResult.redirect(errorRedirectUrl(failureUrl, "SOCIAL_LOGIN_FAILED", "소셜 로그인에 실패했습니다. 다시 시도해 주세요"));
        }

        try {
            String socialAccessToken = oAuthClient.exchangeCode(socialProvider, code, state);
            SocialUserInfo socialUserInfo = oAuthClient.fetchUserInfo(socialProvider, socialAccessToken);

            //연동: 연동을 시작할 때 state에 저장해 둔 유저 id와 함께 연동 대기로 저장한다
            if (isLink) {
                long userId = Long.parseLong(purpose.substring(OAuthClient.STATE_PURPOSE_LINK_PREFIX.length()));
                return CallbackResult.redirect(pendingLinkRedirectUrl(userId, socialProvider, socialUserInfo));
            }

            return loginOrSignUp(socialProvider, socialUserInfo);
        } catch (AlreadyExistException e) {
            return CallbackResult.redirect(errorRedirectUrl(failureUrl, "ALREADY_EXISTS", e.getMessage()));
        } catch (BusinessException e) {
            return CallbackResult.redirect(errorRedirectUrl(failureUrl, "SOCIAL_LOGIN_FAILED", e.getMessage()));
        } catch (InvalidException e) {
            //소셜 서버 오류, 통신 실패, 소셜 응답 JSON 처리 실패만 여기서 바꾼다
            //DB 오류(DatabaseException) 등 다른 AppException은 덮지 않고 그대로 올려 원인을 알 수 있게 한다
            return CallbackResult.redirect(errorRedirectUrl(failureUrl, "SOCIAL_SERVER_ERROR", "소셜 서버와 통신하지 못했습니다. 잠시 후 다시 시도해 주세요"));
        }
    }

    //실패 시 프론트로 돌려보낼 주소. 프론트는 error 코드로 분기하고 message를 보여 준다
    private String errorRedirectUrl(String baseUrl, String error, String message) {
        return appendQuery(baseUrl, "error=" + URLEncoder.encode(error, StandardCharsets.UTF_8)
                + "&message=" + URLEncoder.encode(message, StandardCharsets.UTF_8));
    }

    //프론트 주소에 쿼리를 붙인다. 주소에 이미 쿼리가 있으면(예: /my?tab=profile) ?가 아니라 &로 이어 붙인다
    private String appendQuery(String baseUrl, String query) {
        return baseUrl + (baseUrl.contains("?") ? "&" : "?") + query;
    }

    //연동: 소셜 계정 정보를 연동 대기로 저장하고, 프론트가 확인 요청에 쓸 key를 붙여 front-link-url로 보낸다
    private String pendingLinkRedirectUrl(long userId, SocialProvider socialProvider, SocialUserInfo socialUserInfo) {
        //이미 누군가에게 연동된 소셜 계정이면 확인 단계까지 가지 않고 바로 알린다 (확인 단계에서도 다시 검사한다)
        if (socialAccountRepository.isExistSocialIdentity(socialProvider, socialUserInfo.getProviderUserId())) {
            throw new AlreadyExistException("이미 연동된 소셜 계정입니다");
        }

        PendingSocialLink pendingLink = PendingSocialLink.builder()
                .userId(userId)
                .socialProvider(socialProvider)
                .providerUserId(socialUserInfo.getProviderUserId())
                .build();

        String key = UUID.randomUUID().toString();
        try {
            redisUtil.save(RedisKey.SOCIAL_LINK, key, objectMapper.writeValueAsString(pendingLink), SOCIAL_KEY_EXPIRE_SECONDS);
        } catch (JsonProcessingException e) {
            throw new InvalidException("직렬화과정 오류");
        }

        return appendQuery(AuthProperties.get("front-link-url"), "key=" + key + "&provider=" + socialProvider.name());
    }

    //로그인/회원가입: 연동된 소셜 계정이면 로그인 키를, 처음 온 유저면 회원가입 키를 Redis에 저장한다
    //키는 프론트 주소에 붙이고, 같은 값을 쿠키로도 심는다. 키를 쓰는 API는 쿠키와 같은지 확인한다
    //(공격자가 자기 소셜 계정으로 받은 링크를 보내 와도, 내 브라우저에는 그 쿠키가 없으므로 막힌다)
    private CallbackResult loginOrSignUp(SocialProvider socialProvider, SocialUserInfo socialUserInfo) {
        String key = UUID.randomUUID().toString();

        //이미 연동된 소셜 계정이면 그 계정의 유저로 로그인한다
        //이메일이 아니라 (제공자 + 고유 ID)로 찾아야, 이메일이 다른 소셜 계정을 연동한 유저도 로그인할 수 있다
        Optional<SocialAccount> linkedAccount =
                socialAccountRepository.findBySocialIdentity(socialProvider, socialUserInfo.getProviderUserId());
        if (linkedAccount.isPresent()) {
            redisUtil.save(RedisKey.SOCIAL_LOGIN, key, linkedAccount.get().getAppUser().getId(), SOCIAL_KEY_EXPIRE_SECONDS);

            return new CallbackResult(appendQuery(AuthProperties.get("front-url"), "code=" + key),
                    CookieUtil.build(
                            AuthProperties.get("LOGIN_CODE_COOKIE_NAME"),
                            key,
                            AuthProperties.get("LOGIN_CODE_COOKIE_PATH"),
                            SOCIAL_KEY_EXPIRE_SECONDS,
                            isSecure(socialProvider)));
        }

        //연동되지 않은 소셜 계정인데 같은 이메일의 유저가 있으면 자동으로 로그인시키지 않는다
        //(소셜이 준 이메일만 같다고 남의 계정에 들어가는 것을 막는다). 기존 계정으로 로그인한 뒤 연동해야 한다
        String email = socialUserInfo.getEmail();
        if (email != null && userRepository.isExistEmail(email)) {
            throw new AlreadyExistException("이미 가입된 이메일입니다. 기존 계정으로 로그인한 뒤 소셜 계정을 연동해 주세요");
        }

        //회원가입 때 어떤 소셜 제공자로 가입하는지 알아야 하므로 제공자도 함께 저장한다
        SocialUserInfo signupInfo = SocialUserInfo.builder()
                .socialProvider(socialProvider)
                .providerUserId(socialUserInfo.getProviderUserId())
                .email(socialUserInfo.getEmail())
                .name(socialUserInfo.getName())
                .build();

        try {
            redisUtil.save(RedisKey.SOCIAL_SIGNUP, key, objectMapper.writeValueAsString(signupInfo), SOCIAL_KEY_EXPIRE_SECONDS);
        } catch (JsonProcessingException e) {
            throw new InvalidException("직렬화과정 오류");
        }

        return new CallbackResult(appendQuery(AuthProperties.get("front-signup-url"), "key=" + key),
                CookieUtil.build(
                        AuthProperties.get("SIGNUP_KEY_COOKIE_NAME"),
                        key,
                        AuthProperties.get("SIGNUP_KEY_COOKIE_PATH"),
                        SOCIAL_KEY_EXPIRE_SECONDS,
                        isSecure(socialProvider)));
    }

    //소셜 로그인 토큰 발급. 로컬 로그인과 같은 issueTokenPair를 써야 Redis 화이트리스트에 저장된다 <br>
    //userId만으로 토큰을 주므로 밖(라우터)에서 직접 부르지 못하게 private으로 막는다. exchangeLoginCode를 통해서만 쓴다
    private TokenResponse socialLogin(long userId) {
        return issueTokenPair(userId);
    }

    /**
     * 소셜 로그인 3단계: 프론트가 받은 로그인 키(code)를 토큰으로 바꿔 준다 <br>
     * 콜백이 같은 값으로 심은 쿠키(social_login_code)가 있어야 한다. 프론트는 credentials를 포함해 요청해야 한다
     *
     * @param code         콜백이 front-url에 붙여 준 일회용 로그인 키
     * @param cookieHeader 요청의 Cookie 헤더
     * @throws UnauthorizedException 쿠키가 없거나 code와 다름(다른 사람이 보낸 링크), 없거나 만료되었거나 이미 쓴 code (401)
     */
    public TokenResponse exchangeLoginCode(String code, String cookieHeader) {
        //쿠키가 맞지 않으면 code를 지우지 않고 거절한다 (진짜 주인의 브라우저는 그대로 쓸 수 있다)
        if (!CookieUtil.matches(cookieHeader, AuthProperties.get("LOGIN_CODE_COOKIE_NAME"), code)) {
            throw new UnauthorizedException();
        }

        //꺼내면서 바로 지워야(GETDEL) 같은 code로 동시에 온 두 요청 중 하나만 토큰을 받는다
        String userId = redisUtil.getAndDelete(RedisKey.SOCIAL_LOGIN, code).orElseThrow(UnauthorizedException::new);
        return socialLogin(Long.parseLong(userId));
    }

    /**
     * 토큰 재발급 (POST /auth/refresh) <br>
     * refresh 토큰의 서명·만료·타입·Redis 화이트리스트를 검증한 뒤 새 access / refresh 토큰 쌍을 발급한다 <br>
     * 새 토큰 발급 시 Redis의 access / refresh jti도 함께 갱신되어 이전 토큰은 더 이상 쓸 수 없다
     *
     * @param refreshToken 클라이언트가 보낸 refresh 토큰
     * @return 새 access / refresh 토큰
     * @throws UnauthorizedException 토큰이 없거나 형식이 잘못됨, refresh 토큰이 아님, Redis 화이트리스트에 없음 (401)
     */
    public TokenResponse refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new UnauthorizedException();
        }

        if (!jwtTokenProvider.validateToken(refreshToken)) {
            throw new UnauthorizedException();
        }

        String tokenType = jwtTokenProvider.getTokenType(refreshToken);
        if (!"refresh".equals(tokenType)) {
            throw new UnauthorizedException();
        }

        String jti = jwtTokenProvider.getJti(refreshToken);
        long userId = jwtTokenProvider.getUserId(refreshToken);
        if (!redisUtil.isRegisteredInRedis(tokenType, jti, userId)) {
            throw new UnauthorizedException();
        }

        return issueTokenPair(userId);
    }

    public void logout(long userId) {
        redisUtil.delete(RedisKey.ACCESS, userId);
        redisUtil.delete(RedisKey.REFRESH, userId);
    }

    /**
     * 회원 탈퇴 <br>
     * 로컬 계정이 있으면 비밀번호를 확인한다. 소셜로만 가입한 유저는 비밀번호가 없으므로 토큰(로그인한 본인)만으로 탈퇴한다 <br>
     * 유저를 지우면 연동된 소셜 계정도 함께 지워진다 (SOCIAL_ACCOUNT.user_fk ON DELETE CASCADE)
     *
     * @param userId  토큰에서 꺼낸 로그인한 유저 id
     * @param request 확인용 비밀번호 (로컬 계정이 있을 때만 필요)
     * @throws NotFoundException         유저가 없음 (404)
     * @throws InvalidRequestException   로컬 계정이 있는데 비밀번호를 보내지 않음 (400)
     * @throws PasswordMisMatchException 비밀번호가 틀림
     */
    public void deleteAccount(long userId, DeleteAccountRequest request) {
        tx.run(() -> {
            try {
                AppUser appUser = userRepository.findById(userId).orElseThrow(NotFoundException::new);
                Optional<LocalAccount> localAccount = localAccountRepository.findByFk(appUser);

                //로컬 계정이 있으면 비밀번호로 본인 확인을 한 번 더 한다
                if (localAccount.isPresent()) {
                    String checkPassword = request == null ? null : request.getCheckPassword();
                    if (checkPassword == null) {
                        throw new InvalidRequestException("비밀번호를 입력해야 합니다.");
                    }
                    if (!accountUtil.matches(checkPassword, localAccount.get().getSalt(), localAccount.get().getPassword())) {
                        throw new PasswordMisMatchException();
                    }

                    localAccountRepository.delete(localAccount.get().getId());
                }

                userRepository.delete(userId);
            } catch (NoSuchAlgorithmException e) {
                throw new InvalidException("알고리즘을 못 찾음");
            } catch (InvalidKeySpecException e) {
                throw new InvalidException("설정 값이 잘못됨");
            }
        });

        //탈퇴한 유저의 토큰은 바로 못 쓰게 access, refresh 둘 다 지운다
        redisUtil.delete(RedisKey.ACCESS, userId);
        redisUtil.delete(RedisKey.REFRESH, userId);
    }

    //로그인/회원가입 후 토큰 발급 (UserService.localSignUp에서도 사용)
    public TokenResponse issueTokenPair(long userId) {
        String accessToken = jwtTokenProvider.createAccessToken(userId);
        String refreshToken = jwtTokenProvider.createRefreshToken(userId);

        //Redis 저장 시간 = JWT 만료 시간 (setex는 초 단위)
        redisUtil.save(RedisKey.ACCESS, userId, jwtTokenProvider.getJti(accessToken), AuthProperties.getInt("ACCESS_TOKEN_EXPIRE_SECONDS", 0));
        redisUtil.save(RedisKey.REFRESH, userId, jwtTokenProvider.getJti(refreshToken), AuthProperties.getInt("REFRESH_TOKEN_EXPIRE_SECONDS", 0));

        return new TokenResponse(accessToken, refreshToken);
    }
}