package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Empties a user row and everything personal around it. The email address and
 * phone number are free for a new account afterwards.
 */
@Component
@RequiredArgsConstructor
public class UserAnonymizer {

    private final UserRepository userRepository;
    private final UserDataEraser userDataEraser;

    /** @return the uploaded files, to be removed from storage once the change is saved */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UserDataEraser.StoredFile> anonymize(User user) {
        List<UUID> contactTokens = Stream.of(user.getEmailToken(), user.getPhoneToken())
                .filter(Objects::nonNull)
                .map(PiiToken::getId)
                .toList();
        clearPersonalFields(user);
        userRepository.saveAndFlush(user);
        List<UserDataEraser.StoredFile> files = userDataEraser.erase(user.getId());
        contactTokens.forEach(userDataEraser::eraseContact);
        return files;
    }

    private static void clearPersonalFields(User user) {
        user.setFirstName("Deleted");
        user.setLastName("user");
        user.setEmailToken(null);
        user.setPhoneToken(null);
        user.setPassword("deleted"); // not a valid hash, so no password matches it
        user.setActive(false);
        user.setEnabled(false);
        user.setIsVerified(false);
        user.setDocumentVerified(false);
        user.setIsAvailable(false);
        user.setImageUrl(null);
        user.setLastDonationDate(null);
        user.setPrivacySettings(null);

        GeoLocation nowhere = new GeoLocation();
        nowhere.setCity("Unknown"); // the column is required
        nowhere.setGeoStatus(GeoStatus.COMPLETED); // keeps the enrichment worker away
        user.setGeoLocation(nowhere);
    }
}
