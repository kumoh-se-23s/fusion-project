package controller.external;

import config.AuthProperties;
import exception.AccountException;
import exception.PasswordMisMatchException;
import exception.UnauthorizedException;
import fixture.AccountFixtures;
import model.domain.AppUser;
import model.dto.AccountData;
import model.dto.response.TokenResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import service.external.AuthService;
import service.external.LocalAccountService;
import support.ApiEndpoint;
import support.ApiResponse;
import support.ApiTest;
import util.JwtTokenProvider;
import constant.RedisKey;
import util.RedisUtil;

import constant.SocialProvider;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("AuthRouter (/auth)")
class AuthRouterTest extends ApiTest {
    private static final String PASSWORD = "password1234!";

    /** 로컬 계정이 있는 유저. 로그인 아이디를 돌려준다. */
    private String createLocalUser(AppUser user) {
        String loginId = unique("login");
        AccountFixtures.createLocalAccount(user, loginId, PASSWORD);
        return loginId;
    }

    private Optional<String> accessJti(long userId) {
        return bean(RedisUtil.class).getValue(RedisKey.ACCESS, userId);
    }

    private Optional<String> refreshJti(long userId) {
        return bean(RedisUtil.class).getValue(RedisKey.REFRESH, userId);
    }

    /** 소셜 로그인 콜백이 하는 것처럼 일회용 로그인 code를 Redis에 넣는다. */
    private String putSocialLoginCode(long userId) {
        String code = UUID.randomUUID().toString();
        bean(RedisUtil.class).save(RedisKey.SOCIAL_LOGIN, code, userId, 600);
        return code;
    }

    /** 소셜 로그인 콜백이 code와 함께 심는 쿠키를 Cookie 요청 헤더 값으로 만든다. */
    private static String loginCodeCookie(String code) {
        return AuthProperties.get("LOGIN_CODE_COOKIE_NAME") + "=" + code;
    }

    private void assertIssuedFor(long userId, String accessToken, String refreshToken) {
        JwtTokenProvider jwt = bean(JwtTokenProvider.class);
        assertEquals(userId, jwt.getUserId(accessToken));
        assertEquals(userId, jwt.getUserId(refreshToken));
        assertEquals("access", jwt.getTokenType(accessToken));
        assertEquals("refresh", jwt.getTokenType(refreshToken));
        assertEquals(Optional.of(jwt.getJti(accessToken)), accessJti(userId), "access jti가 Redis에 없다");
        assertEquals(Optional.of(jwt.getJti(refreshToken)), refreshJti(userId), "refresh jti가 Redis에 없다");
    }

    @Nested
    @ApiEndpoint(method = "POST", path = "/auth/local-login")
    @DisplayName("POST /auth/local-login - 로컬 로그인")
    class LocalLogin {

        @Nested
        @DisplayName("Http")
        class Http {
            @Test
            @DisplayName("맞는 아이디와 비밀번호면 200과 access/refresh 토큰을 돌려준다")
            void success() {
                AppUser user = createUser();
                String loginId = createLocalUser(user);

                ApiResponse response = client.post("/auth/local-login")
                        .json(Map.of("loginId", loginId, "password", PASSWORD))
                        .send().assertStatus(200);

                String accessToken = response.json("/accessToken").asText();
                String refreshToken = response.json("/refreshToken").asText();
                assertFalse(accessToken.isBlank(), response::toString);
                assertFalse(refreshToken.isBlank(), response::toString);
                assertIssuedFor(user.getId(), accessToken, refreshToken);
            }

            @Test
            @DisplayName("받은 access 토큰으로 로그인이 필요한 API(/user/me)를 부를 수 있다")
            void issuedTokenWorks() {
                AppUser user = createUser();
                String loginId = createLocalUser(user);

                String accessToken = client.post("/auth/local-login")
                        .json(Map.of("loginId", loginId, "password", PASSWORD))
                        .send().assertStatus(200)
                        .json("/accessToken").asText();

                ApiResponse me = client.get("/user/me").bearer(accessToken).send().assertStatus(200);
                assertEquals(user.getId(), me.json("/userId").asLong());
            }

