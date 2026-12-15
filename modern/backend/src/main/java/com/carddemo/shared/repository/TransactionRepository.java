package com.carddemo.shared.repository;

import com.carddemo.shared.entity.Transaction;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, String> {
    List<Transaction> findByCardNum(String cardNum);
    List<Transaction> findByCardNumIn(Collection<String> cardNums);
    List<Transaction> findByCardNumOrderByOrigTsDesc(String cardNum);
}
