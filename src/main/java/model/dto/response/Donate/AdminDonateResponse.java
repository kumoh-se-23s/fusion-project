package model.dto.response.Donate;

import annotation.BindDomain;
import annotation.DataField;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.domain.Donate;
import model.dto.BaseData;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@BindDomain(values = {Donate.class})
public class AdminDonateResponse extends BaseData {

    private Long id;

    @DataField(name = "user.nickname")
    private String userNickname;

    @DataField(name = "reward.name")
    private String rewardName;

    private BigDecimal amount;//후원하는 양

    private Long quantity;

    private LocalDateTime createdAt;

    private Boolean state;


}
