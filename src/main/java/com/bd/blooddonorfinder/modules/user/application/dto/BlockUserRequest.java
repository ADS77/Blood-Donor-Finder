package com.bd.blooddonorfinder.modules.user.application.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@NoArgsConstructor
@AllArgsConstructor
public class BlockUserRequest {
    @Size(max = 500)
    private String reason;
}
