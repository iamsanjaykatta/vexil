# Vexil // High-Performance Enterprise Feature Flag Control Console

Vexil is a production-grade, self-hosted developer platform that evaluates complex feature flag targeting rules (e.g., user cohorts, geo-locations, and percentage rollouts) dynamically and streams updates instantly to client applications. 

Designed for high-throughput and low-latency environments, Vexil evaluates configuration rules in less than 2 milliseconds by keeping active configurations in a JVM-local in-memory cache and pushing updates reactively over persistent Server-Sent Events (SSE) connections.

---

## 🏗️ System & Data Flow Architecture

```
   +----------------------------------+
   |   React Admin Control Console    |
   +----------------------------------+
                    |
                    | JWT / REST APIs
                    v
   +----------------------------------+
   |      Spring Security Gateway     | <--- Dual Authentication
   +----------------------------------+
                    |
                    | (Evicts Cache & Writes Audit Log)
                    v
   +----------------------------------+
   |    Caffeine Cache Manager        |
   +----------------------------------+
                    |
                    | (Evaluates Rules in Memory)
                    v
   +----------------------------------+
   |      Rule Evaluation Engine      | <--- Deterministic SHA-256 Hashing
   +----------------------------------+
                    |
                    | Persistent Streams (SSE)
                    v
   +----------------------------------+
   |  Connected SDK Client Instances   |
   +----------------------------------+
```

---

## 🚀 Key Engineering Features

1. **Sub-millisecond Rule Evaluation**: Vexil bypasses database reads on evaluation paths. Flags and targeting rules are kept in an in-memory **Caffeine Cache**. Database loads are reduced to zero on repeated reads, returning flag states in $<2\text{ms}$.
2. **Deterministic Percentage Rollouts**: Features a custom hashing bucket evaluator. Concatenates client identifiers with flag keys and hashes them via **SHA-256**. Applying modulo-100 allocates clients to consistent, uniform rollout buckets (e.g., exactly 20% rollout).
3. **Reactive SSE Update Pipeline**: Updates made on the admin console are broadcast within milliseconds to all registered SDK streams via a thread-safe registry of persistent **Server-Sent Events (SSE)** connections, removing polling overhead.
4. **Stateless Dual Security & RBAC**: Combines **JWT authorization** for dashboard administrators/operators with **X-API-Key validation** for client SDK connectors. Administrative operations are isolated from public client evaluation channels.
5. **Auditable Configuration Snapshots**: Deep clones flag states prior to update commits, serializing previous and new configurations into a paginated **PostgreSQL Audit Log** database for corporate compliance.

---

## 🛠️ Technology Stack

* **Backend Core**: Java 21, Spring Boot 3.3.1, Spring Data JPA, Spring Security.
* **In-Memory Cache**: Caffeine Cache.
* **Database**: PostgreSQL 15, H2 (for test profiles).
* **Security & Tokens**: JJWT (Java JWT) 0.12.5.
* **API Documentation**: Springdoc OpenAPI v3 (Swagger UI).
* **Frontend UI**: React.js (Vite, JS, HTML5).
* **Styling System**: Custom Vanilla CSS (Dark Mode & Glassmorphic interfaces).
* **Containerization**: Docker, Docker Compose.

---

## 📁 Directory Structure

