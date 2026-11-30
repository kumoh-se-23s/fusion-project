package service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import config.AuthProperties;
import constant.RedisKey;
import constant.SocialProvider;
import exception.InvalidException;
import exception.InvalidRequestException;
import exception.UnauthorizedException;
import model.dto.SocialUserInfo;
import util.RedisUtil;

import java.io.IOException;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

public class OAuthClient {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final RedisUtil redisUtil;
    private final HttpClient httpClient;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;

    public OAuthClient(RedisUtil redisUtil, HttpClient httpClient, String clientId, String clientSecret, String redirectUri) {
        this.redisUtil = redisUtil;
        this.httpClient = httpClient;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
    }

    //state에 함께 저장하는 용도. 콜백은 하나(/auth/callback/{provider})이므로 이 값으로 로그인/연동을 나눈다
    //Redis에는 "{제공자}:login" 또는 "{제공자}:link:{userId}"로 저장해, 다른 제공자의 콜백에서 쓰지 못하게 한다
    public static final String STATE_PURPOSE_LOGIN = "login";
    public static final String STATE_PURPOSE_LINK_PREFIX = "link:";

    //state 유효 시간. 로그인 state 쿠키의 Max-Age로도 쓴다
    public static final int STATE_EXPIRE_SECONDS = 300;

    /**
     * 소셜 로그인 화면 주소와 그 주소에 담은 state
     * @param url   소셜 제공자 로그인 화면 주소
     * @param state 주소에 담은 state (로그인은 이 값을 브라우저 쿠키에도 심어 콜백에서 비교한다)
     */
    public record AuthorizationRequest(String url, String state) {
    }

    /**
     * 소셜 로그인/회원가입용 소셜 로그인 화면 주소
     * @param socialProvider 소셜 제공자
     * @return 소셜 제공자 로그인 화면 주소와 state
     */
    public AuthorizationRequest getAuthorizationUrl(SocialProvider socialProvider) {
        return createAuthorizationRequest(socialProvider, STATE_PURPOSE_LOGIN);
    }

    /**
     * 소셜 계정 연동용 소셜 로그인 화면 주소 <br>
     * 소셜이 콜백으로 리다이렉트할 때는 우리 토큰이 오지 않으므로, 누가 연동하는지(userId)를 state에 담아 둔다
     * @param socialProvider 소셜 제공자
     * @param userId         연동을 요청한 로그인한 유저 id
     * @return 소셜 제공자 로그인 화면 주소 (state 포함)
     */
    public String getLinkAuthorizationUrl(SocialProvider socialProvider, long userId) {
        return createAuthorizationRequest(socialProvider, STATE_PURPOSE_LINK_PREFIX + userId).url();
    }

    /**
     * 콜백으로 돌아온 state를 확인하고 지운다 (한 번만 쓸 수 있다)
     * @param state          콜백으로 받은 state
     * @param socialProvider 콜백 경로의 소셜 제공자. state를 만들 때의 제공자와 같아야 한다
     * @return state를 만들 때 저장한 용도 (login 또는 link:{userId})
     * @throws UnauthorizedException state가 없거나 만료됨, 또는 다른 제공자의 state (401)
     */
    public String consumeState(String state, SocialProvider socialProvider) {
        if (state == null || state.isBlank()) {
            throw new UnauthorizedException();
        }

        //꺼내면서 바로 지워야(GETDEL) 같은 state로 동시에 온 두 콜백 중 하나만 통과한다
        String value = redisUtil.getAndDelete(RedisKey.OAUTH_STATE, state).orElseThrow(UnauthorizedException::new);

        String providerPrefix = socialProvider.name() + ":";
        if (!value.startsWith(providerPrefix)) {
            throw new UnauthorizedException();
        }

        return value.substring(providerPrefix.length());
    }

    private AuthorizationRequest createAuthorizationRequest(SocialProvider socialProvider, String purpose) {
        String state = UUID.randomUUID().toString();
        redisUtil.save(RedisKey.OAUTH_STATE, state, socialProvider.name() + ":" + purpose, STATE_EXPIRE_SECONDS);
        return new AuthorizationRequest(buildAuthUrl(socialProvider, state), state);
    }

