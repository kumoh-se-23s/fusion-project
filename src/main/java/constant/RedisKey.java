package constant;

import lombok.Getter;

@Getter
public enum RedisKey {
    ACCESS("access"),
    REFRESH("refresh"),
    OAUTH_STATE("oauth_state"),
    SOCIAL_LOGIN("social-login"),
    SOCIAL_SIGNUP("social-signup"),
    //소셜 계정 연동 확인 대기. 콜백에서 저장하고, 로그인한 본인이 확인(POST /account/social/link)하면 연동한다
    SOCIAL_LINK("social-link");

    private final String format;

    RedisKey(String format) {
        this.format = format;
    }
}