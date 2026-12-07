package com.checkout.payment.gateway.bank;

import com.checkout.payment.gateway.dto.BankRequest;

public interface BankProcessor {

  /**
   * Returns {@code true} for authorization and {@code false} for an explicit decline.
   * Throws an exception if the request fails or the response is invalid.
   */
  boolean authorizePayment(BankRequest bankRequest);
}
