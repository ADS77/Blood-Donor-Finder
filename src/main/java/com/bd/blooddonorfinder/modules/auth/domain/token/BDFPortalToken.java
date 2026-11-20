package com.bd.blooddonorfinder.modules.auth.domain.token;

import lombok.Data;

@Data
public class BDFPortalToken {
    private String accessToken;
    private String refreshToken;
}
