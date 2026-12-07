package controller.external;

import config.AuthProperties;
import constant.Role;
import constant.SocialProvider;
import fixture.AccountFixtures;
import model.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import repository.SocialAccountRepository;
import service.external.AuthService;
import support.ApiEndpoint;
import support.ApiResponse;
import support.ApiTest;
import support.FakeSocialHttpClient;
import support.TestServer;
import util.JwtTokenProvider;

import java.net.URLDecoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 소셜 로그인 콜백의 전체 흐름 (소셜 서버는 {@link FakeSocialHttpClient}가 대신한다) <br>
 * build-url(또는 연동 시작) -> 콜백 -> 프론트 주소 + 쿠키 -> 토큰 교환 / 회원가입 / 연동 확인 순서로 실제 요청을 보낸다
 */
@DisplayName("소셜 로그인 콜백 흐름 (가짜 소셜 서버)")
class SocialCallbackFlowTest extends ApiTest {
    private static final String ACCESS_TOKEN_JSON = "{\"access_token\":\"fake-social-token\",\"token_type\":\"bearer\"}";

    private final FakeSocialHttpClient social = server.socialHttpClient();

    @BeforeEach
    void setUp() {
        social.reset();
        //소셜 회원가입은 기본 권한(USER) 데이터가 있어야 한다
        AccountFixtures.ensureRole(Role.USER);
    }

    // ===================================================================== 소셜 서버 응답

    private static String googleUser(String sub, String email, boolean emailVerified, String name) {
        return "{\"sub\":\"" + sub + "\",\"email\":\"" + email + "\",\"email_verified\":" + emailVerified
                + (name == null ? "" : ",\"name\":\"" + name + "\"") + "}";
    }

    private static String kakaoUser(String id, String email, String nickname) {
        return "{\"id\":\"" + id + "\",\"kakao_account\":{\"email\":\"" + email + "\",\"is_email_valid\":true,"
                + "\"is_email_verified\":true,\"profile\":{\"nickname\":\"" + nickname + "\"}}}";
    }

    private static String naverUser(String id, String email, String name) {
        return "{\"resultcode\":\"00\",\"message\":\"success\",\"response\":{\"id\":\"" + id + "\",\"email\":\"" + email + "\""
                + (name == null ? "" : ",\"name\":\"" + name + "\"") + "}}";
    }

    // ===================================================================== 요청 / 응답 도우미

    /** 주소의 쿼리 값 하나를 URL 디코딩해서 꺼낸다. 없으면 null. */
    private static String queryOf(String url, String key) {
        int questionMark = url.indexOf('?');
        if (questionMark < 0) {
            return null;
        }
        for (String pair : url.substring(questionMark + 1).split("&")) {
            String[] keyAndValue = pair.split("=", 2);
            if (keyAndValue[0].equals(key)) {
                return keyAndValue.length == 2 ? URLDecoder.decode(keyAndValue[1], StandardCharsets.UTF_8) : "";
            }
        }
        return null;
    }

    private static String location(ApiResponse response) {
        return response.header("Location").orElseThrow(() -> new AssertionError("Location 헤더가 없다: " + response));
    }

    /** 응답의 Set-Cookie 중 이름이 name인 쿠키의 값. 없으면 null. */
    private static String setCookieValue(ApiResponse response, String name) {
        List<String> cookies = response.raw().header().getAll("Set-Cookie");
        for (String cookie : cookies) {
            if (cookie.startsWith(name + "=")) {
                return cookie.substring(name.length() + 1, cookie.indexOf(';'));
            }
        }
        return null;
    }

    /** build-url로 로그인을 시작하고 state를 돌려준다 (브라우저에는 같은 값의 oauth_state 쿠키가 심어진다). */
    private String startLogin(SocialProvider provider) {
        ApiResponse response = client.get("/auth/build-url").query("socialProvider", provider.name()).send().assertStatus(302);
        return queryOf(location(response), "state");
    }

    /** 소셜이 브라우저를 콜백으로 보낸 것처럼 요청한다. 로그인은 build-url이 심은 state 쿠키를 함께 보낸다. */
    private ApiResponse loginCallback(SocialProvider provider, String state) {
        return client.get("/auth/callback/" + provider.name())
                .query("code", "fake-auth-code")
                .query("state", state)
                .header("Cookie", "oauth_state=" + state)
                .send().assertStatus(302);
    }

    private ApiResponse loginCallback(SocialProvider provider) {
        return loginCallback(provider, startLogin(provider));
    }

    // ===================================================================== 테스트