```
vexil/
├── docker-compose.yml              # Local PostgreSQL container container manifest
├── README.md                       # Master setup and architecture guide
├── vexil-backend/                  # Java 21 Spring Boot Backend
│   ├── src/main/java/com/vexil/
│   │   ├── config/                 # Security rules, filters, cache managers
│   │   ├── controller/             # Auth, Flag, Audit, and SDK REST endpoints
│   │   ├── dto/                    # Request/Response validation payload objects
│   │   ├── exception/              # Global error handler mapping exceptions to JSON
│   │   ├── model/                  # JPA Entity objects (Flag, TargetRule, AuditLog, User)
│   │   ├── repository/             # Spring Data JPA DB interfaces (optimized SQL joins)
│   │   ├── rules/                  # Hashing structures & targeting rules engine
│   │   ├── service/                # Business orchestrator & SSE socket registry
│   │   └── VexilApplication.java   # App entry point
│   ├── src/main/resources/
│   │   └── application.yml         # Application configurations (port, DB, JWT keys)
│   ├── src/test/resources/
│   │   └── application-test.yml    # Test profile using in-memory H2 DB
│   └── Dockerfile                  # Multi-stage lightweight JRE container manifest
└── vexil-frontend/                 # React Dashboard Console
    ├── index.html                  # HTML entry point (Plus Jakarta Sans fonts)
    ├── package.json                # React & Vite packaging details
    ├── vite.config.js              # Proxy configs routing /api to backend (port 8080)
    └── src/
        ├── main.jsx                # React app bootstrapper
        ├── index.css               # Premium CSS glassmorphism stylesheet
        └── App.jsx                 # Dashboard core application console
```

---

## 🚀 Setup & Launch Instructions

### Prerequisites
* Docker & Docker Compose
* Java 21 SDK (JDK)
* Node.js & npm (v18+)

### Step 1: Start PostgreSQL
Launch the isolated database container:
```bash
docker-compose up -d
```

### Step 2: Build & Start Backend
Navigate to the backend directory, compile the application, and start the Spring Boot server:
```bash
cd vexil-backend
# Clean, compile, and run tests
./mvnw clean install
# Start backend server
./mvnw spring-boot:run
```
*The API will start listening on `http://localhost:8080`.*
*Swagger UI documentation can be accessed at `http://localhost:8080/swagger-ui.html`.*

### Step 3: Start Admin Dashboard
Navigate to the frontend directory, install dependencies, and launch Vite's hot-reload server:
```bash
cd ../vexil-frontend
npm install
npm run dev
```
*Open your browser and navigate to `http://localhost:3000`.*

### Step 4: Bootstrap Database Accounts
1. On the login screen, click **"Bootstrap System Accounts"** to seed default accounts.
2. Sign in with the seeded Administrator account:
   - **Username**: `admin`
   - **Password**: `admin123`

---

## 🔌 API Endpoints Summary

### 1. Public SDK Channels (Authenticated via `X-API-Key`)
* **GET `/api/v1/sdk/eval`**: Evaluates flag rules based on request context.
  - *Headers*: `X-API-Key: sdk_key_default_development_secret_123456`
  - *Params*: `flagKey=payment-v2`, `country=IN`, `userId=user_10`
  - *Response (200)*:
    ```json
    {
      "flagKey": "payment-v2",
      "value": "true",
      "evaluated": true
    }
    ```
* **GET `/api/v1/sdk/stream`**: Establishes a persistent Server-Sent Event (SSE) connection to push toggles in real-time.
  - *Query Param*: `apiKey=sdk_key_default_development_secret_123456`

### 2. Administrative Control Console (Authenticated via JWT)
* **POST `/api/v1/auth/login`**: Authenticate admin/operator console users.
  - *Response*: Returns bearer token JWT.
* **GET `/api/v1/flags`**: List all feature flags.
* **POST `/api/v1/flags`**: Create a new flag with target rules. *(Admin Only)*
* **PUT `/api/v1/flags/{id}`**: Replace target rules and configuration. *(Admin Only)*
* **PATCH `/api/v1/flags/{id}/toggle`**: Enable/Disable flag state instantly. *(Admin & Operator)*
* **DELETE `/api/v1/flags/{id}`**: Delete flag configuration. *(Admin Only)*
* **GET `/api/v1/audit-logs`**: Access paginated historical change logs. *(Admin & Operator)*

---

## 🔮 Future Architecture Roadmap

In a scaled, multi-instance production environment, we recommend implementing the following modifications:
1. **Distributed Eviction Synchronization**: Connect instances using a Redis Pub/Sub backplane. When an administrative toggle occurs on Node A, a cache invalidation signal is published to Redis, triggering Nodes B & C to evict their in-memory Caffeine caches.
2. **Schema Migrations**: Integrate Liquibase or Flyway inside `/resources/db/migration` to manage database version control and coordinate production changes safely.