            @Test
            @DisplayName("비밀번호가 틀리면 400")
            void wrongPassword() {
                String loginId = createLocalUser(createUser());

                client.post("/auth/local-login")
                        .json(Map.of("loginId", loginId, "password", PASSWORD + "x"))
                        .send().assertStatus(400);
            }

            @Test
            @DisplayName("없는 아이디면 400")
            void unknownLoginId() {
                client.post("/auth/local-login")
                        .json(Map.of("loginId", unique("nobody"), "password", PASSWORD))
                        .send().assertStatus(400);
            }

            @Test
            @DisplayName("[BUG] 비밀번호를 빼고 보내면 400")
            void missingPassword() {
                //BUG: AuthService.localLogin이 입력 값을 검사하지 않아 null 비밀번호가 AccountUtil.hash에서 NPE -> 500
                String loginId = createLocalUser(createUser());

                client.post("/auth/local-login")
                        .json(Map.of("loginId", loginId))
                        .send().assertStatus(400);
            }

            @Test
            @DisplayName("body가 없으면 422")
            void missingBody() {
                ApiResponse response = client.post("/auth/local-login").send().assertStatus(422);
                assertEquals("missing", response.json("/detail/0/type").asText(), response::toString);
            }

            @Test
            @DisplayName("깨진 JSON이면 422")
            void brokenJson() {
                client.post("/auth/local-login").rawJson("{\"loginId\": ").send().assertStatus(422);
            }

            @Test
            @DisplayName("허용하지 않은 메서드는 405")
            void wrongMethod() {
                client.get("/auth/local-login").send().assertStatus(405);
            }
        }

        @Nested
        @DisplayName("Logic")
        class Logic {
            @Test
            @DisplayName("성공하면 그 유저 id로 토큰을 만들고 jti를 Redis에 등록한다")
            void issuesTokens() {
                AppUser user = createUser();
                String loginId = createLocalUser(user);

                TokenResponse result = bean(AuthService.class).localLogin(new AccountData(loginId, PASSWORD));

                assertIssuedFor(user.getId(), result.getAccessToken(), result.getRefreshToken());
            }

            @Test
            @DisplayName("다시 로그인하면 Redis의 jti가 새 토큰 것으로 바뀐다")
            void reloginReplacesJti() {
                AppUser user = createUser();
                String loginId = createLocalUser(user);
                AuthService service = bean(AuthService.class);

                TokenResponse first = service.localLogin(new AccountData(loginId, PASSWORD));
                TokenResponse second = service.localLogin(new AccountData(loginId, PASSWORD));

                JwtTokenProvider jwt = bean(JwtTokenProvider.class);
                assertNotEquals(jwt.getJti(first.getAccessToken()), jwt.getJti(second.getAccessToken()));
                assertEquals(Optional.of(jwt.getJti(second.getAccessToken())), accessJti(user.getId()));
            }

            @Test
            @DisplayName("없는 아이디면 AccountException")
            void unknownLoginId() {
                AccountException e = assertThrows(AccountException.class,
                        () -> bean(AuthService.class).localLogin(new AccountData(unique("nobody"), PASSWORD)));
                assertEquals(400, e.status().code());
            }

            @Test
            @DisplayName("비밀번호가 틀리면 PasswordMisMatchException이고 토큰을 만들지 않는다")
            void wrongPassword() {
                AppUser user = createUser();
                String loginId = createLocalUser(user);

                PasswordMisMatchException e = assertThrows(PasswordMisMatchException.class,
                        () -> bean(AuthService.class).localLogin(new AccountData(loginId, "wrong")));
                assertEquals(400, e.status().code());
                assertTrue(accessJti(user.getId()).isEmpty(), "실패한 로그인인데 Redis에 토큰이 생겼다");
            }
        }
    }

