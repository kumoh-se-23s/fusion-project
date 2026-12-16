package model.dto.request.user;

import lombok.*;
import model.dto.request.UpdateRequest;

import java.util.Map;

/**
 * 내 정보 수정 (PATCH /user/me) 요청 <br>
 * API 명세서의 Request Body 필드를 받는다. 보낸 값(null이 아닌 값)만 수정된다
 */
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateUserRequest extends UpdateRequest {
    private String name;

    private String nickname;

    //내 정보 조회(MyInfoResponse)와 같은 이름. AppUser에서는 postal 필드다
    private String postalCode;

    private String address;

    private String phone;

    /**
     * 수정 요청 필드를 업데이트용 맵으로 변환하며, postalCode 키를 도메인 필드명인 postal로 매핑합니다.
     *
     * @return null이 아닌 수정 필드와 값의 맵
     */
    @Override
    public Map<String, Object> toUpdateMap() {
        Map<String, Object> updateData = super.toUpdateMap();
        Object postal = updateData.remove("postalCode");
        if (postal != null) {
            updateData.put("postal", postal);
        }
        return updateData;
    }
}
