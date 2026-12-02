package com.novamart.repository;

import com.novamart.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    // Tìm kiếm người dùng theo email (dùng cho đăng nhập và xác thực JWT)
    Optional<User> findByEmail(String email);

    // Kiểm tra email đã tồn tại trong hệ thống chưa (dùng khi đăng ký tài khoản)
    Boolean existsByEmail(String email);

<<<<<<< HEAD
    // Tìm kiếm người dùng theo token đặt lại mật khẩu
    Optional<User> findByPasswordResetToken(String passwordResetToken);
=======
    // Admin tìm người dùng
    org.springframework.data.domain.Page<User> findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(
            String email, String fullName, org.springframework.data.domain.Pageable pageable);

    // Kiểm tra số điện thoại đã có tài khoản nào dùng (mọi dạng viết)
    boolean existsByPhoneIn(java.util.Collection<String> phones);

    // Tìm theo các dạng viết của số điện thoại (0xxx / +84xxx) khi quên mật khẩu
    java.util.List<User> findByPhoneIn(java.util.Collection<String> phones);
>>>>>>> 02a60526ee36756cf5a9221bdf2dc09bfeac08d1
}