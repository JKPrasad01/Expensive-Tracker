package com.expensetracker.expense.repository;

import com.expensetracker.expense.entity.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.expensetracker.expense.entity.Category;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @Query("SELECT e FROM Expense e JOIN FETCH e.category JOIN FETCH e.user ORDER BY e.expenseDate DESC, e.createdAt DESC")
    List<Expense> findAllWithDetails();

    @Query("SELECT e FROM Expense e JOIN FETCH e.category JOIN FETCH e.user WHERE e.user.id = :userId ORDER BY e.expenseDate DESC, e.createdAt DESC")
    List<Expense> findAllByUserIdWithDetails(@Param("userId") Long userId);

    @Query("SELECT e FROM Expense e JOIN FETCH e.category JOIN FETCH e.user WHERE e.id = :id")
    Optional<Expense> findByIdWithDetails(@Param("id") Long id);

    boolean existsByCategoryId(Integer categoryId);

    @Modifying
    @Query("UPDATE Expense e SET e.category = :target WHERE e.category.id = :sourceId")
    int reassignCategory(@Param("sourceId") Integer sourceId, @Param("target") Category target);
}
