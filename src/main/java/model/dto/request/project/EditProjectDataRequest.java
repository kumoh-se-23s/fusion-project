package model.dto.request.project;

import lombok.*;
import model.dto.request.UpdateRequest;

@Getter
@Builder
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EditProjectDataRequest extends UpdateRequest {
    private String title;

    private String text;

    private byte[] imgFile;
}
