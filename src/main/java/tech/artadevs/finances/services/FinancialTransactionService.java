
package tech.artadevs.finances.services;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import tech.artadevs.finances.exception.ResourceConflictException;
import tech.artadevs.finances.repositories.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import tech.artadevs.finances.dtos.FinancialTransactionRequestDto;
import tech.artadevs.finances.dtos.FinancialTransactionResponseDto;
import tech.artadevs.finances.exception.ResourceNotFoundException;
import tech.artadevs.finances.models.FinancialTransaction;
import tech.artadevs.finances.models.User;
import tech.artadevs.finances.repositories.FinancialTransactionRepository;

@Service
public class FinancialTransactionService {
    private static final Logger logger = LoggerFactory.getLogger(FinancialTransactionService.class);

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private FinancialTransactionRepository financialTransactionRepository;

    @Autowired
    private UserRepository userRepository;

    @Value("${limits.transactions-per-account}")
    private int maxTransactions;

    @Transactional
    public FinancialTransactionResponseDto create(FinancialTransactionRequestDto financialTransactionRequest) {
        User currentUser = authenticationService.getCurrentUser();

        // One at a time for each account, or many at once would all pass the check
        userRepository.findByIdAndLock(currentUser.getId());
        if (financialTransactionRepository.countByUser(currentUser) >= maxTransactions)
            throw new ResourceConflictException("You reached the limit of " + maxTransactions + " transactions.");

        FinancialTransaction newFinancialTransaction = new FinancialTransaction()
                .setValue(financialTransactionRequest.getValue())
                .setDescription(describe(financialTransactionRequest))
                .setUser(currentUser);

        newFinancialTransaction = financialTransactionRepository.save(newFinancialTransaction);
        logger.info("Financial transaction {} created by user {}", newFinancialTransaction.getId(), currentUser.getId());
        return newFinancialTransaction.toFinancialTransactionResponseDto();
    }

    public void update(Long id, FinancialTransactionRequestDto financialTransactionRequest) {
        User currentUser = authenticationService.getCurrentUser();

        Optional<FinancialTransaction> optFinancialTransaction = financialTransactionRepository.findByIdAndUser(
                id,
                currentUser);
        if (optFinancialTransaction.isEmpty()) {
            throw new ResourceNotFoundException("Financial Transaction");
        }
        FinancialTransaction financialTransaction = optFinancialTransaction.get()
                .setValue(financialTransactionRequest.getValue())
                .setDescription(describe(financialTransactionRequest));

        financialTransactionRepository.save(financialTransaction);
        logger.info("Financial transaction {} updated by user {}", id, currentUser.getId());
    }

    public List<FinancialTransactionResponseDto> listAllForCurrentUser() {
        User currentUser = authenticationService.getCurrentUser();
        return financialTransactionRepository.findByUser(currentUser)
                .stream()
                .map(FinancialTransaction::toFinancialTransactionResponseDto)
                .toList();
    }

    public Double getCurrentUserTransactionsTotalValue() {
        User currentUser = authenticationService.getCurrentUser();
        Double total = financialTransactionRepository.getUserTransactionsTotalValue(currentUser);
        if (total == null)
            return 0.0;
        // The values are floating point numbers, so their sum can end in something like 0.30000000000000004
        return BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public FinancialTransactionResponseDto getOwnById(Long id) {
        User currentUser = authenticationService.getCurrentUser();
        Optional<FinancialTransaction> optFinancialTransaction = financialTransactionRepository.findByIdAndUser(
                id,
                currentUser);
        if (optFinancialTransaction.isEmpty())
            throw new ResourceNotFoundException("Financial Transaction");

        return optFinancialTransaction.get().toFinancialTransactionResponseDto();
    }

    public void deleteOwnItemById(Long id) {
        User currentUser = authenticationService.getCurrentUser();
        Optional<FinancialTransaction> optFinancialTransaction = financialTransactionRepository.findByIdAndUser(
                id,
                currentUser);
        if (optFinancialTransaction.isEmpty())
            throw new ResourceNotFoundException("Financial Transaction");

        FinancialTransaction financialTransaction = optFinancialTransaction.get();

        financialTransaction.setDeletedAt(new Date());
        financialTransactionRepository.save(financialTransaction);
    }

    /** The description is optional, but the database does not accept it empty */
    private String describe(FinancialTransactionRequestDto financialTransactionRequest) {
        return Objects.requireNonNullElse(financialTransactionRequest.getDescription(), "");
    }
}
