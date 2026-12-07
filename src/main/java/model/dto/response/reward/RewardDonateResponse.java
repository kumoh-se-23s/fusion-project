package model.dto.response.reward;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.dto.response.DataCollectionResponse;
import model.dto.response.Donate.DonateUserResponse;
import model.dto.response.Response;

@Builder
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class RewardDonateResponse extends Response {
    private RewardInfoResponse rewardInfoResponse;
    private DataCollectionResponse<DonateUserResponse> donateUserResponses;
}
