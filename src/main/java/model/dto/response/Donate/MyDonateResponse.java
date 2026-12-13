package model.dto.response.Donate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.dto.DonateData;
import model.dto.response.Response;

@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class MyDonateResponse extends Response {
    private DonateData donateData;
    private Boolean isWriteReview;
}
