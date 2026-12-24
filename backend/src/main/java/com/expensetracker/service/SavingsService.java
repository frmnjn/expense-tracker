package com.expensetracker.service;

import com.expensetracker.data.SavingsData;
import com.expensetracker.data.SavingsRepository;
import com.expensetracker.data.SavingsTransactionData;
import com.expensetracker.model.SavingsListResponse;
import com.expensetracker.model.SavingsRequest;
import com.expensetracker.model.SavingsTransactionRequest;
import com.expensetracker.model.SavingsTransactionsResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;

@Service
public class SavingsService {

    public static final String DEPOSIT = "DEPOSIT";
    public static final String WITHDRAW = "WITHDRAW";
    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private final SavingsRepository savingsRepository;
    private final PeriodService periodService;

    public SavingsService(SavingsRepository savingsRepository, PeriodService periodService) {
        this.savingsRepository = savingsRepository;
        this.periodService = periodService;
    }

    public SavingsListResponse getSavings() {
        return new SavingsListResponse(savingsRepository.findActive());
    }

    @Transactional
    public void createSavings(SavingsRequest request) {
        String name = requireName(request.name());
        long balance = request.balance() == null ? 0 : request.balance();
        if (balance < 0) {
            throw new ValidationException("Balance must be greater than or equal to 0");
        }
        Long target = normalizeTarget(request.target());
        long id;
        try {
            id = savingsRepository.create(name, balance, target);
        } catch (IllegalStateException e) {
            throw new ConflictException("Savings already exists");
        }
        if (balance > 0) {
            LocalDateTime now = LocalDateTime.now();
            recordTransaction(id, now, DEPOSIT, balance, "Saldo awal");
        }
    }

    @Transactional
    public void updateSavings(long id, SavingsRequest request) {
        SavingsData existing = savingsRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Savings not found"));
        String name = requireName(request.name());
        Long target = normalizeTarget(request.target());
        try {
            if (!savingsRepository.updateName(id, name)) {
                throw new NotFoundException("Savings not found");
            }
        } catch (IllegalStateException e) {
            throw new ConflictException("Savings already exists");
        }
        savingsRepository.updateTarget(id, target);
        if (request.balance() != null) {
            long newBalance = request.balance();
            if (newBalance < 0) {
                throw new ValidationException("Balance must be greater than or equal to 0");
            }
            long delta = newBalance - existing.balance();
            if (delta > 0) {
                savingsRepository.increaseBalance(id, delta);
                recordTransaction(id, LocalDateTime.now(), DEPOSIT, delta, "Penyesuaian saldo");
            } else if (delta < 0) {
                long amount = -delta;
                if (!savingsRepository.decreaseBalance(id, amount)) {
                    throw new ConflictException("Insufficient savings balance");
                }
                recordTransaction(id, LocalDateTime.now(), WITHDRAW, amount, "Penyesuaian saldo");
            }
        }
    }

    @Transactional
    public void deleteSavings(long id) {
        if (!savingsRepository.softDelete(id)) {
            throw new NotFoundException("Savings not found");
        }
    }

    public SavingsTransactionsResponse getTransactions(long id, String period) {
        requireActiveSavings(id);
        return new SavingsTransactionsResponse(savingsRepository.findTransactionsBySavingsId(id, period));
    }

    @Transactional
    public void createTransaction(long savingsId, SavingsTransactionRequest request) {
        SavingsData savings = requireActiveSavings(savingsId);
        String type = requireType(request.type());
        long amount = requireAmount(request.amount());
        String description = requireDescription(request.description());
        LocalDateTime dateTime = parseDateTime(request.dateTime());

        if (WITHDRAW.equals(type)) {
            if (!savingsRepository.decreaseBalance(savingsId, amount)) {
                throw new ConflictException("Insufficient savings balance");
            }
        } else {
            savingsRepository.increaseBalance(savingsId, amount);
        }
        recordTransaction(savingsId, dateTime, type, amount, description);
    }

    @Transactional
    public void deleteTransaction(long savingsId, String transactionId) {
        requireActiveSavings(savingsId);
        SavingsTransactionData transaction = savingsRepository.findTransactionById(transactionId)
                .filter(found -> found.savingsId() == savingsId)
                .orElseThrow(() -> new NotFoundException("Savings transaction not found"));
        String transactionPeriod = periodService.forDate(transaction.dateTime().toLocalDate());
        if (!transactionPeriod.equals(periodService.currentPeriod())) {
            throw new ConflictException("Savings transaction can only be deleted in the current period");
        }
        if (DEPOSIT.equals(transaction.type())) {
            if (!savingsRepository.decreaseBalance(savingsId, transaction.amount())) {
                throw new ConflictException("Insufficient savings balance");
            }
        } else {
            savingsRepository.increaseBalance(savingsId, transaction.amount());
        }
        savingsRepository.softDeleteTransaction(transactionId, LocalDateTime.now());
    }

    private void recordTransaction(long savingsId, LocalDateTime dateTime, String type, long amount,
                                   String description) {
        LocalDate date = dateTime.toLocalDate();
        savingsRepository.insertTransaction(
                UUID.randomUUID().toString(),
                savingsId,
                dateTime,
                periodService.forDate(date),
                periodService.periodStart(date),
                type,
                amount,
                description);
    }

    private SavingsData requireActiveSavings(long id) {
        return savingsRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Savings not found"));
    }

    private static String requireName(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("Name is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("Name must be at most " + MAX_NAME_LENGTH + " characters");
        }
        return trimmed;
    }

    private static String requireType(String value) {
        if (!DEPOSIT.equals(value) && !WITHDRAW.equals(value)) {
            throw new ValidationException("Type must be DEPOSIT or WITHDRAW");
        }
        return value;
    }

    private static Long normalizeTarget(Long target) {
        if (target == null) {
            return null;
        }
        if (target < 0) {
            throw new ValidationException("Target must be greater than or equal to 0");
        }
        return target == 0 ? null : target;
    }

    private static long requireAmount(Long amount) {
        if (amount == null) {
            throw new ValidationException("Amount is required");
        }
        if (amount <= 0) {
            throw new ValidationException("Amount must be greater than 0");
        }
        return amount;
    }

    private static String requireDescription(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_DESCRIPTION_LENGTH) {
            throw new ValidationException("Description must be at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        return trimmed;
    }

    private static LocalDateTime parseDateTime(String value) {
        if (value == null || value.isBlank()) {
            return LocalDateTime.now();
        }
        try {
            return PeriodSheetName.parseLenient(value);
        } catch (DateTimeParseException e) {
            throw new ValidationException("DateTime must be in yyyy-MM-dd HH:mm format");
        }
    }
}
