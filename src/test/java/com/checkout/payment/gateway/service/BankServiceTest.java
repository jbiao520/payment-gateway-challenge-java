package com.checkout.payment.gateway.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.bank.BankProcessor;
import com.checkout.payment.gateway.dto.BankRequest;
import com.checkout.payment.gateway.dto.PaymentRequest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BankServiceTest {

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void sendsTwoDigitExpiryMonthAndReturnsBankDecision(boolean authorized) {
    BankProcessor processor = mock(BankProcessor.class);
    BankService service = new BankService(processor);
    PaymentRequest request = new PaymentRequest();
    request.setCardNumber("4111111111114321");
    request.setExpiryMonth(2);
    request.setExpiryYear(2099);
    request.setCurrency("EUR");
    request.setAmount(3_000_000_000L);
    request.setCvv("0123");
    BankRequest expected = new BankRequest("4111111111114321", "02/2099", "EUR",
        3_000_000_000L, "0123");
    when(processor.authorizePayment(expected)).thenReturn(authorized);

    assertEquals(authorized, service.authorizePayment(request));

    verify(processor).authorizePayment(expected);
  }
}
