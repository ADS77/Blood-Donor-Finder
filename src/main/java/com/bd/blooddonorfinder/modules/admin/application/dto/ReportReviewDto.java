package com.bd.blooddonorfinder.modules.admin.application.dto;

import java.util.UUID;

/**
 * A report nobody has decided about.
 *
 * @param reportedUserId null when the report is not about a person
 * @param otherReports   how many other reports there are about the same person, decided ones included
 */
public record ReportReviewDto(ReportSource source, UUID id, UUID reportedUserId, String reportedName,
                              String reporterName, String reason, String description, long createdAtEpochMs,
                              long otherReports) {
}
