package com.checkout.payment.gateway.service;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.domain.IdempotencyKey;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.dto.PaymentRequest;
import com.checkout.payment.gateway.repository.IdempotencyRecord.RequestSnapshot;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class PaymentGatewayServiceTest {

  private static final IdempotencyKey KEY = new IdempotencyKey("merchant-a", "payment-key");

  private final BankService bank = mock(BankService.class);
  private final PaymentGatewayService service = new PaymentGatewayService(new PaymentsRepository(), bank);

  @Test
  void retryCanClaimRegisteredPaymentBeforeTheFirstRequestResumes() throws Exception {
    PaymentRequest firstRequest = paymentRequest();
    PaymentRequest retryRequest = paymentRequest();
    CountDownLatch firstRegistered = new CountDownLatch(1);
    CountDownLatch resumeFirstRequest = new CountDownLatch(1);
    var repository = spy(new PaymentsRepository());
    doAnswer(invocation -> {
      var record = invocation.callRealMethod();
      firstRegistered.countDown();
      assertTrue(resumeFirstRequest.await(5, SECONDS), "Timed out waiting to resume the first request");
      return record;
    }).doCallRealMethod().when(repository).getOrCreate(eq(KEY), any(RequestSnapshot.class));
    var gateway = new PaymentGatewayService(repository, bank);
    when(bank.authorizePayment(retryRequest)).thenReturn(true);

    var executor = Executors.newSingleThreadExecutor();
    try {
      var first = executor.submit(() -> gateway.processPayment(KEY, firstRequest));
      assertTrue(firstRegistered.await(5, SECONDS), "The first request did not register the payment");

      var payment = gateway.processPayment(KEY, retryRequest);
      assertEquals(PaymentStatus.AUTHORIZED, payment.status());

      resumeFirstRequest.countDown();
      assertEquals(payment, first.get(5, SECONDS));
      verify(bank).authorizePayment(any(PaymentRequest.class));
    } finally {
      resumeFirstRequest.countDown();
      executor.shutdownNow();
    }
  }

  @Test
  void concurrentSubmissionDoesNotCallBankAgainAndCanReplayOnceCompleted() throws Exception {
    PaymentRequest firstRequest = paymentRequest();
    PaymentRequest duplicate = paymentRequest();
    CountDownLatch bankEntered = new CountDownLatch(1);
    CountDownLatch releaseBank = new CountDownLatch(1);
    when(bank.authorizePayment(firstRequest)).thenAnswer(invocation -> {
      bankEntered.countDown();
      assertTrue(releaseBank.await(5, SECONDS), "Timed out waiting to release the first bank call");
      return true;
    });

    var executor = Executors.newSingleThreadExecutor();
    try {
      var first = executor.submit(() -> service.processPayment(KEY, firstRequest));
      assertTrue(bankEntered.await(5, SECONDS), "The first request did not reach the bank");

      var conflict = assertThrows(ResponseStatusException.class,
          () -> service.processPayment(KEY, duplicate));
      assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
      assertEquals("Payment is still processing", conflict.getReason());

      releaseBank.countDown();
      var payment = first.get(5, SECONDS);
      assertEquals(PaymentStatus.AUTHORIZED, payment.status());
      assertEquals(payment, service.getPaymentById(KEY.merchantId(), payment.id()));
      assertEquals(payment, service.processPayment(KEY, duplicate));
      verify(bank).authorizePayment(any(PaymentRequest.class));
    } finally {
      releaseBank.countDown();
      executor.shutdownNow();
    }
  }

  @Test
  void sameKeyCanBeUsedIndependentlyByTwoMerchants() {
    when(bank.authorizePayment(any(PaymentRequest.class))).thenReturn(true, false);
    var otherKey = new IdempotencyKey("merchant-b", KEY.key());

    var authorized = service.processPayment(KEY, paymentRequest());
    var declined = service.processPayment(otherKey, paymentRequest());

    assertNotEquals(authorized.id(), declined.id());
    assertEquals(PaymentStatus.AUTHORIZED, authorized.status());
    assertEquals(PaymentStatus.DECLINED, declined.status());
    assertEquals(authorized, service.processPayment(KEY, paymentRequest()));
    assertEquals(declined, service.processPayment(otherKey, paymentRequest()));
    verify(bank, times(2)).authorizePayment(any(PaymentRequest.class));
  }

  @ParameterizedTest
  @CsvSource({
      "5111111111114321, 2, 2099, USD, 1050",
      "4111111111114321, 3, 2099, USD, 1050",
      "4111111111114321, 2, 2100, USD, 1050",
      "4111111111114321, 2, 2099, GBP, 1050",
      "4111111111114321, 2, 2099, USD, 1051"
  })
  void changingAPaymentDetailConflictsWithoutAnotherBankCall(
      String cardNumber, int month, int year, String currency, long amount) {
    when(bank.authorizePayment(any(PaymentRequest.class))).thenReturn(true);
    service.processPayment(KEY, paymentRequest());
    PaymentRequest changed = paymentRequest(cardNumber, month, year, currency, amount);

    var conflict = assertThrows(ResponseStatusException.class,
        () -> service.processPayment(KEY, changed));

    assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
    assertEquals("Idempotency key used for a different request", conflict.getReason());
    verify(bank).authorizePayment(any(PaymentRequest.class));
  }

  private static PaymentRequest paymentRequest() {
    return paymentRequest("4111111111114321", 2, 2099, "USD", 1050L);
  }

  private static PaymentRequest paymentRequest(
      String cardNumber, int month, int year, String currency, long amount) {
    PaymentRequest request = new PaymentRequest();
    request.setCardNumber(cardNumber);
    request.setExpiryMonth(month);
    request.setExpiryYear(year);
    request.setCurrency(currency);
    request.setAmount(amount);
    request.setCvv("123");
    return request;
  }
}
