package model.dto;

import constant.SocialProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 콜백에서 받아 온 소셜 계정을 바로 연동하지 않고 Redis에 잠시 저장해 두는 값 <br>
 * 연동을 시작한 유저(userId)와 확인 요청을 보낸 로그인한 유저가 같을 때만 연동한다 <br>
 * (다른 사람이 만든 연동 주소로 소셜 로그인을 해도, 내 소셜 계정이 그 사람 계정에 연동되지 않게 막는다)
 */
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PendingSocialLink {
    //연동을 시작한 유저 id (연동 시작 때 state에 저장해 둔 값)
    private Long userId;

    private SocialProvider socialProvider;

    //소셜 제공자가 알려 주는 회원 고유 ID
    private String providerUserId;
}
