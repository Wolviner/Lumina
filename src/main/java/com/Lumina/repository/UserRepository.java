package com.Lumina.repository;

import com.Lumina.entity.identity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository <User, UUID> {
    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByLoginId(String loginId);
    boolean existsByLoginId(String loginId);

}
