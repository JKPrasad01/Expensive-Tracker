package com.expensetracker.repository;

import com.expensetracker.entity.ResourceAction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ResourceActionRepository extends JpaRepository<ResourceAction, Long> {
    Optional<ResourceAction> findByResource_ResourceKeyAndAction_ActionKey(String resourceKey, String actionKey);

    @Query("SELECT ra FROM ResourceAction ra JOIN FETCH ra.resource JOIN FETCH ra.action ORDER BY ra.resource.resourceKey ASC, ra.action.actionKey ASC")
    List<ResourceAction> findAllWithDetails();

    boolean existsByResourceId(Long resourceId);

    boolean existsByActionId(Long actionId);
}