    @Nested
    @ApiEndpoint(method = "GET", path = "/auth/callback/{provider}")
    @DisplayName("로그인 / 회원가입")
    class LoginAndSignUp {

        @Test
        @DisplayName("연동된 소셜 계정이면 front-url?code=와 같은 값의 쿠키를 주고, 그 쿠키로 social-login하면 그 유저의 토큰이 나온다")
        void linkedAccountLogsIn() {
            AppUser user = createUser();
            String providerUserId = AccountFixtures.uniqueProviderUserId();
            bean(SocialAccountRepository.class).createSocialAccount(providerUserId, user, SocialProvider.GOOGLE);
            social.replyToken(SocialProvider.GOOGLE, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.GOOGLE, 200, googleUser(providerUserId, unique("g") + "@test.com", true, "구글"));

            ApiResponse callback = loginCallback(SocialProvider.GOOGLE);

            String location = location(callback);
            assertTrue(location.startsWith(TestServer.FRONT_URL + "?code="), location);
            String code = queryOf(location, "code");
            assertEquals(code, setCookieValue(callback, AuthProperties.get("LOGIN_CODE_COOKIE_NAME")), "code 쿠키가 주소의 code와 다르다");

            ApiResponse tokens = client.post("/auth/social-login").query("code", code)
                    .header("Cookie", AuthProperties.get("LOGIN_CODE_COOKIE_NAME") + "=" + code)
                    .send().assertStatus(200);
            assertEquals(user.getId().longValue(), bean(JwtTokenProvider.class).getUserId(tokens.json("/accessToken").asText()));
        }

        @Test
        @DisplayName("소셜 서버에 code를 보내 토큰을 받고, 그 토큰(Bearer)으로 유저 정보를 요청한다")
        void callsSocialServer() {
            social.replyToken(SocialProvider.KAKAO, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.KAKAO, 200,
                    kakaoUser(AccountFixtures.uniqueProviderUserId(), unique("k") + "@test.com", "카카오"));

            loginCallback(SocialProvider.KAKAO);

            List<HttpRequest> requests = social.requests();
            assertEquals(2, requests.size(), requests::toString);
            assertEquals(SocialProvider.KAKAO.getTokenEndpoint(), requests.get(0).uri());
            assertEquals("POST", requests.get(0).method());
            assertEquals(SocialProvider.KAKAO.getUserInfoEndpoint(), requests.get(1).uri());
            assertEquals("Bearer fake-social-token", requests.get(1).headers().firstValue("Authorization").orElse(null));
        }

        @Test
        @DisplayName("처음 온 유저면 front-signup-url?key=와 같은 값의 쿠키를 주고, 그 쿠키로 social-register하면 가입된다")
        void newUserSignsUp() {
            String providerUserId = AccountFixtures.uniqueProviderUserId();
            String email = unique("n") + "@test.com";
            social.replyToken(SocialProvider.NAVER, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.NAVER, 200, naverUser(providerUserId, email, "네이버"));

            ApiResponse callback = loginCallback(SocialProvider.NAVER);

            String location = location(callback);
            assertTrue(location.startsWith(TestServer.FRONT_SIGNUP_URL + "?key="), location);
            String key = queryOf(location, "key");
            assertEquals(key, setCookieValue(callback, AuthProperties.get("SIGNUP_KEY_COOKIE_NAME")), "key 쿠키가 주소의 key와 다르다");

            String nickname = unique("flow");
            ApiResponse tokens = client.post("/user/social-register").query("key", key)
                    .json(Map.of("nickname", nickname, "phone", unique("010")))
                    .header("Cookie", AuthProperties.get("SIGNUP_KEY_COOKIE_NAME") + "=" + key)
                    .send().assertStatus(200);

            ApiResponse me = client.get("/user/me").bearer(tokens.json("/accessToken").asText()).send().assertStatus(200);
            assertEquals(email, me.json("/email").asText(), me::toString);
            assertEquals("네이버", me.json("/name").asText(), me::toString);
            assertEquals(nickname, me.json("/nickname").asText(), me::toString);
            assertTrue(bean(SocialAccountRepository.class)
                    .findBySocialIdentity(SocialProvider.NAVER, providerUserId).isPresent());
        }

