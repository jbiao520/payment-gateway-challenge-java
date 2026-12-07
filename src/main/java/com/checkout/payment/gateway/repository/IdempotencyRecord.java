package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.domain.Payment;
import lombok.Data;

@Data
public class IdempotencyRecord {

  public enum Status {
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

  private RequestSnapshot request;
  private volatile Status status;
  private Payment payment;

}
