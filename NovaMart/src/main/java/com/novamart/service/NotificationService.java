package com.novamart.service;

import com.novamart.entity.Notification;
import com.novamart.entity.User;
import com.novamart.repository.NotificationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Thông báo trong ứng dụng. Ghi cùng transaction với sự kiện sinh ra nó.
 */
@Service
public class NotificationService {

    @Autowired
    private NotificationRepository notificationRepository;

    public void notify(User user, String message, String link) {
        String text = message.length() > 500 ? message.substring(0, 500) : message;
        notificationRepository.save(Notification.builder().user(user).message(text).link(link).read(false).build());
    }
}
