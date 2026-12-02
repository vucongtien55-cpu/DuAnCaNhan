package com.novamart.repository;

import com.novamart.entity.PasswordResetCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PasswordResetCodeRepository extends JpaRepository<PasswordResetCode, Long> {

    // Khóa dòng để các lần nhập mã đồng thời không vượt được giới hạn số lần sai
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM PasswordResetCode c WHERE c.user.id = :userId")
    Optional<PasswordResetCode> findByUserIdWithLock(@Param("userId") Long userId);
}
