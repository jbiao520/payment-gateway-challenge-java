package com.checkout.payment.gateway.bank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.dto.BankRequest;
import com.checkout.payment.gateway.dto.BankResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

class RestBankProcessorTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String PAYMENTS_URL = "http://bank.test/payments";
  private static final BankRequest REQUEST =
      new BankRequest("4111111111114321", "02/2099", "USD", 1050L, "123");

  private final RestTemplate restTemplate = mock(RestTemplate.class);
  private final RestBankProcessor processor = new RestBankProcessor(restTemplate, "http://bank.test");

  @Test
  void returnsTrueWhenBankAuthorizesPayment() {
    when(restTemplate.postForObject(PAYMENTS_URL, REQUEST, BankResponse.class))
        .thenReturn(new BankResponse(true));

    assertTrue(processor.authorizePayment(REQUEST));

    verify(restTemplate).postForObject(PAYMENTS_URL, REQUEST, BankResponse.class);
  }

  @ParameterizedTest
  @EmptySource
  @ValueSource(strings = {"{}", "{\"authorized\":null}"})
  void rejectsSuccessfulResponseWithoutAnAuthorizationDecision(String responseBody)
      throws JsonProcessingException {
    BankResponse response = responseBody.isEmpty()
        ? null
        : JSON.readValue(responseBody, BankResponse.class);
    when(restTemplate.postForObject(PAYMENTS_URL, REQUEST, BankResponse.class))
        .thenReturn(response);

    var exception = assertThrows(ResponseStatusException.class,
        () -> processor.authorizePayment(REQUEST));

    assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatusCode());
    assertEquals("Invalid bank response", exception.getReason());
    verify(restTemplate).postForObject(PAYMENTS_URL, REQUEST, BankResponse.class);
  }
}
