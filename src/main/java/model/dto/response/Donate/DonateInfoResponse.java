package model.dto.response.Donate;

import annotation.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.domain.Donate;
import model.dto.response.Response;

import java.math.BigDecimal;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@BindDomain(values = Donate.class)
public class DonateInfoResponse extends Response {

    @DataField(name = "id")
    private Long donateId;

    private BigDecimal amount;

    private Long quantity;

}
