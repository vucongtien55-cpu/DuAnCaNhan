package com.novamart.repository;

import com.novamart.entity.BankAccountHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BankAccountHistoryRepository extends JpaRepository<BankAccountHistory, Long> {

    List<BankAccountHistory> findTop20ByShopIdOrderByCreatedAtDescIdDesc(Long shopId);
}
