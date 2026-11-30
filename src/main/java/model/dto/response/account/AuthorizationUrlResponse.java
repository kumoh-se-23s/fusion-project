package model.dto.response.account;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.dto.response.Response;

/**
 * 소셜 제공자 로그인 화면 주소 <br>
 * 토큰(Authorization 헤더)이 필요한 요청은 302 리다이렉트로 이동할 수 없으므로, 주소를 돌려주고 프론트가 이동한다
 */
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AuthorizationUrlResponse extends Response {
    private String url;
}
