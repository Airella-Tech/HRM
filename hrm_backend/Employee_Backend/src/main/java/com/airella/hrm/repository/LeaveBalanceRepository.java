package com.airella.hrm.repository;

import com.airella.hrm.model.LeaveBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, Long> {
    Optional<LeaveBalance> findByUserIdAndLeaveTypeIdAndYear(Long userId, Long leaveTypeId, Integer year);
    List<LeaveBalance> findByUserIdAndYear(Long userId, Integer year);

    /** Every row for the key, oldest first. Used so that duplicate rows can never break a lookup. */
    List<LeaveBalance> findAllByUserIdAndLeaveTypeIdAndYearOrderByIdAsc(Long userId, Long leaveTypeId, Integer year);
}
