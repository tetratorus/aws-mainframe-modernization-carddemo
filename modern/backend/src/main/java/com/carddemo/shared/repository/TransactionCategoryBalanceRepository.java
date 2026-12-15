package com.carddemo.shared.repository;

import com.carddemo.shared.entity.TransactionCategoryBalance;
import com.carddemo.shared.entity.TransactionCategoryBalanceId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionCategoryBalanceRepository
        extends JpaRepository<TransactionCategoryBalance, TransactionCategoryBalanceId> {
    List<TransactionCategoryBalance> findByIdAcctId(Long acctId);
}
