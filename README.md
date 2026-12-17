# LogicForge
**Business Logic Verification & Workflow Intelligence Engine**

A Java-based finite-state verification workbench that explores interactions between declarative business rules and business workflows. Its central capability is to produce a concrete counterexample, then replay the same transition path with rules disabled to establish whether business-rule effects blocked an otherwise available transition.

Built as a portfolio-oriented, local development project. It is not a world-first claim, a production CRM, or an exhaustive verifier for arbitrary Java programs.

## 1. Run the project (recommended: Docker Desktop on Windows)

1. Install Docker Desktop with the WSL 2 backend, and start Docker Desktop.
2. Extract the ZIP. Open the **LogicForge** folder in VS Code.
3. Open the PowerShell terminal in VS Code. Confirm that the terminal is in the folder containing `compose.yaml`.
4. Run:

   ```powershell
   docker compose up --build
   ```

   The first build downloads dependencies and runs the Java tests; this may take several minutes.
5. When the backend has started, open **http://localhost:5173**.
6. Stop the services with Ctrl+C, then `docker compose down`. The PostgreSQL data volume is retained. Only use `docker compose down -v` if you intend to delete all saved versions.

This route runs PostgreSQL, Spring Boot and the React frontend in separate containers. The browser is exposed only on the local loopback interface. The included database password is for local development; set `LOGICFORGE_DB_PASSWORD` in a local `.env` file to change it before the first database initialization.

## 2. Run without Docker (two PowerShell terminals)

Install a **JDK 17 or 21** (not just a JRE), Maven 3.9+, and Node.js 22 LTS (Node 20.19+ or 22.12+ is required by Vite). In the VS Code terminal:

```powershell
java -version
javac -version
mvn -version
node -v
npm -v
```

From the extracted project root, Terminal 1:

```powershell
cd backend
mvn spring-boot:run
```

This runs with a persistent local H2 database at `backend/data/logicforge.mv.db`, compatible with the schema used in PostgreSQL. No database installation is needed for this demo route.

Terminal 2 (open in project root):

```powershell
cd frontend
npm ci
npm run dev
```

Open http://localhost:5173. The Vite development proxy forwards API requests to http://127.0.0.1:8080.

### Use a manually installed PostgreSQL instead of H2

Create a local database and user in PostgreSQL using your administration client. Then set these environment variables in Terminal 1 before running Maven:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/logicforge"
$env:DB_USER="logicforge"
$env:DB_PASSWORD="YOUR_LOCAL_PASSWORD"
cd backend
mvn spring-boot:run
```

Spring initializes the included relational schema automatically. Ensure the user owns the database or has permissions to create tables. Do not commit credentials.

## 3. A 3-minute live demo

1. The first loaded example, **Refund under account freeze**, runs automatically.
2. Select **Rule–workflow conflict** in Findings. It shows that the security rule freezes an initially active suspicious account, while the refund guard requires active status.
3. Click Next in Counterexample replay. The graph highlights the blocked state; the initial and settled data values and rule IDs show why it happened.
4. Export a JUnit regression test. This is deliberately red against the buggy snapshot. The test includes its model and initial valuation; replace the embedded model with your fixed fixture to rerun it.
5. Open Version history, save the current model as `Refund v1`.
6. In the example picker, choose **Repaired refund workflow**. It adds a guarded manual-review path for frozen accounts. The model verifies without the original blocks.
7. Save as `Refund v2`. Compare the baseline and candidate. The resolved finding signatures appear in the comparison.
8. Try **Conflicting discount policies** and **Circular approval journey**.
9. In Model Studio, build your own field domains, assignment rules, graph transitions and invariants. Edit JSON directly if desired. Run verification after each change.

The examples assume every assignment from the finite input domains is a possible initial state. Some may represent unrealistic business inputs; explicitly narrow the domains or model initialization constraints for your intended example.

## 4. What is actually implemented

| Module | Implementation |
|---|---|
| RuleCollision | Simultaneous rule assignments, two-rule conflicting-write witnesses, fixed-point evaluation and oscillation detection |
| FlowProof | Breadth-first state exploration, deadlock detection, reachability, concrete possible-cycle witnesses |
| CrossCheck | Replays a blocked path without rules and flags a causal interaction only if the same path remains valid and an outgoing guard becomes enabled |
| ScenarioLab | Deterministic finite Cartesian-product generation, bounded exploration |
| FixEngine | Issue-specific human-readable repair suggestions (not automatic repair synthesis) |
| TestForge | Downloadable JUnit regression source tied to model + scenario + issue signature |
| Visual Studio | React finite-domain/rule/transition/invariant editors, graph, step-by-step witness, verification metrics, JSON editing/export |
| VersionGuard | Version snapshots, normalized finding/step tables, relational aggregate query and report comparison |

No AI API key, proprietary service, account or paid dependency is required.

## 5. Tests and build

Backend:

```powershell
cd backend
mvn test
mvn clean package
```

Frontend (from project root):

```powershell
cd frontend
npm ci
npm run build
```

The JUnit suite includes nine core-engine checks and one Spring API integration test. The integration test uses a temporary in-memory H2 database. The Docker build exercises the Maven tests and frontend compilation, but it is not a substitute for running the complete application with PostgreSQL.

For the checks actually run on this ZIP, see [Validation](docs/VALIDATION.md). After startup, you may run `python scripts/smoke_test.py` from the project root to exercise the APIs (adds two test snapshots).

See [Architecture](docs/ARCHITECTURE.md), [API & model reference](docs/API.md), and [Interview preparation](docs/INTERVIEW.md) to understand and explain the implementation.

## Important scope and limitations

- Local, single-user workbench. There is no authentication, authorization, multitenant isolation, user management or production hardening; do not expose it publicly.
- This is **bounded explicit-state analysis** of conjunctions of finite string-valued fields. It does not parse or execute arbitrary Java/SQL code, Salesforce metadata, or general arithmetic/Boolean expressions.
- Bounds: 256 initial scenarios, 2,400 unique explored states across scenarios, 64 rule rounds per evaluation, 300 distinct retained finding signatures. Incomplete analysis is clearly signalled. A completed result only applies to the specified finite model and assumptions.
- Cycles are *possible* infinite executions, not necessarily inevitable deadlocks. The engine returns one concrete cycle per explored scenario, not all cycles.
- A BFS witness is shortest in transition count **to that state for the explored scenario**; the cycle witness uses DFS and is not guaranteed shortest.
- The cross-layer finding is a counterfactual for a specific path, not a proof that a single rule is the sole root cause.
- Tests are generated from observed findings and require a corrected model to validate a repair. Suggestions are advisory.
- Saved versions preserve JSON snapshots; findings and witness steps are also stored in normalized relational tables. The UI does not yet support drag-and-drop layout, automatic fix synthesis, OpenTelemetry, external integrations, or asynchronous verification workers.

## Application Screenshots

### Verification Dashboard
![Verification Dashboard](docs/screenshots/dashboard.png)

### Counterexample Replay
![Counterexample Replay](docs/screenshots/counterexample.png)

### Business Rule and Workflow Model Studio
![Model Studio](docs/screenshots/model-studio.png)

### Version Comparison and Regression Analysis
![Version Comparison](docs/screenshots/version-comparison.png)