        @Test
        @DisplayName("연동되지 않은 소셜 계정인데 같은 이메일 유저가 있으면 error=ALREADY_EXISTS (자동 로그인하지 않는다)")
        void emailAlreadyUsed() {
            AppUser existing = createUser();
            social.replyToken(SocialProvider.GOOGLE, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.GOOGLE, 200,
                    googleUser(AccountFixtures.uniqueProviderUserId(), existing.getEmail(), true, "구글"));

            ApiResponse callback = loginCallback(SocialProvider.GOOGLE);

            assertTrue(location(callback).startsWith(TestServer.FRONT_URL + "?error="), location(callback));
            assertEquals("ALREADY_EXISTS", queryOf(location(callback), "error"));
            assertNull(setCookieValue(callback, AuthProperties.get("LOGIN_CODE_COOKIE_NAME")));
        }

        @Test
        @DisplayName("구글 이메일이 인증되지 않았으면 error=SOCIAL_LOGIN_FAILED")
        void unverifiedEmail() {
            social.replyToken(SocialProvider.GOOGLE, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.GOOGLE, 200,
                    googleUser(AccountFixtures.uniqueProviderUserId(), unique("g") + "@test.com", false, "구글"));

            assertEquals("SOCIAL_LOGIN_FAILED", queryOf(location(loginCallback(SocialProvider.GOOGLE)), "error"));
        }

        @Test
        @DisplayName("이름이 없으면 error=SOCIAL_LOGIN_FAILED")
        void missingName() {
            social.replyToken(SocialProvider.NAVER, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.NAVER, 200,
                    naverUser(AccountFixtures.uniqueProviderUserId(), unique("n") + "@test.com", null));

            assertEquals("SOCIAL_LOGIN_FAILED", queryOf(location(loginCallback(SocialProvider.NAVER)), "error"));
        }

        @Test
        @DisplayName("네이버가 200으로 토큰 error를 보내면 error=SOCIAL_LOGIN_FAILED이고 유저 정보는 요청하지 않는다")
        void naverTokenError() {
            social.replyToken(SocialProvider.NAVER, 200, "{\"error\":\"invalid_request\",\"error_description\":\"no valid data\"}");

            assertEquals("SOCIAL_LOGIN_FAILED", queryOf(location(loginCallback(SocialProvider.NAVER)), "error"));
            assertEquals(1, social.requests().size(), "토큰이 없는데 유저 정보를 요청했다");
        }

        @Test
        @DisplayName("네이버 유저 정보 resultcode가 00이 아니면 error=SOCIAL_LOGIN_FAILED")
        void naverResultCodeError() {
            social.replyToken(SocialProvider.NAVER, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.NAVER, 200, "{\"resultcode\":\"024\",\"message\":\"Authentication failed\"}");

            assertEquals("SOCIAL_LOGIN_FAILED", queryOf(location(loginCallback(SocialProvider.NAVER)), "error"));
        }

        @Test
        @DisplayName("인가 code가 만료/잘못됨(토큰 4xx)이면 error=SOCIAL_LOGIN_FAILED")
        void tokenRejected() {
            social.replyToken(SocialProvider.KAKAO, 400, "{\"error\":\"invalid_grant\",\"error_code\":\"KOE320\"}");

            assertEquals("SOCIAL_LOGIN_FAILED", queryOf(location(loginCallback(SocialProvider.KAKAO)), "error"));
        }

        @Test
        @DisplayName("토큰 서버가 5xx면 error=SOCIAL_SERVER_ERROR")
        void tokenServerError() {
            social.replyToken(SocialProvider.GOOGLE, 503, "Service Unavailable");

            assertEquals("SOCIAL_SERVER_ERROR", queryOf(location(loginCallback(SocialProvider.GOOGLE)), "error"));
        }

        @Test
        @DisplayName("소셜 서버와 통신이 안 되면 error=SOCIAL_SERVER_ERROR")
        void socialServerUnreachable() {
            //응답을 정하지 않으면 FakeSocialHttpClient가 IOException을 던진다

            assertEquals("SOCIAL_SERVER_ERROR", queryOf(location(loginCallback(SocialProvider.KAKAO)), "error"));
        }

        @Test
        @DisplayName("유저 정보 요청이 401(토큰 무효)이면 error=SOCIAL_LOGIN_FAILED")
        void userInfoUnauthorized() {
            social.replyToken(SocialProvider.GOOGLE, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.GOOGLE, 401, "{\"error\":\"invalid_token\"}");

            assertEquals("SOCIAL_LOGIN_FAILED", queryOf(location(loginCallback(SocialProvider.GOOGLE)), "error"));
        }
    }

    @Nested
    @ApiEndpoint(method = "GET", path = "/auth/callback/{provider}")
    @DisplayName("계정 연동")
    class Link {

