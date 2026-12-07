package com.checkout.payment.gateway.domain;

public record IdempotencyKey(String merchantId, String key) {}