    @Nested
    @ApiEndpoint(method = "POST", path = "/auth/social-login")
    @DisplayName("POST /auth/social-login - 소셜 로그인 code를 토큰으로 교환")
    class SocialLogin {

        @Nested
        @DisplayName("Http")
        class Http {
            @Test
            @DisplayName("Redis에 있는 code면 200과 그 유저의 토큰을 돌려준다")
            void success() {
                AppUser user = createUser();
                String code = putSocialLoginCode(user.getId());

                ApiResponse response = client.post("/auth/social-login").query("code", code)
                        .header("Cookie", loginCodeCookie(code))
                        .send().assertStatus(200);

                assertIssuedFor(user.getId(),
                        response.json("/accessToken").asText(),
                        response.json("/refreshToken").asText());
            }

            @Test
            @DisplayName("code는 한 번만 쓸 수 있다. 두 번째는 401")
            void codeIsOneTime() {
                String code = putSocialLoginCode(createUser().getId());

                client.post("/auth/social-login").query("code", code).header("Cookie", loginCodeCookie(code))
                        .send().assertStatus(200);
                client.post("/auth/social-login").query("code", code).header("Cookie", loginCodeCookie(code))
                        .send().assertStatus(401);
            }

            @Test
            @DisplayName("모르는 code면 401")
            void unknownCode() {
                String code = UUID.randomUUID().toString();
                client.post("/auth/social-login").query("code", code).header("Cookie", loginCodeCookie(code))
                        .send().assertStatus(401);
            }

            @Test
            @DisplayName("code 쿠키가 없으면 401이고 code는 지우지 않는다 (다른 사람이 보낸 로그인 링크를 연 경우)")
            void missingCookie() {
                AppUser user = createUser();
                String code = putSocialLoginCode(user.getId());

                client.post("/auth/social-login").query("code", code).send().assertStatus(401);

                //진짜 주인의 브라우저(쿠키 있음)는 그대로 쓸 수 있다
                client.post("/auth/social-login").query("code", code).header("Cookie", loginCodeCookie(code))
                        .send().assertStatus(200);
            }

            @Test
            @DisplayName("code 쿠키가 다른 값이면 401")
            void otherCookie() {
                String attackerCode = putSocialLoginCode(createUser().getId());
                String myCode = putSocialLoginCode(createUser().getId());

                client.post("/auth/social-login").query("code", attackerCode)
                        .header("Cookie", "other=1; " + loginCodeCookie(myCode))
                        .send().assertStatus(401);
            }

            @Test
            @DisplayName("code가 없으면 422")
            void missingCode() {
                ApiResponse response = client.post("/auth/social-login").send().assertStatus(422);
                assertEquals("code", response.json("/detail/0/loc/1").asText(), response::toString);
            }

            @Test
            @DisplayName("code가 빈 문자열이면 422")
            void emptyCode() {
                client.post("/auth/social-login").query("code", "").send().assertStatus(422);
            }
        }

        @Nested
        @DisplayName("Logic")
        class Logic {
            @Test
            @DisplayName("code를 쓰면 Redis에서 지우고 토큰을 발급한다")
            void exchangesAndDeletesCode() {
                AppUser user = createUser();
                String code = putSocialLoginCode(user.getId());

                TokenResponse result = bean(AuthService.class).exchangeLoginCode(code, loginCodeCookie(code));

                assertIssuedFor(user.getId(), result.getAccessToken(), result.getRefreshToken());
                assertTrue(bean(RedisUtil.class).getValue(RedisKey.SOCIAL_LOGIN, code).isEmpty(), "쓴 code가 Redis에 남아 있다");
            }

            @Test
            @DisplayName("없는 code면 UnauthorizedException")
            void unknownCode() {
                String code = UUID.randomUUID().toString();
                assertThrows(UnauthorizedException.class,
                        () -> bean(AuthService.class).exchangeLoginCode(code, loginCodeCookie(code)));
            }

