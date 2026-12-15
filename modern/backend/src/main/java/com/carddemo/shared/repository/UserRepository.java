package com.carddemo.shared.repository;

import com.carddemo.shared.entity.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByUserIdIgnoreCase(String userId);
}
