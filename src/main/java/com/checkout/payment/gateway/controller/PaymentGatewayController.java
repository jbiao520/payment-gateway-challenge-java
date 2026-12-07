package com.checkout.payment.gateway.controller;

import com.checkout.payment.gateway.domain.IdempotencyKey;
import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.dto.PaymentRequest;
import com.checkout.payment.gateway.dto.PaymentResponse;
import com.checkout.payment.gateway.service.PaymentGatewayService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController("api")
public class PaymentGatewayController {

  private final PaymentGatewayService paymentGatewayService;

  public PaymentGatewayController(PaymentGatewayService paymentGatewayService) {
    this.paymentGatewayService = paymentGatewayService;
  }

  @PostMapping("/payment")
  public ResponseEntity<PaymentResponse> postPaymentRequest(
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @RequestHeader("Merchant-Id") String merchantId,
      @Valid @RequestBody PaymentRequest paymentRequest) {
    validateMerchantId(merchantId);
    if (idempotencyKey.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must not be blank");
    }
    IdempotencyKey key = new IdempotencyKey(merchantId, idempotencyKey);
    Payment payment = paymentGatewayService.processPayment(key, paymentRequest);
    return ResponseEntity.ok(PaymentResponse.from(payment));
  }

  @GetMapping("/payment/{id}")
  public ResponseEntity<PaymentResponse> getPaymentById(
      @PathVariable UUID id, @RequestHeader("Merchant-Id") String merchantId) {
    validateMerchantId(merchantId);
    Payment payment = paymentGatewayService.getPaymentById(merchantId, id);
    return ResponseEntity.ok(PaymentResponse.from(payment));
  }

  private static void validateMerchantId(String merchantId) {
    if (merchantId.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Merchant-Id must not be blank");
    }
  }
}
