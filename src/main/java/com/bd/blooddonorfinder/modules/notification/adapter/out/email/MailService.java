package com.bd.blooddonorfinder.modules.notification.adapter.out.email;

import com.bd.blooddonorfinder.payload.request.SendMailRequest;

public interface MailService {

    public boolean sendMail(SendMailRequest mailRequest);

}
