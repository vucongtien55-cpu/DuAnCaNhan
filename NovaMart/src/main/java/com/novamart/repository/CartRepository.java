package com.novamart.repository;

import com.novamart.entity.Cart;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CartRepository extends JpaRepository<Cart, Long> {

    // Tìm giỏ hàng hiện tại của người dùng theo ID người dùng
    Optional<Cart> findByUserId(Long userId);

    // Khóa giỏ khi đặt hàng: hai lần bấm đặt cùng lúc phải chạy lần lượt
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT c FROM Cart c WHERE c.user.id = :userId")
    Optional<Cart> findByUserIdWithLock(@org.springframework.data.repository.query.Param("userId") Long userId);
}