            @Test
            @DisplayName("쿠키가 없으면 UnauthorizedException이고 code는 Redis에 남는다")
            void missingCookie() {
                String code = putSocialLoginCode(createUser().getId());

                assertThrows(UnauthorizedException.class, () -> bean(AuthService.class).exchangeLoginCode(code, null));
                assertTrue(bean(RedisUtil.class).getValue(RedisKey.SOCIAL_LOGIN, code).isPresent(), "쿠키가 없는데 code가 지워졌다");
            }
        }
    }

    @Nested
    @ApiEndpoint(method = "POST", path = "/auth/refresh")
    @DisplayName("POST /auth/refresh - 토큰 재발급")
    class Refresh {

        @Nested
        @DisplayName("Http")
        class Http {
            @Test
            @DisplayName("유효한 refresh 토큰이면 200과 새 access/refresh 토큰을 돌려주고 Redis jti가 교체된다")
            void success() {
                AppUser user = createUser();
                TokenResponse issued = bean(AuthService.class).issueTokenPair(user.getId());

                ApiResponse response = client.post("/auth/refresh")
                        .bearer(issued.getRefreshToken())
                        .send().assertStatus(200);

                String newAccess = response.json("/accessToken").asText();
                String newRefresh = response.json("/refreshToken").asText();
                assertNotEquals(issued.getAccessToken(), newAccess);
                assertNotEquals(issued.getRefreshToken(), newRefresh);
                assertIssuedFor(user.getId(), newAccess, newRefresh);
            }

            @Test
            @DisplayName("재발급 후 새 access 토큰은 동작하고, 이전 access/refresh 토큰은 401로 거절된다")
            void rotatesTokens() {
                AppUser user = createUser();
                TokenResponse issued = bean(AuthService.class).issueTokenPair(user.getId());

                ApiResponse response = client.post("/auth/refresh")
                        .bearer(issued.getRefreshToken())
                        .send().assertStatus(200);

                String newAccess = response.json("/accessToken").asText();
                client.get("/user/me").bearer(newAccess).send().assertStatus(200);
                client.get("/user/me").bearer(issued.getAccessToken()).send().assertStatus(401);
                client.post("/auth/refresh").bearer(issued.getRefreshToken()).send().assertStatus(401);
            }

            @Test
            @DisplayName("access 토큰으로 재발급을 요청하면 401")
            void accessTokenRejected() {
                AppUser user = createUser();
                String accessToken = login(user);

                client.post("/auth/refresh").bearer(accessToken).send().assertStatus(401);
            }

            @Test
            @DisplayName("로그아웃한 유저의 refresh 토큰이면 401")
            void loggedOutRefreshTokenRejected() {
                AppUser user = createUser();
                TokenResponse issued = bean(AuthService.class).issueTokenPair(user.getId());
                bean(AuthService.class).logout(user.getId());

                client.post("/auth/refresh").bearer(issued.getRefreshToken()).send().assertStatus(401);
            }

            @Test
            @DisplayName("토큰이 없으면 401")
            void noToken() {
                client.post("/auth/refresh").send().assertStatus(401);
            }

            @Test
            @DisplayName("JWT가 아닌 토큰이면 401")
            void invalidToken() {
                client.post("/auth/refresh").bearer("not-a-jwt").send().assertStatus(401);
            }

            @Test
            @DisplayName("Bearer가 아닌 스킴이면 401")
            void wrongScheme() {
                AppUser user = createUser();
                TokenResponse issued = bean(AuthService.class).issueTokenPair(user.getId());

                client.post("/auth/refresh")
                        .header("Authorization", "Basic " + issued.getRefreshToken())
                        .send().assertStatus(401);
            }
        }

        @Nested
        @DisplayName("Logic")
        class Logic {
            @Test
            @DisplayName("유효한 refresh 토큰이면 새 토큰 쌍을 발급하고 Redis를 갱신한다")
            void success() {
                AppUser user = createUser();
                TokenResponse issued = bean(AuthService.class).issueTokenPair(user.getId());

                TokenResponse refreshed = bean(AuthService.class).refresh(issued.getRefreshToken());

                assertNotEquals(issued.getAccessToken(), refreshed.getAccessToken());
                assertNotEquals(issued.getRefreshToken(), refreshed.getRefreshToken());
                assertIssuedFor(user.getId(), refreshed.getAccessToken(), refreshed.getRefreshToken());
            }

