package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.bank.BankProcessor;
import com.checkout.payment.gateway.dto.BankRequest;
import com.checkout.payment.gateway.dto.PaymentRequest;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
public class BankService {

  private final BankProcessor bankProcessor;

  public BankService(BankProcessor bankProcessor) {
    this.bankProcessor = bankProcessor;
  }

  public boolean authorizePayment(PaymentRequest paymentRequest) {
    String expiryDate = String.format(Locale.ROOT, "%02d/%04d", paymentRequest.getExpiryMonth(),
        paymentRequest.getExpiryYear());

    BankRequest bankRequest = new BankRequest(paymentRequest.getCardNumber(), expiryDate,
        paymentRequest.getCurrency(), paymentRequest.getAmount(), paymentRequest.getCvv());

    return bankProcessor.authorizePayment(bankRequest);
  }
}
