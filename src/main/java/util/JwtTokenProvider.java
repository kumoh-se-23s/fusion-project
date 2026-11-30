package util;

import com.fasterxml.jackson.databind.ObjectMapper;
import config.AuthProperties;
import exception.TokenExpiredException;
import exception.UnauthorizedException;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.*;


public class JwtTokenProvider {
    final private ObjectMapper objectMapper = new ObjectMapper();

    final private String alg = "HS256";

    final private SecretKey key = Keys.hmacShaKeyFor(
            AuthProperties.get("jwt.secret")
                    .getBytes(StandardCharsets.UTF_8));


    public String createAccessToken(long userId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + 1000L * AuthProperties.getInt("ACCESS_TOKEN_EXPIRE_SECONDS", 0));

        return Jwts.builder()
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .claim("type", "access")
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    public String createRefreshToken(long userId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + 1000L * AuthProperties.getInt("REFRESH_TOKEN_EXPIRE_SECONDS", 0));

        return Jwts.builder()
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .claim("type", "refresh")
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }


    private Claims getClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            throw new TokenExpiredException();
        } catch (JwtException | IllegalArgumentException e) {
            throw new UnauthorizedException();
        }
    }

    //Jwt토큰의 형식 검사
    public boolean validateToken(String token) throws JwtException, IllegalArgumentException {
        Claims claims = getClaims(token);

        if (claims.getSubject() == null || claims.getSubject().isEmpty()) {
            return false;
        }

        if (claims.getId() == null || claims.getId().isEmpty()) {
            return false;
        }

        //access도 아니고 refresh도 아닐 때만 거절 (|| 로 쓰면 어떤 토큰이든 항상 false가 된다)
        if (!"access".equals(claims.get("type", String.class)) && !"refresh".equals(claims.get("type", String.class))) {
            return false;
        }

        return true;
    }

    public long getUserId(String token) {
        String stringTypeUserId = getClaims(token).getSubject();

        return Long.parseLong(stringTypeUserId);
    }

    public String getJti(String token) {
        return getClaims(token).getId();
    }

    public String getTokenType(String token) throws JwtException, IllegalArgumentException {
        Claims claims = getClaims(token);
        return claims.get("type", String.class);
    }
}