            @Test
            @DisplayName("null 또는 빈 토큰이면 UnauthorizedException")
            void blankToken() {
                assertThrows(UnauthorizedException.class, () -> bean(AuthService.class).refresh(null));
                assertThrows(UnauthorizedException.class, () -> bean(AuthService.class).refresh("   "));
            }

            @Test
            @DisplayName("Redis 화이트리스트에 등록되지 않은 refresh 토큰이면 UnauthorizedException")
            void unregisteredToken() {
                AppUser user = createUser();
                String unregistered = bean(JwtTokenProvider.class).createRefreshToken(user.getId());

                assertThrows(UnauthorizedException.class, () -> bean(AuthService.class).refresh(unregistered));
            }
        }
    }

    @Nested
    @ApiEndpoint(method = "POST", path = "/auth/logout")
    @DisplayName("POST /auth/logout - 로그아웃")
    class Logout {

        @Nested
        @DisplayName("Http")
        class Http {
            @Test
            @DisplayName("로그인한 유저면 200이고 Redis의 access/refresh jti가 지워진다")
            void success() {
                AppUser user = createUser();
                String token = login(user);

                client.post("/auth/logout").bearer(token).send().assertStatus(200);

                assertTrue(accessJti(user.getId()).isEmpty(), "access jti가 남아 있다");
                assertTrue(refreshJti(user.getId()).isEmpty(), "refresh jti가 남아 있다");
            }

            @Test
            @DisplayName("[BUG] 로그아웃한 access 토큰으로는 더 이상 로그인이 필요한 API를 부를 수 없다 (401)")
            void tokenRejectedAfterLogout() {
                //BUG: CurrentUser.authenticate가 서명/만료만 보고 Redis 화이트리스트(jti)를 확인하지 않아 로그아웃한 토큰도 통과한다
                AppUser user = createUser();
                String token = login(user);
                client.post("/auth/logout").bearer(token).send().assertStatus(200);

                client.get("/user/me").bearer(token).send().assertStatus(401);
            }

            @Test
            @DisplayName("토큰이 없으면 401")
            void noToken() {
                client.post("/auth/logout").send().assertStatus(401);
            }

            @Test
            @DisplayName("JWT가 아닌 토큰이면 401")
            void invalidToken() {
                client.post("/auth/logout").bearer("not-a-jwt").send().assertStatus(401);
            }

            @Test
            @DisplayName("Bearer가 아닌 스킴이면 401")
            void wrongScheme() {
                client.post("/auth/logout").header("Authorization", "Basic " + login(createUser()))
                        .send().assertStatus(401);
            }
        }

        @Nested
        @DisplayName("Logic")
        class Logic {
            @Test
            @DisplayName("그 유저의 access/refresh jti만 지우고 다른 유저 것은 건드리지 않는다")
            void deletesOnlyOwnTokens() {
                AppUser me = createUser();
                AppUser other = createUser();
                login(me);
                login(other);

                bean(AuthService.class).logout(me.getId());

                assertTrue(accessJti(me.getId()).isEmpty());
                assertTrue(refreshJti(me.getId()).isEmpty());
                assertTrue(accessJti(other.getId()).isPresent(), "다른 유저의 토큰까지 지워졌다");
                assertTrue(refreshJti(other.getId()).isPresent(), "다른 유저의 토큰까지 지워졌다");
            }

            @Test
            @DisplayName("로그인한 적 없는 유저를 로그아웃해도 예외가 없다")
            void logoutWithoutLogin() {
                assertDoesNotThrow(() -> bean(AuthService.class).logout(createUser().getId()));
            }
        }
    }

