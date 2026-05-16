# Purchase Transaction Service

A Spring Boot REST API that stores purchase transactions and retrieves them with currency conversion via the [US Treasury Rates of Exchange API](https://fiscaldata.treasury.gov/datasets/treasury-reporting-rates-exchange/).

---

## Requirements Addressed

| Requirement | How it's met |
|---|---|
| Store a transaction with description, date, USD amount | `POST /transactions` — persists to H2 in-memory DB |
| Unique identifier assigned on save | UUID generated via `@PrePersist` |
| Retrieve a transaction converted to target currency | `GET /transactions/{id}?currency=CAD` |
| Use exchange rate ≤ purchase date, within last 6 months | Treasury API filtered by date range, sorted desc |
| Return error if no rate found | 422 Unprocessable Entity with clear message |
| Converted amount rounded to 2 decimal places | `BigDecimal.setScale(2, HALF_UP)` |
| No external DB or web server install needed | H2 in-memory, embedded Tomcat via Spring Boot |

---

## How to Run

**Prerequisite:** Java 17+ and Maven installed

```bash
cd purchase-transactions
mvn spring-boot:run
```

The API starts on `http://localhost:8080`.

**Run tests:**
```bash
mvn test
```

---

## API Endpoints

### Store a Transaction

```
POST /transactions
Content-Type: application/json

{
  "description": "Hotel stay",
  "transactionDate": "2024-03-15",
  "amountUsd": 250.00
}
```

Response `201 Created`:
```json
{
  "id": "a1b2c3d4-...",
  "description": "Hotel stay",
  "transactionDate": "2024-03-15",
  "amountUsd": 250.00
}
```

### Retrieve with Currency Conversion

```
GET /transactions/{id}?currency=Canada-Dollar
```

Response `200 OK`:
```json
{
  "id": "a1b2c3d4-...",
  "description": "Hotel stay",
  "transactionDate": "2024-03-15",
  "originalAmountUsd": 250.00,
  "targetCurrency": "Canada-Dollar",
  "exchangeRate": 1.35,
  "convertedAmount": 337.50
}
```

> **Currency names** must match the Treasury API format (e.g. `Canada-Dollar`, `Euro Zone-Euro`, `Japan-Yen`).  
> Full list: https://fiscaldata.treasury.gov/datasets/treasury-reporting-rates-exchange/

---

## Architecture Overview

```
┌─────────────────────────────────────────────────────────┐
│                  Spring Boot Application                │
│                                                         │
│  ┌──────────────────────┐  ┌───────────────────────┐   │
│  │  TransactionController│  │  GlobalExceptionHandler│  │
│  │  POST /transactions   │  │  (validation + errors) │  │
│  │  GET  /transactions   │  └───────────────────────┘   │
│  └──────────┬───────────┘                               │
│             │                                           │
│  ┌──────────▼───────────┐                               │
│  │   TransactionService │                               │
│  │  - store()           │                               │
│  │  - retrieve()        │                               │
│  └──────┬──────────┬────┘                               │
│         │          │                                    │
│  ┌──────▼──┐  ┌────▼──────────────────────┐            │
│  │  JPA    │  │  TreasuryExchangeRateClient│            │
│  │  Repo   │  │  (java.net.http.HttpClient)│            │
│  └──────┬──┘  └────┬──────────────────────┘            │
│         │          │                                    │
│  ┌──────▼──┐       │ HTTP GET                           │
│  │ H2 DB   │       ▼                                    │
│  │(in-mem) │  fiscaldata.treasury.gov                   │
│  └─────────┘                                            │
└─────────────────────────────────────────────────────────┘
```

### Key Design Decisions

- **H2 in-memory DB** — no database installation needed; schema auto-created on startup
- **Spring Boot embedded Tomcat** — no servlet container to install
- **`java.net.http.HttpClient`** (built-in, Java 11+) for the Treasury API call — no extra HTTP library needed
- **WireMock** in tests to mock the external Treasury API — tests run fully offline
- **`@RestControllerAdvice`** for centralized error handling with consistent JSON error shapes
- **`BigDecimal` throughout** — avoids floating-point rounding errors on currency math

---

## H2 Console (dev only)

Browse the in-memory database at: `http://localhost:8080/h2-console`  
JDBC URL: `jdbc:h2:mem:transactions_db`  
Username: `sa` | Password: *(blank)*
