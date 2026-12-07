package com.checkout.payment.gateway.bank;

import com.checkout.payment.gateway.dto.BankRequest;
import com.checkout.payment.gateway.dto.BankResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

@Component
public class RestBankProcessor implements BankProcessor {

  private final RestTemplate restTemplate;
  private final String bankUrl;

  public RestBankProcessor(RestTemplate restTemplate,
      @Value("${bank.url:http://localhost:8080}") String bankUrl) {
    this.restTemplate = restTemplate;
    this.bankUrl = bankUrl;
  }

  @Override
  public boolean authorizePayment(BankRequest bankRequest) {
    BankResponse bankResponse;
    try {
      bankResponse = restTemplate.postForObject(bankUrl + "/payments", bankRequest,
          BankResponse.class);
    } catch (RestClientException ex) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bank request failed", ex);
    }
    if (bankResponse == null || bankResponse.authorized() == null) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid bank response");
    }
    return bankResponse.authorized();
  }

}
