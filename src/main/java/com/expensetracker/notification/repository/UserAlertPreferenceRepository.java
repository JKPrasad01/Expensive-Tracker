package com.expensetracker.notification.repository;

import com.expensetracker.notification.entity.UserAlertPreference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserAlertPreferenceRepository extends JpaRepository<UserAlertPreference, Long> {
    Optional<UserAlertPreference> findByUserId(Long userId);

    @Query("SELECT p FROM UserAlertPreference p JOIN FETCH p.user WHERE p.weeklyDigestEnabled = true")
    List<UserAlertPreference> findAllWithWeeklyDigestEnabled();
}
