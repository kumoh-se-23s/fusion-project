package config;

import com.minihttp.core.middleware.CorsMiddleware;

import java.util.Arrays;

/**
 * CORS 설정 <br>
 * App.main과 apiTest의 TestServer가 같은 설정을 쓰도록 한곳에 둔다
 */
public final class CorsConfig {

    private CorsConfig() {
    }

    /**
     * auth.properties의 cors.allowed-origins(쉼표로 구분, 예: http://localhost:5173)에 적은 프론트 주소만 허용하고,
     * 쿠키(credentials)를 함께 보낼 수 있게 한다. 소셜 로그인 code / 회원가입 key 쿠키를 확인하는 API에 필요하다 <br>
     * 쿠키를 허용할 때는 모든 주소("*")를 허용할 수 없으므로 주소를 꼭 적어야 한다. 비워 두면 지금까지의 기본 설정을 쓴다
     */
    public static CorsMiddleware corsMiddleware() {
        String[] origins = Arrays.stream(AuthProperties.get("cors.allowed-origins", "").split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toArray(String[]::new);

        if (origins.length == 0) {
            return CorsMiddleware.builder().build();
        }

        return CorsMiddleware.builder()
                .allowOrigins(origins)
                .allowAllMethods()
                .allowAllHeaders()
                .allowCredentials(true)
                .build();
    }
}
