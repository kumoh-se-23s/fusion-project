package auth;

import com.minihttp.core.route.dependency.security.BearerSchema;
import constant.RedisKey;
import exception.UnauthorizedException;
import util.JwtTokenProvider;
import util.RedisUtil;

public class CurrentUser extends BearerSchema<Long> {
    private final JwtTokenProvider tokenProvider = new JwtTokenProvider();
    private final RedisUtil redisUtil = new RedisUtil();

    /**
     * Bearer 액세스 토큰의 유효성과 Redis 등록 여부를 검증하고 사용자 ID를 반환합니다.
     *
     * @param token 검증할 JWT 액세스 토큰
     * @return 인증된 사용자 ID
     */
    @Override
    protected Long authenticate(String token) {
        if (!this.tokenProvider.validateToken(token)) {
            throw new UnauthorizedException();
        }

        String tokenType = tokenProvider.getTokenType(token);
        if (!tokenType.equals("access")) {
            throw new UnauthorizedException();
        }

        String jti = tokenProvider.getJti(token);
        long userId = tokenProvider.getUserId(token);
        if (!redisUtil.isRegisteredInRedis(tokenType, jti, userId)) {
            throw new UnauthorizedException();
        }

        return tokenProvider.getUserId(token);
    }
}
