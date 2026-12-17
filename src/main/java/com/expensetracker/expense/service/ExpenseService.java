package com.expensetracker.expense.service;

import com.expensetracker.expense.dto.ExpenseCreateRequest;
import com.expensetracker.expense.dto.ExpenseResponse;
import com.expensetracker.expense.dto.ExpenseSummaryResponse;

import java.util.List;

public interface ExpenseService {
    ExpenseResponse create(ExpenseCreateRequest request);
    ExpenseResponse update(Long id, ExpenseCreateRequest request);
    void delete(Long id);
    ExpenseResponse getById(Long id);
    List<ExpenseResponse> getAll();
    List<ExpenseResponse> getMyExpenses();
    ExpenseSummaryResponse getSummary(String scope);
}