    @Nested
    @ApiEndpoint(method = "GET", path = "/auth/check-login-id")
    @DisplayName("GET /auth/check-login-id - 로그인 아이디 중복 확인")
    class CheckLoginId {

        @Nested
        @DisplayName("Http")
        class Http {
            @Test
            @DisplayName("아무도 안 쓰는 아이디면 available=true")
            void available() {
                ApiResponse response = client.get("/auth/check-login-id").query("login_id", unique("free"))
                        .send().assertStatus(200);
                assertTrue(response.json("/available").isBoolean(), response::toString);
                assertTrue(response.json("/available").asBoolean(), response::toString);
            }

            @Test
            @DisplayName("이미 있는 아이디면 available=false")
            void taken() {
                String loginId = createLocalUser(createUser());

                ApiResponse response = client.get("/auth/check-login-id").query("login_id", loginId)
                        .send().assertStatus(200);
                assertFalse(response.json("/available").asBoolean(true), response::toString);
            }

            @Test
            @DisplayName("login_id가 없으면 422")
            void missingLoginId() {
                ApiResponse response = client.get("/auth/check-login-id").send().assertStatus(422);
                assertEquals("login_id", response.json("/detail/0/loc/1").asText(), response::toString);
            }

            @Test
            @DisplayName("camelCase(loginId)로 보내면 login_id가 없는 것과 같아 422")
            void wrongQueryName() {
                client.get("/auth/check-login-id").query("loginId", unique("free")).send().assertStatus(422);
            }
        }

        @Nested
        @DisplayName("Logic")
        class Logic {
            @Test
            @DisplayName("없는 아이디는 true, 있는 아이디는 false")
            void checksExistence() {
                String loginId = createLocalUser(createUser());
                LocalAccountService service = bean(LocalAccountService.class);

                assertFalse(service.checkDuplicateLoginId(loginId).isAvailable());
                assertTrue(service.checkDuplicateLoginId(unique("free")).isAvailable());
            }
        }
    }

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

    @Nested
    @ApiEndpoint(method = "GET", path = "/auth/build-url")
    @DisplayName("GET /auth/build-url - 소셜 로그인 시작")
    class BuildUrl {

        @Nested
        @DisplayName("Http")
        class Http {
            @Test
            @DisplayName("302로 소셜 로그인 화면에 보내고, 주소의 state를 HttpOnly 쿠키로도 심는다")
            void redirectsWithStateCookie() {
                ApiResponse response = client.get("/auth/build-url").query("socialProvider", "GOOGLE")
                        .send().assertStatus(302);

                String location = response.header("Location").orElseThrow();
                assertTrue(location.startsWith(SocialProvider.GOOGLE.getAuthorizationEndpoint()), location);

                String state = queryOf(location, "state");
                assertNotNull(state, location);

                String cookie = response.header("Set-Cookie").orElseThrow();
                assertTrue(cookie.startsWith("oauth_state=" + state + ";"), cookie);
                assertTrue(cookie.contains("HttpOnly"), cookie);
                assertTrue(cookie.contains("SameSite=Lax"), cookie);
                assertTrue(cookie.contains("Path=/auth/callback"), cookie);
            }
        }
    }

    //소셜 서버(code 교환)를 부르기 전에 끝나는 경우만 본다. 연동 콜백은 front-link-url 설정이 있어야 해서 여기서 보지 않는다
    @Nested
    @ApiEndpoint(method = "GET", path = "/auth/callback/{provider}")
    @DisplayName("GET /auth/callback/{provider} - 소셜 로그인 콜백")
    class Callback {

        /** build-url을 불러 로그인 state를 만든다. 그 state를 돌려준다 (쿠키 값도 같다). */
        private String startLogin(SocialProvider provider) {
            ApiResponse response = client.get("/auth/build-url").query("socialProvider", provider.name())
                    .send().assertStatus(302);
            return queryOf(response.header("Location").orElseThrow(), "state");
        }

        private String errorOf(ApiResponse response) {
            return queryOf(response.header("Location").orElseThrow(), "error");
        }

