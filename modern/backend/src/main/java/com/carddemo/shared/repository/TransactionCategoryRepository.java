package com.carddemo.shared.repository;

import com.carddemo.shared.entity.TransactionCategory;
import com.carddemo.shared.entity.TransactionCategoryId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionCategoryRepository
        extends JpaRepository<TransactionCategory, TransactionCategoryId> {
    List<TransactionCategory> findByIdTranTypeCd(String tranTypeCd);
}
