
package tech.artadevs.finances.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import tech.artadevs.finances.models.FinancialTransaction;
import tech.artadevs.finances.models.User;

public interface FinancialTransactionRepository extends JpaRepository<FinancialTransaction, Long> {
    @Query("SELECT ft FROM FinancialTransaction ft WHERE ft.user = :user AND ft.deletedAt IS NULL ORDER BY ft.createdAt DESC")
    List<FinancialTransaction> findByUser(User user);

    @Query("SELECT ft FROM FinancialTransaction ft WHERE ft.id = :id AND ft.user = :user AND ft.deletedAt IS NULL")
    Optional<FinancialTransaction> findByIdAndUser(Long id, User user);

    /** Also the deleted ones, as they stay in the database */
    long countByUser(User user);

    @Query("SELECT SUM(ft.value) FROM FinancialTransaction ft WHERE ft.user = :user AND ft.deletedAt IS NULL")
    Double getUserTransactionsTotalValue(User user);
}
