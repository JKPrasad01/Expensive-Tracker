package com.expensetracker.repository;

import com.expensetracker.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RoleRepository extends JpaRepository<Role, Integer> {

    boolean existsByRoleKey(String roleKey);

    Optional<Role> findByRoleKey(String roleKey);

    @Query("SELECT DISTINCT r FROM Role r LEFT JOIN FETCH r.resourceActions ra LEFT JOIN FETCH ra.resource LEFT JOIN FETCH ra.action ORDER BY r.id ASC")
    List<Role> findAllWithPermissions();

    @Query("SELECT r FROM Role r LEFT JOIN FETCH r.resourceActions ra LEFT JOIN FETCH ra.resource LEFT JOIN FETCH ra.action WHERE r.id = :id")
    Optional<Role> findByIdWithPermissions(@Param("id") Integer id);

    @Query("SELECT r.id, COUNT(u) FROM Role r LEFT JOIN r.users u GROUP BY r.id")
    List<Object[]> countUsersByRole();
}
