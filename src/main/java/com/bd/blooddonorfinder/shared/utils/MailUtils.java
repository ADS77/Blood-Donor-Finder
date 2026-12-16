package com.bd.blooddonorfinder.shared.utils;

import java.util.regex.Pattern;

public class MailUtils {
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^(?=.{1,64}@)[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*@"
                    + "[^-][A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*(\\.[A-Za-z]{2,})$");

    public static boolean isValidEmail(String email){
        if(email == null || email.isBlank()){
            return false;
        }
        return EMAIL_PATTERN
                .matcher(email)
                .matches();
    }

    /**
     * Renders the daily notification digest. Items are plain text and are
     * HTML-escaped before interpolation.
     */
    public static String buildHtmlBodyForDigest(String recipientName,
                                                String organizationName,
                                                java.util.List<String> items,
                                                String appUrl) {
        StringBuilder rows = new StringBuilder();
        for (String item : items) {
            rows.append("    <tr><td style=\"padding:10px 16px;border-bottom:1px solid #f0f0f0;")
                .append("font-size:14px;line-height:1.5;color:#333333;\">")
                .append(safeHtml(item, ""))
                .append("</td></tr>\n");
        }
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Your daily notifications</title>
                </head>
                <body style="margin:0;padding:0;background:#f4f6f9;font-family:Arial,Helvetica,sans-serif;">
                <table role="presentation" width="100%" cellspacing="0" cellpadding="0"
                       style="background:#f4f6f9;padding:40px 0;">
                    <tr>
                        <td align="center">
                            <table role="presentation" width="600" cellspacing="0" cellpadding="0"
                                   style="background:#ffffff;border-radius:10px;overflow:hidden;
                                          box-shadow:0 4px 12px rgba(0,0,0,0.08);">
                                <tr>
                                    <td align="center" style="background:#c62828;padding:28px;color:#ffffff;">
                                        <h1 style="margin:0;font-size:26px;">%s</h1>
                                        <p style="margin-top:8px;font-size:15px;color:#f5f5f5;">
                                            Your daily notifications
                                        </p>
                                    </td>
                                </tr>
                                <tr>
                                    <td style="padding:24px 40px 8px 40px;">
                                        <p style="margin:0 0 8px;font-size:15px;color:#555555;">Hi %s,</p>
                                        <p style="margin:0 0 16px;font-size:15px;line-height:1.6;color:#555555;">
                                            Here is what you missed:
                                        </p>
                                    </td>
                                </tr>
                """ + rows + """
                                <tr>
                                    <td style="padding:16px 40px 32px 40px;">
                                        <p style="margin:0 0 8px;font-size:15px;color:#555555;">
                                            <a href="%s" style="color:#c62828;">Open the app</a> to read and reply.
                                        </p>
                                        <p style="margin:0;font-size:15px;color:#555555;">Team %s</p>
                                    </td>
                                </tr>
                            </table>
                        </td>
                    </tr>
                </table>
                </body>
                </html>
                """.formatted(
                safeHtml(organizationName, "Team Sondhan"),
                safeHtml(recipientName, "there"),
                safeHtml(appUrl, "https://sondhan.app"),
                safeHtml(organizationName, "Team Sondhan"));
    }

    public static String buildHtmlBodyForExistingAccount(String recipientName, String organizationName) {
        return """
                <p>Hello %s,</p>
                <p>Someone just tried to create a %s account with your email address or phone number.
                You already have an account, so nothing was changed.</p>
                <p>If it was you, open the app and sign in. You can choose a new password there
                if you forgot the old one.</p>
                <p>If it was not you, you can ignore this email.</p>
                """.formatted(safeHtml(recipientName, "there"), safeHtml(organizationName, "Sondhan"));
    }

    public static String buildHtmlBodyForPingMsg(String recipientName, String geoLocation, String phoneNumber, String organizationName) {
            return String.format("""
            <p>Dear %s,</p>
            
            <p>We urgently need blood donors at <strong>%s</strong> to help save lives. If you are able and willing to donate, your support would mean the world to those in critical need.</p>
            
            <p><strong>📍 Location:</strong> %s</p>
            
            <p>For more details or if you wish to confirm your availability, please call us directly at <strong>%s</strong>.</p>
            
            <p>Every drop counts. Thank you for making a difference!</p>
            
            <p>Best regards,<br/>
            %s</p>
            """,
                    safeHtml(recipientName, "Donor"),
                    safeHtml(geoLocation, "our center"),
                    safeHtml(geoLocation, "our center"),
                    safeHtml(phoneNumber, "N/A"),
                    safeHtml(organizationName, "TEAM SONDHAN")
            );
    }

    private static String safeNull(String value, String defaultValue) {
            return value == null || value.trim().isEmpty() ? defaultValue : value;
    }

    private static String safeHtml(String value, String defaultValue) {
        return escapeHtml(safeNull(value, defaultValue));
    }

    /**
     * Escapes values interpolated into HTML email bodies so user-controlled
     * names or locations cannot inject markup/phishing links into the message.
     */
    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    public static String buildHtmlBodyForOtpMsg(String recipientName,
                                       String organizationName,
                                       String otp) {

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Email Verification</title>
                </head>

                <body style="margin:0;padding:0;background:#f4f6f9;font-family:Arial,Helvetica,sans-serif;">

                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0"
                       style="background:#f4f6f9;padding:40px 0;">
                    <tr>
                        <td align="center">

                            <table role="presentation" width="600" cellspacing="0" cellpadding="0"
                                   style="background:#ffffff;border-radius:10px;overflow:hidden;
                                          box-shadow:0 4px 12px rgba(0,0,0,0.08);">

                                <!-- Header -->
                                <tr>
                                    <td align="center"
                                        style="background:#c62828;padding:28px;color:#ffffff;">
                                        <h1 style="margin:0;font-size:28px;">
                                            %s
                                        </h1>

                                        <p style="margin-top:8px;font-size:15px;color:#f5f5f5;">
                                            Account Verification
                                        </p>
                                    </td>
                                </tr>

                                <!-- Content -->
                                <tr>
                                    <td style="padding:40px;">

                                        <p style="margin:0;font-size:18px;color:#333333;">
                                            Hello <strong>%s</strong>,
                                        </p>

                                        <p style="margin-top:20px;font-size:16px;
                                                  line-height:1.7;color:#555555;">
                                            Thank you for registering with
                                            <strong>%s</strong>.
                                        </p>

                                        <p style="font-size:16px;
                                                  line-height:1.7;color:#555555;">
                                            To verify your email address, please use the
                                            following verification code:
                                        </p>

                                        <div style="margin:35px 0;text-align:center;">

                                            <span style="
                                                    display:inline-block;
                                                    background:#f8f8f8;
                                                    border:2px dashed #c62828;
                                                    color:#c62828;
                                                    font-size:34px;
                                                    font-weight:bold;
                                                    letter-spacing:10px;
                                                    padding:18px 40px;
                                                    border-radius:8px;">
                                                %s
                                            </span>

                                        </div>

                                        <p style="font-size:15px;color:#555555;">
                                            This verification code will expire in
                                            <strong>5 minutes</strong>.
                                        </p>

                                        <p style="font-size:15px;color:#555555;">
                                            Never share this code with anyone.
                                            %s will never ask for your verification code.
                                        </p>

                                        <hr style="border:none;border-top:1px solid #eeeeee;margin:35px 0;">

                                        <p style="font-size:14px;color:#777777;line-height:1.6;">
                                            If you did not create an account, you can safely
                                            ignore this email. No further action is required.
                                        </p>

                                    </td>
                                </tr>

                                <!-- Footer -->
                                <tr>
                                    <td align="center"
                                        style="background:#fafafa;
                                               padding:24px;
                                               color:#888888;
                                               font-size:13px;">

                                        <strong>%s</strong><br>

                                        This is an automated email. Please do not reply.

                                    </td>
                                </tr>

                            </table>

                        </td>
                    </tr>
                </table>

                </body>
                </html>
                """.formatted(
                safeHtml(organizationName, "Team Sondhan"),
                safeHtml(recipientName, "Donor"),
                safeHtml(organizationName, "Team Sondhan"),
                safeHtml(otp, ""),
                safeHtml(organizationName, "Team Sondhan"),
                safeHtml(organizationName, "Team Sondhan")
        );
    }

    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "*****";
        }
        int atIndex = email.indexOf('@');
        if (atIndex <= 0) {
            return email.length() <= 5
                    ? "*****"
                    : email.substring(0, 5) + "*".repeat(email.length() - 5);
        }
        String localPart = email.substring(0, atIndex);
        String domain = email.substring(atIndex);
        if (localPart.length() <= 5) {
            return "*****" + domain;
        }
        return localPart.substring(0, 5)
                + "*".repeat(localPart.length() - 5)
                + domain;
    }




}
