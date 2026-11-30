package util;

import java.util.Optional;

/**
 * 소셜 로그인 흐름에서 쓰는 HttpOnly 쿠키를 만들고 읽는다 <br>
 * 콜백 주소나 프론트 주소에 담긴 일회용 값(state, 로그인 code, 회원가입 key)을 같은 값의 쿠키로도 브라우저에 심고,
 * 그 값을 쓰는 요청에서 쿠키와 비교한다. 다른 사람이 보낸 링크를 열면 내 브라우저에는 그 쿠키가 없으므로 막힌다
 */
public final class CookieUtil {

    private CookieUtil() {
    }

    /**
     * Set-Cookie 헤더 값을 만든다 <br>
     * HttpOnly(스크립트가 못 읽음), SameSite=Lax(다른 사이트에서 오는 top-level GET 이동과 같은 사이트 요청에만 실린다)
     *
     * @param name          쿠키 이름
     * @param value         쿠키 값 (지울 때는 빈 문자열)
     * @param path          이 경로의 요청에만 쿠키를 보낸다
     * @param maxAgeSeconds 유효 시간 (0이면 지운다)
     * @param secure        true면 https에서만 보낸다
     */
    public static String build(String name, String value, String path, int maxAgeSeconds, boolean secure) {
        String cookie = name + "=" + value
                + "; Max-Age=" + maxAgeSeconds
                + "; Path=" + path
                + "; HttpOnly; SameSite=Lax";

        return secure ? cookie + "; Secure" : cookie;
    }

    /**
     * Cookie 요청 헤더("a=1; b=2")에서 이름이 name인 값을 꺼낸다
     * @return 값 (헤더가 없거나, 그 이름이 없거나, 값이 비어 있으면 empty)
     */
    public static Optional<String> read(String cookieHeader, String name) {
        if (cookieHeader == null) {
            return Optional.empty();
        }

        for (String pair : cookieHeader.split(";")) {
            String[] nameAndValue = pair.trim().split("=", 2);
            if (nameAndValue.length == 2 && nameAndValue[0].equals(name) && !nameAndValue[1].isBlank()) {
                return Optional.of(nameAndValue[1]);
            }
        }

        return Optional.empty();
    }

    /**
     * Cookie 요청 헤더의 name 쿠키 값이 expected와 같은지
     * @return 쿠키가 있고 값이 같으면 true
     */
    public static boolean matches(String cookieHeader, String name, String expected) {
        return expected != null && read(cookieHeader, name).map(expected::equals).orElse(false);
    }
}
