package model.dto.response.test;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.dto.BaseData;

// 동시성 테스트에서 후원자 한 명의 요청 결과
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class DonateAttemptResult extends BaseData {
    private Long userId;
    private Boolean success;
    // 성공 시 생성된 후원 ID
    private Long donateId;
    // 실패 시 예외 정보
    private String exception;
    private String message;
    private Long elapsedMs;
}
