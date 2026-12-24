package com.expensetracker.controller;

import com.expensetracker.model.ApiResponse;
import com.expensetracker.model.SavingsRequest;
import com.expensetracker.model.SavingsTransactionRequest;
import com.expensetracker.service.ConflictException;
import com.expensetracker.service.IdempotencyService;
import com.expensetracker.service.NotFoundException;
import com.expensetracker.service.SavingsService;
import com.expensetracker.service.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
public class SavingsController {

    private static final Logger LOGGER = LoggerFactory.getLogger(SavingsController.class);

    private final SavingsService savingsService;
    private final IdempotencyService idempotencyService;

    public SavingsController(SavingsService savingsService, IdempotencyService idempotencyService) {
        this.savingsService = savingsService;
        this.idempotencyService = idempotencyService;
    }

    @GetMapping("/savings")
    public ResponseEntity<ApiResponse> getSavings() {
        try {
            return ResponseEntity.ok(ApiResponse.ok(savingsService.getSavings()));
        } catch (Exception e) {
            LOGGER.error("internal error getting savings", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Internal server error"));
        }
    }

    @PostMapping("/savings")
    public ResponseEntity<ApiResponse> createSavings(@RequestBody SavingsRequest request,
                                                     @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        Optional<ApiResponse> cached = idempotencyService.begin("savings", idempotencyKey);
        if (cached.isPresent()) {
            return ResponseEntity.ok(cached.get());
        }
        try {
            savingsService.createSavings(request);
            ApiResponse response = ApiResponse.ok();
            idempotencyService.complete("savings", idempotencyKey, response);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (ConflictException e) {
            idempotencyService.abort("savings", idempotencyKey);
            LOGGER.warn("response error: status={} message={}", HttpStatus.CONFLICT.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(e.getMessage()));
        } catch (ValidationException e) {
            idempotencyService.abort("savings", idempotencyKey);
            LOGGER.warn("response error: status={} message={}", HttpStatus.BAD_REQUEST.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            idempotencyService.abort("savings", idempotencyKey);
            LOGGER.error("internal error creating savings", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Internal server error"));
        }
    }

    @PutMapping("/savings/{id}")
    public ResponseEntity<ApiResponse> updateSavings(@PathVariable long id,
                                                     @RequestBody SavingsRequest request) {
        try {
            savingsService.updateSavings(id, request);
            return ResponseEntity.ok(ApiResponse.ok());
        } catch (NotFoundException e) {
            LOGGER.warn("response error: status={} message={}", HttpStatus.NOT_FOUND.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        } catch (ConflictException e) {
            LOGGER.warn("response error: status={} message={}", HttpStatus.CONFLICT.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(e.getMessage()));
        } catch (ValidationException e) {
            LOGGER.warn("response error: status={} message={}", HttpStatus.BAD_REQUEST.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            LOGGER.error("internal error updating savings", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Internal server error"));
        }
    }

    @DeleteMapping("/savings/{id}")
    public ResponseEntity<ApiResponse> deleteSavings(@PathVariable long id) {
        try {
            savingsService.deleteSavings(id);
            return ResponseEntity.ok(ApiResponse.ok());
        } catch (NotFoundException e) {
            LOGGER.warn("response error: status={} message={}", HttpStatus.NOT_FOUND.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            LOGGER.error("internal error deleting savings", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Internal server error"));
        }
    }

    @GetMapping("/savings/{id}/transactions")
    public ResponseEntity<ApiResponse> getTransactions(@PathVariable long id,
                                                       @RequestParam(value = "period", required = false) String period) {
        try {
            return ResponseEntity.ok(ApiResponse.ok(savingsService.getTransactions(id, period)));
        } catch (NotFoundException e) {
            LOGGER.warn("response error: status={} message={}", HttpStatus.NOT_FOUND.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            LOGGER.error("internal error getting savings transactions", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Internal server error"));
        }
    }

    @PostMapping("/savings/{id}/transactions")
    public ResponseEntity<ApiResponse> createTransaction(@PathVariable long id,
                                                         @RequestBody SavingsTransactionRequest request,
                                                         @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        String scope = "savings-transactions-" + id;
        Optional<ApiResponse> cached = idempotencyService.begin(scope, idempotencyKey);
        if (cached.isPresent()) {
            return ResponseEntity.ok(cached.get());
        }
        try {
            savingsService.createTransaction(id, request);
            ApiResponse response = ApiResponse.ok();
            idempotencyService.complete(scope, idempotencyKey, response);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (NotFoundException e) {
            idempotencyService.abort(scope, idempotencyKey);
            LOGGER.warn("response error: status={} message={}", HttpStatus.NOT_FOUND.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        } catch (ConflictException e) {
            idempotencyService.abort(scope, idempotencyKey);
            LOGGER.warn("response error: status={} message={}", HttpStatus.CONFLICT.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(e.getMessage()));
        } catch (ValidationException e) {
            idempotencyService.abort(scope, idempotencyKey);
            LOGGER.warn("response error: status={} message={}", HttpStatus.BAD_REQUEST.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            idempotencyService.abort(scope, idempotencyKey);
            LOGGER.error("internal error creating savings transaction", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Internal server error"));
        }
    }

    @DeleteMapping("/savings/{id}/transactions/{transactionId}")
    public ResponseEntity<ApiResponse> deleteTransaction(@PathVariable long id,
                                                         @PathVariable String transactionId) {
        try {
            savingsService.deleteTransaction(id, transactionId);
            return ResponseEntity.ok(ApiResponse.ok());
        } catch (NotFoundException e) {
            LOGGER.warn("response error: status={} message={}", HttpStatus.NOT_FOUND.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        } catch (ConflictException e) {
            LOGGER.warn("response error: status={} message={}", HttpStatus.CONFLICT.value(), e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            LOGGER.error("internal error deleting savings transaction", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Internal server error"));
        }
    }
}
