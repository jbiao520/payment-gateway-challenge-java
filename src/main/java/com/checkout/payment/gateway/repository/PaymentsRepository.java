package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.domain.IdempotencyKey;
import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.repository.IdempotencyRecord.RequestSnapshot;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

@Repository
public class PaymentsRepository {

  private record PaymentKey(String merchantId, UUID paymentId) {}

  private final Map<PaymentKey, Payment> payments = new ConcurrentHashMap<>();

  private final Map<IdempotencyKey, IdempotencyRecord> idempotencyRecords = new ConcurrentHashMap<>();

  public void add(String merchantId, Payment payment) {
    payments.put(new PaymentKey(merchantId, payment.id()), payment);
  }

  public IdempotencyRecord getOrCreate(IdempotencyKey key, RequestSnapshot request) {
    return idempotencyRecords.computeIfAbsent(key, unused -> new IdempotencyRecord(request));
  }

  public void complete(IdempotencyKey key, Payment payment) {
    IdempotencyRecord record = idempotencyRecords.get(key);
    add(key.merchantId(), payment);
    record.complete(payment);
  }

  public Optional<Payment> get(String merchantId, UUID id) {
    return Optional.ofNullable(payments.get(new PaymentKey(merchantId, id)));
  }

}
