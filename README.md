# ShadowBase — Zero-Downtime Schema Migration

**Repository:** https://github.com/srivalli1009/shadow-base  

ShadowBase is a full-stack database schema migration testing platform that lets developers and DBAs safely validate SQL schema changes against isolated temporary **ShadowBases** and **database branches** before touching production.

---

## Live Server & Deployment Links

- **Local Live Web UI (when running locally):** http://localhost:5173/
- **Local Backend REST API:** http://localhost:8080/api/dashboard/stats
- **24/7 Public Cloud Hosting (Anytime, Anywhere):**
  ShadowBase includes a production multi-stage [Dockerfile](Dockerfile) (bundling the React + Monaco frontend directly into the Spring Boot server on port `8080`) and [render.yaml](render.yaml) Blueprint:
  1. Connect `https://github.com/srivalli1009/shadow-base` in [Render](https://render.com) (`New +` &rarr; `Blueprint` or `Web Service` using Docker) or Railway / Fly.io.
  2. Render builds [Dockerfile](Dockerfile) automatically and exposes a permanent HTTPS URL (e.g. `https://shadow-base.onrender.com`) accessible anytime from anywhere.

---

## Key Modules & Workflow

1. **Welcome / Starting Page**: Clean launch landing view with a **Start ShadowBase** entry button into the Dashboard.
2. **Dashboard & Action Tracker**:
   - Displays total replayed queries, successful vs failed operations, SQL error rate (`%`), active ShadowBase status, interactive Recharts visualizations, live traffic routing indicator (`Original DB` vs `ShadowBase`), and a real-time **Tracked Platform Actions** audit log.
3. **Database Environment (5 Open Pre-Loaded Databases)**:
   - Displays 5 open minimal PostgreSQL-compatible databases ready to inspect tables, columns, foreign-key relationships, and sample rows:
     - `ecommerce_db` (`customers`, `orders`)
     - `banking_db` (`accounts`, `transactions`)
     - `healthcare_db` (`patients`, `appointments`)
     - `inventory_db` (`suppliers`, `items`)
     - `hr_payroll_db` (`departments`, `employees`)
   - Includes the full **9-Step Zero-Downtime Migration Pipeline** (Analyze &rarr; Create Shadow DB &rarr; Batched Data Migration &rarr; CDC Sync &rarr; Data Validation &rarr; App Compatibility &rarr; Database Cutover &rarr; Monitoring &amp; Rollback &rarr; Cleanup &amp; Final Report).
4. **ShadowBase Creation**:
   - Dedicated workspace to clone any selected database from Database Environment into an isolated ShadowBase environment (using Testcontainers PostgreSQL when Docker is available, or isolated PostgreSQL-mode embedded fallback), manage Start/Stop/Inspect/Destroy lifecycle, and shift traffic.
5. **SQL Editor (Branches + Risky & Safe Sample Queries)**:
   - Create isolated **database branches** off any selected source database, write/validate/execute SQL in **Monaco Editor**, view `SELECT` query results inline, save/edit/export `.sql` scripts, and execute database-specific side **Sample Queries** (**Risky Queries** affecting main tables vs **Normal Safe Queries**).
   - Includes a **Shift Original -> ShadowBase** action to route traffic from the original database to the ShadowBase.
6. **Change Data Capture & Traffic Replay**:
   - Configured **Debezium PostgreSQL** connector (`debezium/postgres-connector.json`) and Java **Apache Kafka** consumer (`CdcTrafficConsumer`) reading captured `INSERT`/`UPDATE`/`DELETE` change events and replaying them against the Shadow Database (with a clearly identified **Mock CDC Mode** when Kafka/Debezium is offline).
7. **Error Monitoring & SQL Analysis**:
   - Live SQL exception console classifying `MISSING_COLUMN`, `MISSING_TABLE`, `NOT_NULL_VIOLATION`, `TYPE_MISMATCH`, and constraint violations with timestamps and remediation hints.
   - **JSqlParser** AST analyzer detecting `DROP TABLE`, `DROP COLUMN`, `NOT NULL` without `DEFAULT`, `TRUNCATE`, and unbounded `DELETE`/`UPDATE` before execution.
8. **Migration History & Settings**:
   - Persistent migration execution audit log and configurable runtime controls.

---

## Project Structure

```text
├── Backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/shadowbase/
│       │   ├── config/          # CORS, Kafka, Debezium, Properties
│       │   ├── controller/      # REST APIs (/api/**)
│       │   ├── dto/             # Request/Response records
│       │   ├── exception/       # GlobalExceptionHandler & custom exceptions
│       │   ├── model/           # JPA Entities & Enums
│       │   ├── parser/          # JSqlParser AST Risk & Syntax Analyzer
│       │   ├── repository/      # Spring Data JPA repositories
│       │   └── service/         # Testcontainers, 5 Source DBs, Branches, CDC, Replay, Pipeline
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── db/init/         # Baseline schema & seed scripts
│       └── test/java/com/shadowbase/
├── Frontend/
│   ├── package.json
│   ├── vite.config.js
│   └── src/
│       ├── components/          # Sidebar, TopBar, MonacoSqlEditor, PipelineWizard, Modals
│       ├── css/theme.css        # Dark blue/purple developer dashboard theme
│       ├── pages/               # StartPage + all 9 workspace views
│       └── services/api.js      # Axios REST client
├── db/init/                     # Docker PostgreSQL init + Debezium logical replication SQL
├── debezium/                    # Debezium PostgreSQL connector JSON config
├── docker-compose.yml           # Mock Prod PostgreSQL + Zookeeper + Kafka + Debezium Connect
├── Dockerfile                   # Single-container build (Frontend + Backend) for cloud hosting
├── render.yaml                  # 1-click Render cloud deployment blueprint
└── .env.example
```

---

## Running Locally

### Option A: Quick Start (Local Dev / Mock Mode — No Docker Required)
1. **Backend**:
   ```powershell
   cd Backend
   mvn spring-boot:run
   ```
2. **Frontend**:
   ```powershell
   cd Frontend
   npm install
   npm run dev
   ```
   Open http://localhost:5173/.

### Option B: Full Docker + Kafka + Debezium + Testcontainers Mode
```powershell
docker compose up -d
```
Enable Live Kafka mode in environment variables (`SHADOWBASE_KAFKA_ENABLED=true`, `SHADOWBASE_MOCK_CDC_ENABLED=false`) or toggle in **Settings**.
