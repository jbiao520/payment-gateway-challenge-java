# Instructions for candidates

This is the Java version of the Payment Gateway challenge. If you haven't already read this [README.md](https://github.com/cko-recruitment/) on the details of this exercise, please do so now.

## Requirements
- JDK 17
- Docker

## Template structure

src/ - A skeleton SpringBoot Application

test/ - Some simple JUnit tests

imposters/ - contains the bank simulator configuration. Don't change this

.editorconfig - don't change this. It ensures a consistent set of rules for submissions when reformatting code

docker-compose.yml - configures the bank simulator


## API Documentation
For documentation openAPI is included, and it can be found under the following url: **http://localhost:8090/swagger-ui/index.html**

**Feel free to change the structure of the solution, use a different library etc.**

## Running a payment through the bank simulator

Start the simulator with `docker compose up -d`. Alternatively, with Node.js and
npm installed, run `npm ci` once, then `npm run bank` in a terminal; press Ctrl+C
to stop it. Both options run Mountebank 2.8.1 with the supplied configuration.

Start the gateway separately with `./gradlew bootRun`. The simulator listens on
port 8080 (and its administration API on 2525); the gateway listens on 8090.
Set `BANK_URL` to override the simulator's default address (`http://localhost:8080`).

For example:

```sh
curl -X POST http://localhost:8090/payment \
  -H 'Content-Type: application/json' \
  -H 'Merchant-Id: merchant-1' \
  -H 'Idempotency-Key: payment-1' \
  -d '{"card_number":"4111111111111111","expiry_month":12,"expiry_year":2030,"currency":"USD","amount":1050,"cvv":"123"}'
```

The gateway accepts USD, EUR and GBP and requires a positive amount in minor
units. It validates the request before contacting the bank and accepts cards
through the end of their expiry month. An approved or declined payment is stored
in memory and can be fetched with `GET /payment/{id}` using the same `Merchant-Id`
header supplied on submission.
The simulator determines its response from the card's final digit, as described
in `REQUIREMENTS.md`.

The merchant and idempotency key identify a request. A repeated completed request
returns its original result; a different request with the same key returns 409.
If a request has been registered and is awaiting processing, a matching retry can
claim it. Only the request that claims the record calls the bank. Matching requests
that arrive while the payment is processing return 409.
A bank error or invalid response returns 502. Because the bank outcome may be
unknown, the record stays in the processing state and subsequent retries return
409. The in-memory records are lost on restart.

## Running the integration tests

Install Node.js and npm, then run the following from the project root:

```sh
npm ci
./gradlew test
```

`PaymentGatewayControllerTest` in `com.checkout.payment.gateway.integration`
starts Spring Boot and a dedicated Mountebank
process on available loopback ports. It uses the supplied bank configuration and
sends HTTP requests through the gateway to the simulator. The test starts and
stops both servers automatically.

To run only the unit tests without Node.js or Mountebank:

```sh
./gradlew test --tests '*.bank.*' --tests '*.service.*' --tests '*.validation.*'
```

To run only the integration tests:

```sh
./gradlew test --tests 'com.checkout.payment.gateway.integration.*'
```
