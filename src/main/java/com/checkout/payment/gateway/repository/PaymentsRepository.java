package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.domain.IdempotencyKey;
import com.checkout.payment.gateway.domain.Payment;
import com.checkout.payment.gateway.repository.IdempotencyRecord.RequestSnapshot;
import com.checkout.payment.gateway.repository.IdempotencyRecord.Status;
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

  public Optional<IdempotencyRecord> dedupeCheck(IdempotencyKey key,
      RequestSnapshot request) {
    IdempotencyRecord newRecord = new IdempotencyRecord();
    newRecord.setRequest(request);
    newRecord.setStatus(Status.INITED);
    return Optional.ofNullable(idempotencyRecords.putIfAbsent(key, newRecord));
  }

  public void complete(IdempotencyKey key, Payment payment) {
    IdempotencyRecord record = idempotencyRecords.get(key);
    add(key.merchantId(), payment);
    record.setPayment(payment);
    record.setStatus(Status.COMPLETED);
  }

  public Optional<Payment> get(String merchantId, UUID id) {
    return Optional.ofNullable(payments.get(new PaymentKey(merchantId, id)));
  }

}
