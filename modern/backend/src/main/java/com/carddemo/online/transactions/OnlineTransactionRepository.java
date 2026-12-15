package com.carddemo.online.transactions;

import com.carddemo.shared.entity.Transaction;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OnlineTransactionRepository extends JpaRepository<Transaction, String> {

    List<Transaction> findAllByOrderByTranIdAsc(Pageable pageable);

    List<Transaction> findByTranIdGreaterThanEqualOrderByTranIdAsc(String tranId, Pageable pageable);

    List<Transaction> findByTranIdGreaterThanOrderByTranIdAsc(String tranId, Pageable pageable);

    List<Transaction> findByTranIdLessThanOrderByTranIdDesc(String tranId, Pageable pageable);

    Optional<Transaction> findTopByOrderByTranIdDesc();

    @Query("""
            SELECT t FROM Transaction t
            WHERE (
                (t.procTs IS NOT NULL AND LENGTH(t.procTs) >= 10
                    AND SUBSTRING(t.procTs, 1, 10) >= :startDate
                    AND SUBSTRING(t.procTs, 1, 10) <= :endDate)
                OR
                ((t.procTs IS NULL OR LENGTH(t.procTs) < 10)
                    AND t.origTs IS NOT NULL AND LENGTH(t.origTs) >= 10
                    AND SUBSTRING(t.origTs, 1, 10) >= :startDate
                    AND SUBSTRING(t.origTs, 1, 10) <= :endDate)
            )
            ORDER BY t.cardNum ASC, t.tranId ASC
            """)
    List<Transaction> findByProcDateRange(
            @Param("startDate") String startDate,
            @Param("endDate") String endDate
    );
}
