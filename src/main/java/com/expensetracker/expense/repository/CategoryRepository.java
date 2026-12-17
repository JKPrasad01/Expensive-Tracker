package com.expensetracker.expense.repository;

import com.expensetracker.expense.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Integer> {

    @Query("SELECT c FROM Category c JOIN FETCH c.user ORDER BY c.name ASC")
    List<Category> findAllWithUser();

    @Query("SELECT c FROM Category c JOIN FETCH c.user WHERE c.user.id = :userId ORDER BY c.name ASC")
    List<Category> findAllByUserIdWithUser(@Param("userId") Long userId);

    @Query("SELECT c FROM Category c JOIN FETCH c.user WHERE c.id = :id")
    Optional<Category> findByIdWithUser(@Param("id") Integer id);

    boolean existsByUserIdAndNameIgnoreCase(Long userId, String name);

    boolean existsByUserIdAndNameIgnoreCaseAndIdNot(Long userId, String name, Integer id);
}