    /**
     * 소셜 토큰(JSON)으로 소셜 유저 정보를 받아 온다 <br>
     * 고유 ID, 이메일, 이름은 모두 필수다 (APP_USERS의 email, name이 nullable = false). 하나라도 없으면 실패시킨다 <br>
     * 이메일은 소셜 제공자가 인증한 이메일만 믿는다 (인증되지 않은 이메일로 남의 이메일을 선점하는 것을 막는다)
     *
     * @param socialProvider 소셜 제공자
     * @param accessToken    exchangeCode가 돌려준 소셜 access token
     * @return 고유 ID, 이메일, 이름이 모두 채워진 소셜 유저 정보
     * @throws InvalidRequestException 필수 값(고유 ID, 이메일, 이름)이 없거나 이메일이 인증되지 않음 (400)
     */
    public SocialUserInfo fetchUserInfo(SocialProvider socialProvider, String accessToken) {
        JsonNode root = requestUserInfo(socialProvider, accessToken);

        return switch (socialProvider) {
            //구글(OpenID Connect): sub, email, email_verified, name
            case GOOGLE -> buildUserInfo(
                    root.path("sub"),
                    root.path("email"),
                    root.path("email_verified").asBoolean(false),
                    root.path("name"));

            //카카오: id, kakao_account.email, kakao_account.is_email_valid / is_email_verified, kakao_account.profile.nickname
            case KAKAO -> {
                JsonNode account = root.path("kakao_account");
                boolean emailVerified = account.path("is_email_valid").asBoolean(false)
                        && account.path("is_email_verified").asBoolean(false);

                yield buildUserInfo(
                        root.path("id"),
                        account.path("email"),
                        emailVerified,
                        account.path("profile").path("nickname"));
            }

            //네이버: 실패해도 200으로 오므로 resultcode("00"이 성공)를 먼저 본다. 네이버는 인증된 이메일만 준다
            case NAVER -> {
                if (!"00".equals(root.path("resultcode").asText())) {
                    throw new InvalidRequestException("네이버 유저 정보를 받아 오지 못했습니다");
                }
                JsonNode response = root.path("response");

                yield buildUserInfo(
                        response.path("id"),
                        response.path("email"),
                        true,
                        response.path("name"));
            }
        };
    }

    //필수 값(고유 ID, 이메일, 이름)을 확인하고 SocialUserInfo를 만든다
    private SocialUserInfo buildUserInfo(JsonNode providerUserId, JsonNode email, boolean emailVerified, JsonNode name) {
        String id = textOf(providerUserId)
                .orElseThrow(() -> new InvalidRequestException("소셜 계정의 고유 ID를 받지 못했습니다"));
        String verifiedEmail = textOf(email)
                .filter(value -> emailVerified)
                .orElseThrow(() -> new InvalidRequestException("소셜 계정의 인증된 이메일을 받지 못했습니다. 이메일 제공에 동의해 주세요"));
        String userName = textOf(name)
                .orElseThrow(() -> new InvalidRequestException("소셜 계정의 이름을 받지 못했습니다. 이름 제공에 동의해 주세요"));

        return SocialUserInfo.builder()
                .providerUserId(id)
                .email(verifiedEmail)
                .name(userName)
                .build();
    }

    //값이 없거나(필드 없음, null) 비어 있으면 Optional.empty()
    private Optional<String> textOf(JsonNode node) {
        if (node.isMissingNode() || node.isNull()) {
            return Optional.empty();
        }

        String text = node.asText().trim();
        return text.isEmpty() ? Optional.empty() : Optional.of(text);
    }


    private String buildAuthUrl(SocialProvider socialProvider, String state) {
        String provider = socialProvider.name().toLowerCase();
        String responseType = "code";
        String scope = "";

        //구글: OpenID Connect scope (공백으로 구분)
        if (socialProvider.equals(SocialProvider.GOOGLE)) {
            scope = "openid%20email%20profile";
        }

        //카카오: 동의 항목 ID (쉼표로 구분). 개발자 콘솔 동의 항목에서 켜져 있어야 한다
        if (socialProvider.equals(SocialProvider.KAKAO)) {
            scope = "account_email,profile_nickname";
        }

        //네이버: scope를 쓰지 않고, 받을 정보는 개발자 콘솔 설정을 따른다
        if (socialProvider.equals(SocialProvider.NAVER)) {
            scope = "";
        }

        String url = socialProvider.getAuthorizationEndpoint()
                + "?client_id=" + AuthProperties.get(provider + ".client-id")
                + "&redirect_uri=" + AuthProperties.get(provider + ".redirect-uri")
                + "&response_type=" + responseType
                + "&state=" + state;

        if (!scope.isEmpty()) {
            url += "&scope=" + scope;
        }

        return url;
    }

    private String extractString(String json, String key) {
        JsonNode root;
        try {
            root = OBJECT_MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new InvalidException("JSON 처리 못함");
        }

        return root.get(key).asText();
    }

