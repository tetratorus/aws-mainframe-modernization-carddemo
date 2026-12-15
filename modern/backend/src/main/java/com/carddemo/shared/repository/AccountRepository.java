package com.carddemo.shared.repository;

import com.carddemo.shared.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {
}
