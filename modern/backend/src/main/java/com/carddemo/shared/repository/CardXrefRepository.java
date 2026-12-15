package com.carddemo.shared.repository;

import com.carddemo.shared.entity.CardXref;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardXrefRepository extends JpaRepository<CardXref, String> {
    List<CardXref> findByAcctId(Long acctId);
    List<CardXref> findByCustId(Long custId);
}
