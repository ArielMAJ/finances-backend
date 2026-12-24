
package tech.artadevs.finances.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import tech.artadevs.finances.models.User;

public interface UserRepository extends JpaRepository<User, Long> {
	Optional<User> findByEmail(String email);

	boolean existsByEmailIgnoreCase(String email);

	/** Whoever else asks for the same account waits for the end of the transaction */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT u FROM User u WHERE u.id = :id")
	Optional<User> findByIdAndLock(Long id);

	Optional<User> findByAccountNumber(Long accountNumber);
}
