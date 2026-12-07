package com.checkout.payment.gateway.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record BankRequest(
    @JsonProperty("card_number") String cardNumber,
    @JsonProperty("expiry_date") String expiryDate,
    String currency,
    Long amount,
    String cvv) {}
