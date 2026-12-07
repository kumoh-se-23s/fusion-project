package model.dto;

import annotation.BindDomain;
import annotation.DataField;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.domain.AppUser;
import model.domain.Donate;
import model.domain.Reward;

import java.math.BigDecimal;
import java.time.LocalDateTime;
@Getter
@NoArgsConstructor
@AllArgsConstructor
@BindDomain(values = {Donate.class})
public class DonateData extends BaseData {

    private Long id;

    @DataField(name = "user.id")
    private Long userId;

    @DataField(name = "reward.id")
    private Long rewardId;
    private BigDecimal amount;//후원하는 양

    private Long quantity;

    private LocalDateTime createdAt;

    private Boolean state;


}
