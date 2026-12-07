package com.checkout.payment.gateway.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.io.Serializable;
import java.time.YearMonth;

public class PaymentRequest implements Serializable {

  @JsonProperty("card_number")
  @NotNull
  @Pattern(regexp = "[0-9]{14,19}")
  private String cardNumber;

  @JsonProperty("expiry_month")
  @Min(1)
  @Max(12)
  private int expiryMonth;

  @JsonProperty("expiry_year")
  @Min(1)
  @Max(9999)
  private int expiryYear;

  @NotNull
  @Pattern(regexp = "USD|EUR|GBP")
  private String currency;

  @NotNull
  @Positive
  private Long amount;

  @NotNull
  @Pattern(regexp = "[0-9]{3,4}")
  private String cvv;

  @JsonIgnore
  @AssertTrue(message = "Card has expired")
  public boolean isExpiryValid() {
    if (expiryMonth < 1 || expiryMonth > 12 || expiryYear < 1 || expiryYear > 9999) {
      return true; // The field constraints report out-of-range values.
    }
    return !YearMonth.of(expiryYear, expiryMonth).isBefore(YearMonth.now());
  }

  public String getCardNumber() {
    return cardNumber;
  }

  public void setCardNumber(String cardNumber) {
    this.cardNumber = cardNumber;
  }

  public int getExpiryMonth() {
    return expiryMonth;
  }

  public void setExpiryMonth(int expiryMonth) {
    this.expiryMonth = expiryMonth;
  }

  public int getExpiryYear() {
    return expiryYear;
  }

  public void setExpiryYear(int expiryYear) {
    this.expiryYear = expiryYear;
  }

  public String getCurrency() {
    return currency;
  }

  public void setCurrency(String currency) {
    this.currency = currency;
  }

  public Long getAmount() {
    return amount;
  }

  public void setAmount(Long amount) {
    this.amount = amount;
  }

  public String getCvv() {
    return cvv;
  }

  public void setCvv(String cvv) {
    this.cvv = cvv;
  }

}
