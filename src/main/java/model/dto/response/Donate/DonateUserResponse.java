package model.dto.response.Donate;

import annotation.BindDomain;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import model.domain.AppUser;
import model.dto.response.Response;
import model.dto.response.user.UserAddressResponse;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@BindDomain(values = AppUser.class)
public class DonateUserResponse extends Response {
    private DonateInfoResponse donateInfoResponse;
    private UserAddressResponse userAddressResponse;

}
