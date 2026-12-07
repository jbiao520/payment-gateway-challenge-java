# Payment Gateway Design

## Architecture

![Gateway components and bank integration](docs/architecture.png)

`POST /payment` validates the request, checks the idempotency record, and calls the bank if the request claims that record. Both approvals and declines are stored in memory. `GET /payment/{id}` looks up the result by merchant and payment ID. A restart clears both payments and idempotency records.

`BankService` builds the bank request and delegates authorization to `BankProcessor`. The interface has one method. Today, `RestBankProcessor` posts to the simulator. If we add another bank, we can implement its adapter and select it on the bank side without changing the payment flow.

## Idempotency

![Idempotency record states, replay behavior, and error responses](docs/idempotency.png)

The record is keyed by `Merchant-Id` and `Idempotency-Key`. The gateway compares the card number hash, expiry, currency, and amount to decide whether a retry matches. The snapshot excludes CVV.

Only one request can claim the record and call the bank. A matching retry gets the original payment once it completes, or HTTP 409 while it is processing. A mismatch also returns 409. A failed call or invalid bank response returns HTTP 502 and leaves the record in `PROCESSING` because the bank may have acted on the request.

## Validation

The controller requires a nonblank `Merchant-Id` for both endpoints and a nonblank `Idempotency-Key` for POST. The request must have a 14–19 digit card number, a 3–4 digit CVV, a valid expiry month and year, and a positive integer amount in minor units. Cards are valid through the end of their expiry month. Supported currencies are USD, EUR, and GBP. Invalid submissions return HTTP 400 before the service checks idempotency or calls the bank.
