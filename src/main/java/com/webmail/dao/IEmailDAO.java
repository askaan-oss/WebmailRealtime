package com.webmail.dao;

import com.webmail.model.Email;
import java.util.List;

public interface IEmailDAO {
    int saveEmail(int senderId, int recipientId, String subject, String body);
    List<Email> getEmailsByType(int userId, String type);
    boolean updateEmailStatus(int emailId, int userId, String action);
}
