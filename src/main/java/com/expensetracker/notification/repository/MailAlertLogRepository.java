package com.expensetracker.notification.repository;

import com.expensetracker.notification.entity.MailAlertLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MailAlertLogRepository extends JpaRepository<MailAlertLog, Long> {
    List<MailAlertLog> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);
}
