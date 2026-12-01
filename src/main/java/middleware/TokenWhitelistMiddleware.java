package middleware;

import com.minihttp.core.handler.Handler;
import com.minihttp.core.middleware.Middleware;
import com.minihttp.core.response.JsonResponse;
import com.minihttp.packet.HttpRequest;
import com.minihttp.packet.HttpResponse;
import config.AuthProperties;
import constant.RedisKey;
import exception.InvalidTokenException;
import exception.UnauthorizedException;
import model.dto.response.TokenResponse;
import util.JwtTokenProvider;
import util.RedisUtil;

import java.util.Objects;

public class TokenWhitelistMiddleware implements Middleware {
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;
    private final RedisUtil redisUtil;

    public TokenWhitelistMiddleware(JwtTokenProvider jwtTokenProvider, RedisUtil redisUtil) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.redisUtil = redisUtil;
    }

    @Override
    public HttpResponse handle(HttpRequest request, Handler next) throws Exception {
        //Secure Shema (검색 기능 같은 것들은 게스트들도 가능해야한다)

        String jwt = extractToken(request);

        String jti = jwtTokenProvider.getJti(jwt);
        long userId = jwtTokenProvider.getUserId(jwt);
        String tokenType = jwtTokenProvider.getTokenType(jwt);

        if (redisUtil.isRegisteredInRedis(tokenType, jti, userId)) {
            //AccessToken이 들어온 경우
            if (Objects.equals(tokenType, "access")) {
                return next.handle(request);
            }
            //RefreshToken이 들어온 경우
            else if (Objects.equals(tokenType, "refresh")) {

                return next.handle(request);
//                String newAccessToken = jwtTokenProvider.createAccessToken(userId);
//                String newRefreshToken = jwtTokenProvider.createRefreshToken(userId);
//
//                String newAccessJti = jwtTokenProvider.getJti(newAccessToken);
//                String newRefreshJti = jwtTokenProvider.getJti(newRefreshToken);
//
//                redisUtil.save(RedisKey.ACCESS, userId, newAccessJti, AuthProperties.getInt("ACCESS_TOKEN_EXPIRE_SECONDS", 0));
//                redisUtil.save(RedisKey.REFRESH, userId, newRefreshJti, AuthProperties.getInt("REFRESH_TOKEN_EXPIRE_SECONDS", 0));
//
//                return new JsonResponse(new TokenResponse(newAccessToken, newRefreshToken));
            } else {
                throw new InvalidTokenException();
            }
        }

        throw new UnauthorizedException();
    }

    private String extractToken(HttpRequest request) {
        String value = request.header().get("Authorization")
                .orElseThrow(UnauthorizedException::new);

        if (!value.startsWith(BEARER_PREFIX)) {
            throw new UnauthorizedException();
        }

        String token = value.substring(BEARER_PREFIX.length()).trim();

        if (token.isEmpty()) {
            throw new UnauthorizedException();
        }

        return token;
    }
}
