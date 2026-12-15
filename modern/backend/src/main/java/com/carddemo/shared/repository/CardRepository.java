package com.carddemo.shared.repository;

import com.carddemo.shared.entity.Card;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardRepository extends JpaRepository<Card, String> {
    List<Card> findByAcctId(Long acctId);
}
