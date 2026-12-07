package com.checkout.payment.gateway.integration;

import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static org.springframework.http.RequestEntity.get;
import static org.springframework.http.RequestEntity.post;

import com.checkout.payment.gateway.domain.IdempotencyKey;
import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.dto.PaymentRequest;
import com.checkout.payment.gateway.repository.IdempotencyRecord;
import com.checkout.payment.gateway.repository.IdempotencyRecord.RequestSnapshot;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = RANDOM_PORT, properties = {
    "server.address=127.0.0.1", "bank.read-timeout=2s"
})
@DirtiesContext
@Execution(ExecutionMode.SAME_THREAD)
class PaymentGatewayControllerTest {

  private static MountebankSimulator bank;

  @Autowired
  private TestRestTemplate http;

  @Autowired
  private ObjectMapper objectMapper;

  @Autowired
  private PaymentsRepository paymentsRepository;

  @DynamicPropertySource
  static void configureBank(DynamicPropertyRegistry registry) throws Exception {
    bank = MountebankSimulator.start();
    registry.add("bank.url", bank::url);
  }

  @BeforeEach
  void clearBankRequests() throws Exception {
    bank.clearRequests();
  }

  @AfterAll
  static void stopBank() throws Exception {
    if (bank != null) {
      bank.close();
    }
  }

  private String readPaymentPayload(String fileName) throws IOException {
    return new ClassPathResource("payment-requests/" + fileName)
        .getContentAsString(StandardCharsets.UTF_8)
        .lines()
        .dropWhile(line -> line.isBlank() || line.stripLeading().startsWith("//"))
        .collect(joining("\n"));
  }

  private IdempotencyRecord registerPayment(String key, String requestPayload) throws IOException {
    PaymentRequest request = objectMapper.readValue(requestPayload, PaymentRequest.class);
    RequestSnapshot snapshot = RequestSnapshot.from(request.getCardNumber(),
        request.getExpiryMonth(), request.getExpiryYear(), request.getCurrency(), request.getAmount());
    return paymentsRepository.getOrCreate(new IdempotencyKey("merchant", key), snapshot);
  }

