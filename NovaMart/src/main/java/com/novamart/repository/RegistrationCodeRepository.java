package com.novamart.repository;

import com.novamart.entity.RegistrationCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RegistrationCodeRepository extends JpaRepository<RegistrationCode, Long> {

    // Khóa dòng để các lần nhập đồng thời không vượt giới hạn số lần sai
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM RegistrationCode c WHERE c.user.id = :userId")
    Optional<RegistrationCode> findByUserIdWithLock(@Param("userId") Long userId);
}