        @Nested
        @DisplayName("Http")
        class Http {
            @Test
            @DisplayName("state가 없으면 422가 아니라 302로 front-url?error=INVALID_STATE에 보내고 state 쿠키를 지운다")
            void missingState() {
                ApiResponse response = client.get("/auth/callback/GOOGLE").send().assertStatus(302);

                assertEquals("INVALID_STATE", errorOf(response), response::toString);
                String cookie = response.header("Set-Cookie").orElseThrow();
                assertTrue(cookie.startsWith("oauth_state=;"), cookie);
                assertTrue(cookie.contains("Max-Age=0"), cookie);
            }

            @Test
            @DisplayName("동의 화면에서 취소하면(code 없이 error=access_denied) 302로 error=ACCESS_DENIED에 보낸다")
            void accessDenied() {
                String state = startLogin(SocialProvider.KAKAO);

                ApiResponse response = client.get("/auth/callback/KAKAO")
                        .query("state", state)
                        .query("error", "access_denied")
                        .header("Cookie", "oauth_state=" + state)
                        .send().assertStatus(302);

                assertEquals("ACCESS_DENIED", errorOf(response), response::toString);
            }

            @Test
            @DisplayName("소셜이 그 밖의 error를 보내면 error=SOCIAL_LOGIN_FAILED")
            void otherError() {
                String state = startLogin(SocialProvider.NAVER);

                ApiResponse response = client.get("/auth/callback/NAVER")
                        .query("state", state)
                        .query("error", "server_error")
                        .header("Cookie", "oauth_state=" + state)
                        .send().assertStatus(302);

                assertEquals("SOCIAL_LOGIN_FAILED", errorOf(response), response::toString);
            }

            @Test
            @DisplayName("로그인을 시작한 브라우저의 state 쿠키가 없으면 error=INVALID_STATE (다른 사람의 콜백 주소를 연 경우)")
            void missingStateCookie() {
                String state = startLogin(SocialProvider.GOOGLE);

                ApiResponse response = client.get("/auth/callback/GOOGLE")
                        .query("state", state)
                        .query("code", "attacker-code")
                        .send().assertStatus(302);

                assertEquals("INVALID_STATE", errorOf(response), response::toString);
            }

            @Test
            @DisplayName("state 쿠키가 다른 값이면 error=INVALID_STATE")
            void otherStateCookie() {
                String attackerState = startLogin(SocialProvider.GOOGLE);
                String myState = startLogin(SocialProvider.GOOGLE);

                ApiResponse response = client.get("/auth/callback/GOOGLE")
                        .query("state", attackerState)
                        .query("code", "attacker-code")
                        .header("Cookie", "other=1; oauth_state=" + myState)
                        .send().assertStatus(302);

                assertEquals("INVALID_STATE", errorOf(response), response::toString);
            }

            @Test
            @DisplayName("다른 제공자의 state면 error=INVALID_STATE")
            void otherProviderState() {
                String googleState = startLogin(SocialProvider.GOOGLE);

                ApiResponse response = client.get("/auth/callback/KAKAO")
                        .query("state", googleState)
                        .query("error", "access_denied")
                        .header("Cookie", "oauth_state=" + googleState)
                        .send().assertStatus(302);

                assertEquals("INVALID_STATE", errorOf(response), response::toString);
            }

            @Test
            @DisplayName("state는 한 번만 쓸 수 있다. 두 번째는 error=INVALID_STATE")
            void stateIsOneTime() {
                String state = startLogin(SocialProvider.KAKAO);

                client.get("/auth/callback/KAKAO")
                        .query("state", state).query("error", "access_denied")
                        .header("Cookie", "oauth_state=" + state)
                        .send().assertStatus(302);
                ApiResponse second = client.get("/auth/callback/KAKAO")
                        .query("state", state).query("error", "access_denied")
                        .header("Cookie", "oauth_state=" + state)
                        .send().assertStatus(302);

                assertEquals("INVALID_STATE", errorOf(second), second::toString);
            }
        }
    }
}
