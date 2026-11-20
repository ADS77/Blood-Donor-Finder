package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.modules.user.domain.model.User;

public interface PiiService {
    String decryptEmail(User user);

    String decryptPhone(User user);

    String encryptEmail(String email);

    String encryptPhone(String phone);
}
