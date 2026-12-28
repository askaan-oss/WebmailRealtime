package com.webmail.model;

import java.sql.Timestamp;

public class EmailAttachment {
    private int id;
    private int emailId;
    private String fileName;
    private transient String storedName;
    private String contentType;
    private long fileSize;
    private boolean isImage;
    private Timestamp createdAt;

    public EmailAttachment() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getEmailId() { return emailId; }
    public void setEmailId(int emailId) { this.emailId = emailId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getStoredName() { return storedName; }
    public void setStoredName(String storedName) { this.storedName = storedName; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }
    public boolean isImage() { return isImage; }
    public void setImage(boolean image) { isImage = image; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
