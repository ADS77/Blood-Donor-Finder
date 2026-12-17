package com.bd.blooddonorfinder.modules.user.application.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Deletes the rows that only concern one person, and blanks private details in
 * rows other people still need. Runs in the caller's transaction, which must
 * have flushed its own changes.
 */
@Component
@RequiredArgsConstructor
public class UserDataEraser {

    private static final List<String> OWN_ROWS = List.of(
            "DELETE FROM push_token WHERE user_id = ?",
            "DELETE FROM notification WHERE recipient_id = ?",
            "DELETE FROM password_reset_token WHERE user_id = ?",
            "DELETE FROM otp_codes WHERE user_id = ?",
            "DELETE FROM user_session WHERE user_id = ?",
            "DELETE FROM oauth2_account WHERE user_id = ?",
            "DELETE FROM user_block WHERE blocker_user_id = ?",
            "DELETE FROM user_block WHERE blocked_user_id = ?",
            "DELETE FROM live_location_session WHERE sender_id = ?",
            "DELETE FROM live_location_session WHERE recipient_id = ?",
            "DELETE FROM request_draft WHERE user_id = ?",
            "DELETE FROM saved_search WHERE user_id = ?",
            "DELETE FROM self_reported_donation WHERE user_id = ?",
            "DELETE FROM reward_entry WHERE user_id = ?",
            "DELETE FROM reward_account WHERE user_id = ?",
            "DELETE FROM user_badge WHERE user_id = ?",
            "DELETE FROM account_suspension WHERE user_id = ?",
            "DELETE FROM organization_follow WHERE user_id = ?",
            "DELETE FROM data_export_request WHERE user_id = ?");

    /** Other people keep their chat and donation history, without the private parts. */
    private static final List<String> SHARED_ROWS = List.of(
            "UPDATE blood_request SET patient_name = NULL, instructions = NULL, message = NULL WHERE requester_id = ?",
            "UPDATE chat_message SET body = 'Deleted', metadata = NULL "
                    + "WHERE sender_id = ? AND message_type::text IN ('CONTACT', 'LOCATION', 'LIVE_LOCATION')");

    private final JdbcTemplate jdbcTemplate;

    public record StoredFile(String bucket, String objectKey) {
    }

    /** @return the uploaded files, to be removed from storage once the deletion is saved */
    public List<StoredFile> erase(UUID userId) {
        List<StoredFile> files = jdbcTemplate.query(
                "SELECT bucket, object_key FROM document WHERE owner_id = ?",
                (row, index) -> new StoredFile(row.getString("bucket"), row.getString("object_key")), userId);
        jdbcTemplate.update("DELETE FROM document WHERE owner_id = ?", userId);
        OWN_ROWS.forEach(statement -> jdbcTemplate.update(statement, userId));
        SHARED_ROWS.forEach(statement -> jdbcTemplate.update(statement, userId));
        return files;
    }

    /** Removes an encrypted email address or phone number nobody uses any more. */
    public void eraseContact(UUID tokenId) {
        jdbcTemplate.update("""
                DELETE FROM pii_tokens t WHERE t.id = ? AND NOT EXISTS (
                    SELECT 1 FROM app_user u WHERE u.email_token_id = t.id OR u.phone_token_id = t.id)
                """, tokenId);
    }
}