        /** 로그인한 유저가 연동을 시작한다. 소셜 로그인 화면 주소의 state를 돌려준다. */
        private String startLink(AppUser user, SocialProvider provider) {
            ApiResponse response = client.get("/account/social/" + provider.name() + "/link-url").bearer(login(user))
                    .send().assertStatus(200);
            return queryOf(response.json("/url").asText(), "state");
        }

        /** 연동 콜백은 state 쿠키 없이 온다 (연동 시작이 XHR이라 쿠키를 심지 않는다). */
        private ApiResponse linkCallback(SocialProvider provider, String state) {
            return client.get("/auth/callback/" + provider.name())
                    .query("code", "fake-auth-code")
                    .query("state", state)
                    .send().assertStatus(302);
        }

        @Test
        @DisplayName("연동 콜백은 바로 연동하지 않고 front-link-url?key=를 주고, 본인이 확인하면 연동된다")
        void linksAfterConfirm() {
            AppUser user = createUser();
            String providerUserId = AccountFixtures.uniqueProviderUserId();
            social.replyToken(SocialProvider.KAKAO, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.KAKAO, 200, kakaoUser(providerUserId, unique("k") + "@test.com", "카카오"));

            ApiResponse callback = linkCallback(SocialProvider.KAKAO, startLink(user, SocialProvider.KAKAO));

            String location = location(callback);
            assertTrue(location.startsWith(TestServer.FRONT_LINK_URL + "?key="), location);
            assertEquals("KAKAO", queryOf(location, "provider"));
            assertTrue(bean(SocialAccountRepository.class)
                    .findBySocialIdentity(SocialProvider.KAKAO, providerUserId).isEmpty(), "확인 전에 연동됐다");

            client.post("/account/social/link").query("key", queryOf(location, "key")).bearer(login(user))
                    .send().assertStatus(200);
            assertEquals(user.getId(), bean(SocialAccountRepository.class)
                    .findBySocialIdentity(SocialProvider.KAKAO, providerUserId).orElseThrow().getAppUser().getId());
        }

        @Test
        @DisplayName("공격자가 만든 연동 주소로 피해자가 소셜 로그인해도, 피해자 토큰으로 확인하면 403이고 연동되지 않는다")
        void attackerLinkUrl() {
            AppUser attacker = createUser();
            AppUser victim = createUser();
            String victimProviderUserId = AccountFixtures.uniqueProviderUserId();
            social.replyToken(SocialProvider.GOOGLE, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.GOOGLE, 200,
                    googleUser(victimProviderUserId, unique("v") + "@test.com", true, "피해자"));

            String key = queryOf(location(linkCallback(SocialProvider.GOOGLE, startLink(attacker, SocialProvider.GOOGLE))), "key");

            client.post("/account/social/link").query("key", key).bearer(login(victim)).send().assertStatus(403);
            assertTrue(bean(SocialAccountRepository.class)
                    .findBySocialIdentity(SocialProvider.GOOGLE, victimProviderUserId).isEmpty());
        }

        @Test
        @DisplayName("이미 다른 유저에게 연동된 소셜 계정이면 front-link-url?error=ALREADY_EXISTS")
        void identityTaken() {
            String providerUserId = AccountFixtures.uniqueProviderUserId();
            bean(SocialAccountRepository.class).createSocialAccount(providerUserId, createUser(), SocialProvider.NAVER);
            social.replyToken(SocialProvider.NAVER, 200, ACCESS_TOKEN_JSON);
            social.replyUserInfo(SocialProvider.NAVER, 200, naverUser(providerUserId, unique("n") + "@test.com", "네이버"));

            ApiResponse callback = linkCallback(SocialProvider.NAVER, startLink(createUser(), SocialProvider.NAVER));

            assertTrue(location(callback).startsWith(TestServer.FRONT_LINK_URL + "?error="), location(callback));
            assertEquals("ALREADY_EXISTS", queryOf(location(callback), "error"));
        }

        @Test
        @DisplayName("연동 중 동의 화면에서 취소하면 front-link-url?error=ACCESS_DENIED")
        void linkCancelled() {
            String state = startLink(createUser(), SocialProvider.KAKAO);

            ApiResponse callback = client.get("/auth/callback/KAKAO")
                    .query("state", state).query("error", "access_denied")
                    .send().assertStatus(302);

            assertTrue(location(callback).startsWith(TestServer.FRONT_LINK_URL + "?error="), location(callback));
            assertEquals("ACCESS_DENIED", queryOf(location(callback), "error"));
            assertTrue(social.requests().isEmpty(), "취소했는데 소셜 서버를 불렀다");
        }
    }
}
