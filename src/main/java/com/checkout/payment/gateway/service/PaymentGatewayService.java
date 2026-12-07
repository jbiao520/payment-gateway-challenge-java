package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.domain.IdempotencyKey;
import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.dto.PaymentRequest;
import com.checkout.payment.gateway.exception.EventProcessingException;
import com.checkout.payment.gateway.repository.IdempotencyRecord;
import com.checkout.payment.gateway.repository.IdempotencyRecord.RequestSnapshot;
import com.checkout.payment.gateway.repository.IdempotencyRecord.Status;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentGatewayService {

  private static final Logger LOG = LoggerFactory.getLogger(PaymentGatewayService.class);

  private final PaymentsRepository paymentsRepository;
  private final BankService bankService;

  public PaymentGatewayService(PaymentsRepository paymentsRepository, BankService bankService) {
    this.paymentsRepository = paymentsRepository;
    this.bankService = bankService;
  }

  public Payment getPaymentById(String merchantId, UUID id) {
    LOG.debug("Requesting access to to payment with ID {}", id);
    return paymentsRepository.get(merchantId, id)
        .orElseThrow(() -> new EventProcessingException("Invalid ID"));
  }

  public Payment processPayment(IdempotencyKey key, PaymentRequest paymentRequest) {
    String cardNumber = paymentRequest.getCardNumber();
    int expiryMonth = paymentRequest.getExpiryMonth();
    int expiryYear = paymentRequest.getExpiryYear();
    String currency = paymentRequest.getCurrency();
    Long amount = paymentRequest.getAmount();
    RequestSnapshot snapshot = RequestSnapshot.from(cardNumber, expiryMonth, expiryYear, currency,
        amount);
    Optional<IdempotencyRecord> existing = paymentsRepository.dedupeCheck(key, snapshot);
    if (existing.isPresent()) {
      IdempotencyRecord record = existing.get();
      if (!record.getRequest().equals(snapshot)) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key used for a different request");
      }
      if (record.getStatus() == Status.COMPLETED) {
        return record.getPayment();
      }
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment is still processing");
    }

    // A bank request failure can leave the outcome unknown, so the record stays in flight.
    boolean authorized = bankService.authorizePayment(paymentRequest);

    PaymentStatus status = authorized ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED;
    String cardNumberLastFour = cardNumber.substring(cardNumber.length() - 4);
    Payment payment = new Payment(UUID.randomUUID(), status, cardNumberLastFour, expiryMonth,
        expiryYear, currency, amount);
    paymentsRepository.complete(key, payment);
    return payment;
  }
}
