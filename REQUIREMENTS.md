# Checkout.com Payment Gateway Challenge Requirements

## Merchant API

Build a Java payment gateway that lets merchants submit a card payment to the supplied acquiring bank simulator and look up a previous payment by its gateway-generated ID. The ID format is up to the candidate. The starter includes `GET /payment/{id}` and an in-memory repository that is sufficient for the exercise. [Assessment brief](https://github.com/cko-recruitment/#requirements) · [Java starter](https://github.com/cko-recruitment/payment-gateway-challenge-java)

Validate all six required fields before calling the simulator. [Payment processing requirements](https://github.com/cko-recruitment/#processing-a-payment)

| Field | Validation |
| --- | --- |
| Card number | 14–19 digits. |
| Expiry month | Integer from 1 to 12. |
| Expiry year | The expiry month and year together must be in the future. |
| Currency | A three-character ISO currency code from an allowlist of at most three codes. |
| Amount | An integer in the currency's minor unit. For example, USD 10.50 is `1050`. |
| CVV | Three or four digits. |

| Outcome | Gateway behavior |
| --- | --- |
| `Authorized` | The bank approved the payment. Store the result for lookup. |
| `Declined` | The bank refused the payment. Store the result for lookup. |
| `Rejected` | Gateway validation failed. Return a validation error without creating a payment or contacting the bank. |

Both the submission response for a bank decision and the lookup response must include the payment ID, status (`Authorized` or `Declined`), the last four card digits, expiry month and year, currency, and amount in minor units. The last four digits are the only part of the card number exposed to merchants. The brief leaves the merchant-facing response for simulator outages and unknown payment IDs to the implementation. [Payment processing requirements](https://github.com/cko-recruitment/#processing-a-payment) · [Payment retrieval requirements](https://github.com/cko-recruitment/#retrieving-a-payments-details)

## Bank simulator

Run `docker-compose up` and send JSON to `POST http://localhost:8080/payments`. The request fields are `card_number`, `expiry_date` (`MM/YYYY`), `currency`, `amount`, and `cvv`. [Simulator instructions](https://github.com/cko-recruitment/#bank-simulator)

| Simulator input | Simulator response |
| --- | --- |
| A required field is missing | HTTP `400` with an error message. |
| Card number ends in `1`, `3`, `5`, `7`, or `9` | HTTP `200` with `authorized: true` and a generated `authorization_code`. |
| Card number ends in `2`, `4`, `6`, or `8` | HTTP `200` with `authorized: false` and an empty `authorization_code`. |
| Card number ends in `0` | HTTP `503 Service Unavailable`. |

Use the `authorized` field to distinguish approval from decline. Both bank decisions use HTTP `200`. [Java simulator configuration](https://github.com/cko-recruitment/payment-gateway-challenge-java/blob/main/imposters/bank_simulator.ejs)

## Java setup and assessment

- Use JDK 17 and Docker. The starter uses Spring Boot and includes JUnit tests. Its Swagger UI is at `http://localhost:8090/swagger-ui/index.html`. [Java starter instructions](https://github.com/cko-recruitment/payment-gateway-challenge-java/blob/main/README.md)
- Keep `.editorconfig` and the simulator configuration in `imposters/` intact. The candidate can change the solution structure and libraries. [Java starter instructions](https://github.com/cko-recruitment/payment-gateway-challenge-java/blob/main/README.md)
- Submit code that compiles, has automated test coverage, and uses a simple, maintainable design focused on the two merchant operations. The candidate chooses the types and number of tests. [Implementation criteria](https://github.com/cko-recruitment/#implementation-considerations)
- For the take-home assessment, document design decisions and assumptions and prepare to demonstrate and discuss the solution. Follow the recruiting team's instructions for sharing it and avoid opening a pull request in the `cko-recruitment` repositories. [Assessment and submission instructions](https://github.com/cko-recruitment/#assessment-overview) · [Documentation requirements](https://github.com/cko-recruitment/#documentation)
- For live coding, have the IDE and dependencies ready for the pairing session. [Live coding preparation](https://github.com/cko-recruitment/#live-coding-interview-preparation)
