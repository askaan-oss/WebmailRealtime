package com.webmail.model;

public class EmailNotificationDTO {
    private String type = "NEW_EMAIL";
    private int emailId;
    private String senderName;
    private String senderEmail;
    private String subject;
    private String preview;
    private String timestamp;

    public EmailNotificationDTO() {}

    public EmailNotificationDTO(int emailId, String senderName, String senderEmail, String subject, String preview, String timestamp) {
        this.emailId = emailId;
        this.senderName = senderName;
        this.senderEmail = senderEmail;
        this.subject = subject;
        this.preview = preview;
        this.timestamp = timestamp;
    }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public int getEmailId() { return emailId; }
    public void setEmailId(int emailId) { this.emailId = emailId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSenderEmail() { return senderEmail; }
    public void setSenderEmail(String senderEmail) { this.senderEmail = senderEmail; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getPreview() { return preview; }
    public void setPreview(String preview) { this.preview = preview; }
    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
}