  @Test
  void whenPaymentIsPostedThenPaymentResponseIsReturned() throws Exception {
    String requestPayload = readPaymentPayload("authorized.jsonc");

    ResponseEntity<String> response = http.exchange(post("/payment")
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.OK, response.getStatusCode());
    JsonNode body = objectMapper.readTree(response.getBody());
    assertFalse(body.path("id").asText("").isBlank(), "Expected a payment ID");
    assertEquals("Authorized", body.path("status").textValue());
    assertEquals("4321", body.path("cardNumberLastFour").textValue());
    assertEquals(12, body.path("expiryMonth").intValue());
    assertEquals(2099, body.path("expiryYear").intValue());
    assertEquals("USD", body.path("currency").textValue());
    assertEquals(1050L, body.path("amount").longValue());
    assertFalse(body.has("cvv"), "Response must omit the CVV");

    JsonNode bankRequests = bank.requests();
    assertEquals(1, bankRequests.size());
    JsonNode bankRequest = bankRequests.get(0);
    assertEquals("POST", bankRequest.path("method").textValue());
    assertEquals("/payments", bankRequest.path("path").textValue());
    JsonNode bankPayload = objectMapper.readTree(bankRequest.path("body").textValue());
    assertEquals("4111111111114321", bankPayload.path("card_number").textValue());
    assertEquals("12/2099", bankPayload.path("expiry_date").textValue());
    assertEquals("USD", bankPayload.path("currency").textValue());
    assertEquals(1050L, bankPayload.path("amount").longValue());
    assertEquals("123", bankPayload.path("cvv").textValue());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   "})
  void blankIdempotencyKeyIsRejectedBeforeCallingBank(String idempotencyKey) throws Exception {
    ResponseEntity<String> response = http.exchange(post("/payment")
        .header("Idempotency-Key", idempotencyKey)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(readPaymentPayload("authorized.jsonc")), String.class);

    assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    assertEquals(0, bank.requests().size());
  }

  @Test
  void repeatedPaymentReturnsSameResponseAndDifferentRequestConflicts() throws Exception {
    String key = UUID.randomUUID().toString();
    String requestPayload = readPaymentPayload("authorized.jsonc");

    ResponseEntity<String> firstResponse = http.exchange(post("/payment")
        .header("Idempotency-Key", key)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.OK, firstResponse.getStatusCode());

    ResponseEntity<String> repeatedResponse = http.exchange(post("/payment")
        .header("Idempotency-Key", key)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.OK, repeatedResponse.getStatusCode());
    assertEquals(firstResponse.getBody(), repeatedResponse.getBody());

    String changedRequestPayload = readPaymentPayload("idempotency-changed-amount.jsonc");

    ResponseEntity<String> conflictResponse = http.exchange(post("/payment")
        .header("Idempotency-Key", key)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(changedRequestPayload), String.class);

    assertEquals(HttpStatus.CONFLICT, conflictResponse.getStatusCode());
    assertEquals(1, bank.requests().size());
  }

  @Test
  void onlyMatchingRequestCanClaimRegisteredPayment() throws Exception {
    String key = UUID.randomUUID().toString();
    String requestPayload = readPaymentPayload("authorized.jsonc");
    registerPayment(key, requestPayload);

    var changedRequest = http.exchange(post("/payment")
        .header("Idempotency-Key", key)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(readPaymentPayload("idempotency-changed-amount.jsonc")), String.class);

    assertEquals(HttpStatus.CONFLICT, changedRequest.getStatusCode());
    assertEquals(0, bank.requests().size());

    var retry = http.exchange(post("/payment")
        .header("Idempotency-Key", key)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.OK, retry.getStatusCode());
    assertEquals("Authorized", objectMapper.readTree(retry.getBody()).path("status").textValue());
    assertEquals(1, bank.requests().size());
  }

  @Test
  void paymentAlreadyProcessingReturnsConflict() throws Exception {
    String key = UUID.randomUUID().toString();
    String requestPayload = readPaymentPayload("authorized.jsonc");
    assertTrue(registerPayment(key, requestPayload).tryStart());

    ResponseEntity<String> response = http.exchange(post("/payment")
        .header("Idempotency-Key", key)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    assertEquals(0, bank.requests().size());
  }

  @Test
  void declinedPaymentWithAmountAboveIntRangeIsStoredAndCanBeRetrieved() throws Exception {
    String requestPayload = readPaymentPayload("declined-large-amount.jsonc");

    ResponseEntity<String> postResponse = http.exchange(post("/payment")
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.OK, postResponse.getStatusCode());
    JsonNode postBody = objectMapper.readTree(postResponse.getBody());
    String paymentId = postBody.path("id").asText("");
    assertFalse(paymentId.isBlank(), "Expected a payment ID");
    assertEquals("Declined", postBody.path("status").textValue());
    assertEquals("4322", postBody.path("cardNumberLastFour").textValue());
    assertEquals(12, postBody.path("expiryMonth").intValue());
    assertEquals(2099, postBody.path("expiryYear").intValue());
    assertEquals("USD", postBody.path("currency").textValue());
    assertEquals(3_000_000_000L, postBody.path("amount").longValue());
    assertFalse(postBody.has("cvv"), "Response must omit the CVV");

    ResponseEntity<String> getResponse = http.exchange(get("/payment/{id}", paymentId)
        .header("Merchant-Id", "merchant")
        .build(), String.class);

    assertEquals(HttpStatus.OK, getResponse.getStatusCode());
    JsonNode getBody = objectMapper.readTree(getResponse.getBody());
    assertEquals(paymentId, getBody.path("id").textValue());
    assertEquals("Declined", getBody.path("status").textValue());
    assertEquals("4322", getBody.path("cardNumberLastFour").textValue());
    assertEquals(12, getBody.path("expiryMonth").intValue());
    assertEquals(2099, getBody.path("expiryYear").intValue());
    assertEquals("USD", getBody.path("currency").textValue());
    assertEquals(3_000_000_000L, getBody.path("amount").longValue());
    assertFalse(getBody.has("cvv"), "Response must omit the CVV");

    ResponseEntity<String> otherMerchantResponse = http.exchange(get("/payment/{id}", paymentId)
        .header("Merchant-Id", "other-merchant")
        .build(), String.class);

    assertEquals(HttpStatus.NOT_FOUND, otherMerchantResponse.getStatusCode());
    JsonNode otherMerchantBody = objectMapper.readTree(otherMerchantResponse.getBody());
    assertEquals("Page not found", otherMerchantBody.path("message").textValue());
    assertEquals(1, bank.requests().size());
  }

  @Test
  void bankFailureReturnsBadGatewayAndRetryDoesNotCallBankAgain() throws Exception {
    String requestPayload = readPaymentPayload("bank-unavailable.jsonc");
    String key = UUID.randomUUID().toString();

    ResponseEntity<String> response = http.exchange(post("/payment")
        .header("Idempotency-Key", key)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());

    ResponseEntity<String> retry = http.exchange(post("/payment")
        .header("Idempotency-Key", key)
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.CONFLICT, retry.getStatusCode());
    assertEquals(1, bank.requests().size());
  }

  @Test
  void bankReadTimeoutKeepsThePaymentInProcessing() throws Exception {
    var request = post("/payment")
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(readPaymentPayload("authorized.jsonc"));

    bank.stubDelayedApproval(Duration.ofSeconds(4));
    try {
      assertEquals(HttpStatus.BAD_GATEWAY, http.exchange(request, String.class).getStatusCode());
      assertEquals(HttpStatus.CONFLICT, http.exchange(request, String.class).getStatusCode());
      assertEquals(1, bank.requests().size());
    } finally {
      bank.removeDelayedApproval();
    }
  }

  @Test
  void paymentWithoutAmountIsRejectedBeforeCallingBank() throws Exception {
    String requestPayload = readPaymentPayload("missing-amount.jsonc");

    ResponseEntity<String> response = http.exchange(post("/payment")
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    assertEquals("Invalid payment details", objectMapper.readTree(response.getBody())
        .path("message").asText());
    assertEquals(0, bank.requests().size());
  }

  @Test
  void paymentWithFractionalAmountIsRejectedBeforeCallingBank() throws Exception {
    String requestPayload = readPaymentPayload("fractional-amount.jsonc");

    ResponseEntity<String> response = http.exchange(post("/payment")
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    assertEquals(0, bank.requests().size());
  }

  @Test
  void paymentWithFractionalExpiryMonthIsRejectedBeforeCallingBank() throws Exception {
    String requestPayload = readPaymentPayload("fractional-expiry-month.jsonc");

    ResponseEntity<String> response = http.exchange(post("/payment")
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .header("Merchant-Id", "merchant")
        .contentType(MediaType.APPLICATION_JSON)
        .body(requestPayload), String.class);

    assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    assertEquals(0, bank.requests().size());
  }

  @Test
  void whenPaymentWithIdExistThenCorrectPaymentIsReturned() throws Exception {
    Payment payment = new Payment(UUID.randomUUID(), PaymentStatus.AUTHORIZED, "4321", 12, 2024,
        "USD", 10L);

    paymentsRepository.add("merchant", payment);

    ResponseEntity<String> response = http.exchange(get("/payment/{id}", payment.id())
        .header("Merchant-Id", "merchant")
        .build(), String.class);

    assertEquals(HttpStatus.OK, response.getStatusCode());
    JsonNode body = objectMapper.readTree(response.getBody());
    assertEquals(payment.id().toString(), body.path("id").textValue());
    assertEquals("Authorized", body.path("status").textValue());
    assertEquals("4321", body.path("cardNumberLastFour").textValue());
    assertEquals(12, body.path("expiryMonth").intValue());
    assertEquals(2024, body.path("expiryYear").intValue());
    assertEquals("USD", body.path("currency").textValue());
    assertEquals(10L, body.path("amount").longValue());
  }

  @Test
  void whenPaymentWithIdDoesNotExistThen404IsReturned() throws Exception {
    UUID paymentId = UUID.randomUUID();

    ResponseEntity<String> response = http.exchange(get("/payment/{id}", paymentId)
        .header("Merchant-Id", "merchant")
        .build(), String.class);

    assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    JsonNode body = objectMapper.readTree(response.getBody());
    assertEquals("Page not found", body.path("message").textValue());
  }

  @Test
  void getPaymentRequiresNonBlankMerchantId() throws Exception {
    UUID paymentId = UUID.randomUUID();

    ResponseEntity<String> missingHeaderResponse = http.exchange(get("/payment/{id}", paymentId)
        .build(), String.class);

    assertEquals(HttpStatus.BAD_REQUEST, missingHeaderResponse.getStatusCode());

    ResponseEntity<String> blankHeaderResponse = http.exchange(get("/payment/{id}", paymentId)
        .header("Merchant-Id", "   ")
        .build(), String.class);

    assertEquals(HttpStatus.BAD_REQUEST, blankHeaderResponse.getStatusCode());
  }
}
