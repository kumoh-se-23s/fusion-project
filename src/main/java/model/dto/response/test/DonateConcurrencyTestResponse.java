package model.dto.response.test;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.dto.response.Response;

import java.math.BigDecimal;
import java.util.List;

// 후원 동시성 테스트 실행 결과
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class DonateConcurrencyTestResponse extends Response {
    // 한 명만 성공하고 재고/후원 내역/누적 금액이 모두 맞으면 true
    private Boolean passed;
    private String summary;

    private Long initialRemainQuantity;
    private Integer concurrentUsers;

    private Integer successCount;
    private Integer failCount;

    // 테스트 종료 후 DB에 실제로 남은 값
    private Long finalRemainQuantity;
    private Integer savedDonateCount;
    private BigDecimal projectDonateAmount;

    private List<DonateAttemptResult> attempts;

    // 테스트용으로 만든 데이터 삭제 여부
    private Boolean cleanedUp;
}
