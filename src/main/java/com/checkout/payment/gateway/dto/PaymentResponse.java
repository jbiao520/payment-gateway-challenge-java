package com.checkout.payment.gateway.dto;

import com.checkout.payment.gateway.domain.Payment;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record PaymentResponse(
    UUID id,
    @Schema(allowableValues = {"Authorized", "Declined"}) String status,
    String cardNumberLastFour,
    int expiryMonth,
    int expiryYear,
    String currency,
    Long amount) {

  public static PaymentResponse from(Payment payment) {
    String status = switch (payment.status()) {
      case AUTHORIZED -> "Authorized";
      case DECLINED -> "Declined";
    };
    return new PaymentResponse(payment.id(), status, payment.cardNumberLastFour(),
        payment.expiryMonth(), payment.expiryYear(), payment.currency(), payment.amount());
  }
}
