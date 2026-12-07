package com.checkout.payment.gateway.validation;

import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import com.checkout.payment.gateway.dto.PaymentRequest;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.time.YearMonth;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaymentRequestValidationTest {

  private static ValidatorFactory factory;

  @BeforeAll
  static void openValidatorFactory() {
    factory = Validation.buildDefaultValidatorFactory();
  }

  @AfterAll
  static void closeValidatorFactory() {
    factory.close();
  }

  @Test
  void cardIsValidInItsExpiryMonthAndRejectedInTheFollowingMonth() {
    YearMonth july = YearMonth.of(2027, 7);
    YearMonth august = july.plusMonths(1);
    var request = validRequest();
    request.setExpiryMonth(july.getMonthValue());
    request.setExpiryYear(july.getYear());

    try (var calendar = mockStatic(YearMonth.class, CALLS_REAL_METHODS)) {
      calendar.when(YearMonth::now).thenReturn(july);
      assertEquals(Set.of(), invalidFields(request));

      calendar.when(YearMonth::now).thenReturn(august);
      assertEquals(Set.of("expiryValid"), invalidFields(request));
    }
  }

  @ParameterizedTest
  @CsvSource({
      ", false",
      "4111111111111, false",
      "41111111111111, true",
      "4111111111111111111, true",
      "41111111111111111111, false",
      "411111111111432X, false"
  })
  void validatesCardNumber(String cardNumber, boolean valid) {
    var request = validRequest();
    request.setCardNumber(cardNumber);
    assertEquals(valid ? Set.of() : Set.of("cardNumber"), invalidFields(request));
  }

  @ParameterizedTest
  @CsvSource({"0, false", "1, true", "12, true", "13, false"})
  void validatesMonth(int month, boolean valid) {
    var request = validRequest();
    request.setExpiryMonth(month);
    assertEquals(valid ? Set.of() : Set.of("expiryMonth"), invalidFields(request));
  }

  @ParameterizedTest
  @CsvSource({"0, false", "2099, true", "9999, true", "10000, false"})
  void validatesYear(int year, boolean valid) {
    var request = validRequest();
    request.setExpiryYear(year);
    assertEquals(valid ? Set.of() : Set.of("expiryYear"), invalidFields(request));
  }

  @ParameterizedTest
  @CsvSource({"USD, true", "EUR, true", "GBP, true", "JPY, false", "usd, false", ", false"})
  void validatesCurrency(String currency, boolean valid) {
    var request = validRequest();
    request.setCurrency(currency);
    assertEquals(valid ? Set.of() : Set.of("currency"), invalidFields(request));
  }

  @ParameterizedTest
  @CsvSource({", false", "-1, false", "0, false", "1, true"})
  void validatesAmount(Long amount, boolean valid) {
    var request = validRequest();
    request.setAmount(amount);
    assertEquals(valid ? Set.of() : Set.of("amount"), invalidFields(request));
  }

  @ParameterizedTest
  @CsvSource({", false", "12, false", "123, true", "0123, true", "12345, false", "12X, false"})
  void validatesCvv(String cvv, boolean valid) {
    var request = validRequest();
    request.setCvv(cvv);
    assertEquals(valid ? Set.of() : Set.of("cvv"), invalidFields(request));
  }

  private static Set<String> invalidFields(PaymentRequest request) {
    return factory.getValidator().validate(request).stream()
        .map(violation -> violation.getPropertyPath().toString())
        .collect(toSet());
  }

  private static PaymentRequest validRequest() {
    var request = new PaymentRequest();
    request.setCardNumber("4111111111114321");
    request.setExpiryMonth(12);
    request.setExpiryYear(2099);
    request.setCurrency("USD");
    request.setAmount(1050L);
    request.setCvv("123");
    return request;
  }
}