    /**
     * 콜백으로 받은 인가 code를 소셜 access token으로 바꾼다 <br>
     * 인가 code는 한 번만 쓸 수 있고 금방 만료된다. 만료/재사용/잘못된 code는 400으로 실패한다
     *
     * @param socialProvider 소셜 제공자
     * @param code           콜백으로 받은 인가 code
     * @param state          콜백으로 받은 state. 네이버만 토큰 요청에 필요하고, 구글/카카오는 null이어도 된다
     * @return 소셜 access token
     * @throws InvalidRequestException code(네이버는 state도)가 없음, 또는 소셜 제공자가 토큰 발급을 거절함 (400)
     * @throws InvalidException        소셜 서버 오류(5xx), 통신 실패, 응답이 JSON이 아님 (500)
     */
    public String exchangeCode(SocialProvider socialProvider, String code, String state) {
        //값이 없으면 소셜 서버에 보내기 전에 막는다 (encodedForm이 null 값에 500을 내지 않도록)
        if (code == null || code.isBlank()) {
            throw new InvalidRequestException("인가 code가 없습니다");
        }
        if (socialProvider == SocialProvider.NAVER && (state == null || state.isBlank())) {
            throw new InvalidRequestException("state가 없습니다");
        }

        String body = buildTokenRequestsBody(socialProvider, code, state);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(socialProvider.getTokenEndpoint())
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = send(request);

        //소셜 서버 자체 오류는 사용자 잘못이 아니다
        if (response.statusCode() >= 500) {
            throw new InvalidException("소셜 서버 오류 (" + socialProvider.name() + " " + response.statusCode() + ")");
        }

        JsonNode root;
        try {
            root = OBJECT_MAPPER.readTree(response.body());
        } catch (JsonProcessingException e) {
            throw new InvalidException("JSON 처리 못함");
        }

        //구글/카카오는 4xx + error(invalid_grant, KOE320 등), 네이버는 200 + error로 실패를 알려 준다
        if (response.statusCode() != 200 || !root.path("error").isMissingNode()) {
            throw new InvalidRequestException("소셜 토큰을 받지 못했습니다. 다시 로그인해 주세요");
        }

        return textOf(root.path("access_token"))
                .orElseThrow(() -> new InvalidRequestException("소셜 토큰을 받지 못했습니다. 다시 로그인해 주세요"));
    }

    public String getAccessToken(String json) {
        try {
            JsonNode root = OBJECT_MAPPER.readTree(json);

            return root.get("access_token").asText();

        } catch (JsonProcessingException e) {
            throw new InvalidException("JSON 처리 못함");
        }
    }

    private JsonNode requestUserInfo(SocialProvider socialProvider, String accessToken) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(socialProvider.getUserInfoEndpoint())
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + accessToken)
                .header("Accept", "application/json")
                .GET()
                .build();

        String jsonUserInfo = sendRequest(request);
        JsonNode userInfo;
        try {
            userInfo = OBJECT_MAPPER.readTree(jsonUserInfo);
        } catch (JsonProcessingException e) {
            throw new InvalidException("JSON 처리 못함");
        }

        return userInfo;
    }

    /**
     * 소셜 유저 정보 요청을 보내고 본문을 돌려준다
     * @throws InvalidRequestException 소셜 제공자가 4xx로 거절함 (access token 무효/만료, 권한 없음 등, 400)
     * @throws InvalidException        소셜 서버 오류(5xx) 등 그 밖의 응답 (500)
     */
    private String sendRequest(HttpRequest request) {
        HttpResponse<String> response = send(request);
        int status = response.statusCode();

        if (status == 200) {
            return response.body();
        }

        //4xx: 토큰이 무효/만료(401)이거나 동의하지 않은 정보 요청(403) 등. 다시 로그인하면 해결되는 경우다
        if (status >= 400 && status < 500) {
            throw new InvalidRequestException("소셜 유저 정보를 받지 못했습니다. 다시 로그인해 주세요");
        }

        //5xx 또는 예상하지 못한 상태 코드: 소셜 서버 문제
        throw new InvalidException("소셜 서버 오류 (" + status + ")");
    }

    //소셜 서버에 요청을 보낸다. 상태 코드는 부르는 쪽에서 판단한다
    private HttpResponse<String> send(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new InvalidException("소셜 서버 통신 실패");
        } catch (InterruptedException e) {
            //인터럽트 상태를 되돌려 놓아야 위에서 중단을 알 수 있다
            Thread.currentThread().interrupt();
            throw new InvalidException("소셜 요청 중단");
        }
    }

    private String buildTokenRequestsBody(SocialProvider socialProvider, String code, String state) {
        String provider = socialProvider.name().toLowerCase();
        Map<String, String> params = new LinkedHashMap<>();

        params.put("code", code);
        params.put("client_id", AuthProperties.get(provider + ".client-id"));
        params.put("client_secret", AuthProperties.get(provider + ".client-secret"));
        params.put("redirect_uri", AuthProperties.get(provider + ".redirect-uri"));
        params.put("grant_type", "authorization_code");

        //네이버는 토큰 요청에 state가 필수다
        if (socialProvider.equals(SocialProvider.NAVER)) {
            params.put("state", state);
        }

        return encodedForm(params);
    }

    private Optional<String> encode(String value) {
        if (value == null) {
            return Optional.empty();
        }

        return Optional.of(URLEncoder.encode(value, StandardCharsets.UTF_8));
    }

    private String encodedForm(Map<String, String> params) {
        return params.entrySet().stream()
                .map(e -> encode(e.getKey()).orElseThrow(() -> new InvalidException("인코딩 하기 전의 값이 null")) + "=" + encode(e.getValue()).orElseThrow(() -> new InvalidException("인코딩 하기 전의 값이 null")))
                .collect(Collectors.joining("&"));
    }
}
