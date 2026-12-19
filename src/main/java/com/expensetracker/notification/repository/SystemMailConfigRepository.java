package com.expensetracker.notification.repository;

import com.expensetracker.notification.entity.SystemMailConfig;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemMailConfigRepository extends JpaRepository<SystemMailConfig, Long> {
}
