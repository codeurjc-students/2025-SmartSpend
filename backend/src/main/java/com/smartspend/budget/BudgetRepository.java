package com.smartspend.budget;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetRepository extends JpaRepository<Budget, Long> {

    List<Budget> findByUser_UserId(Long userId);

    boolean existsByUser_UserIdAndCategoryIsNull(Long userId);

    Optional<Budget> findByIdAndUser_UserId(Long id, Long userId);

    boolean existsByUser_UserIdAndCategory_Id(Long userId, Long categoryId);

    void deleteByUser_UserId(Long userId);
}
