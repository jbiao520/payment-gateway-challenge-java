package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.domain.Payment;
import java.util.Optional;
import java.util.UUID;
import lombok.Getter;

public class IdempotencyRecord {

  private enum Status {
    INITED,
    PROCESSING,
    COMPLETED
  }

  public record RequestSnapshot(String cardHash, int expiryMonth, int expiryYear,
                                String currency, Long amount) {
    public static RequestSnapshot from(String cardNumber, int expiryMonth, int expiryYear,
        String currency, Long amount) {
      return new RequestSnapshot(hashCard(cardNumber), expiryMonth, expiryYear, currency, amount);
    }
  }

  private static String hashCard(String cardNumber) {
    try {
      var digest = java.security.MessageDigest.getInstance("SHA-256");
      return java.util.HexFormat.of().formatHex(digest.digest(cardNumber.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  @Getter
  private final RequestSnapshot request;
  @Getter
  private final UUID paymentId = UUID.randomUUID();
  private Status status = Status.INITED;
  private Payment payment;

  IdempotencyRecord(RequestSnapshot request) {
    this.request = request;
  }

  public synchronized boolean tryStart() {
    if (status != Status.INITED) {
      return false;
    }
    status = Status.PROCESSING;
    return true;
  }

  synchronized void complete(Payment payment) {
    this.payment = payment;
    status = Status.COMPLETED;
  }

  public synchronized Optional<Payment> getPaymentIfCompleted() {
    return status == Status.COMPLETED ? Optional.of(payment) : Optional.empty();
  }
}
