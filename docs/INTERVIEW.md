# Interview & resume preparation

## Explain the project in 30 seconds

LogicForge is a finite-state business workflow verifier. It explores declarative rule effects and workflow transitions, detects contradictory writes and non-terminating or blocked execution paths, and constructs concrete failure witnesses. It identifies rule-induced workflow blocks by replaying the witnessed transition sequence with rules disabled. A React workspace displays these counterexamples and supports version comparisons and JUnit regression export.

## Map your actual implementation to desired internship skills

| Requirement | Evidence |
|---|---|
| Java and OOP | Records, separate verifier/controller, immutable state keys |
| DSA and algorithms | BFS shortest path parents, iterative DFS cycle detection, hashing, Cartesian enumeration |
| Complexity analysis | Explicit-state exponential worst case, explored-state and round bounds |
| Web development | React, JSX/JavaScript, HTML, CSS, API error handling, form editing |
| SQL & relational concepts | Postgres tables, composite PK/FK, indexes, JOIN/group aggregates, transactions |
| Software testing | Core JUnit checks, Spring integration test, generated bug-specific regression |
| Software delivery | Maven, npm, Docker Compose, separate services, nginx reverse proxy |

## Questions you should be ready to answer

1. Why represent a state as both node ID and valuation? A workflow node alone can revisit with different data; combining both avoids merging distinct executions.
2. Why BFS? It gives minimum-transition witnesses to states for a given scenario under unit edge cost.
3. Why not DFS everywhere? DFS is memory-efficient for cycle detection but does not guarantee shortest reachability witnesses.
4. Why simultaneous assignment? Sequencing independently authored rules can hide contradictions and produce order-dependent results. Snapshot evaluation exposes competing writes.
5. How do you distinguish a workflow deadlock from a rule-induced block? Replay the exact path using transition effects alone, checking all guards; require an outgoing guard to become true.
6. Does "no findings" prove correctness? Only within the modeled finite domains, explored transitions, semantics and checked properties; incomplete reports are explicitly flagged.
7. What is the scope of possible-loop detection? A cycle in the full valued state graph is repeatable, but it may have exits. It is not necessarily inevitable.
8. How do you ensure version persistence is atomic? The version, findings and witness steps are inserted within one transaction with cascading relational keys.
9. Why store both structured rows and JSON? Preserve reproducible snapshots while supporting indexed relational queries and counts.
10. How would you scale this? Constraint-based initial state generation, partial-order reduction, symbolic predicates, durable job queues, independent workers, time budgets and performance testing.

## Suggested resume entry (use only after you personally run and understand it)

**LogicForge — Business Logic & Workflow Verification Engine** | Java, Spring Boot, React, PostgreSQL, JUnit, Docker

- Designed a finite-state verification engine with BFS/DFS, fixed-point rule evaluation and counterfactual replay to detect business-rule conflicts and blocked workflow paths.
- Developed a React workspace for authoring business rules, workflow transitions and invariants; visualized counterexample traces and data-state changes.
- Implemented relational version storage, verification-report comparison, and scenario-specific regression-test export.

Do not add fabricated throughput numbers, claim production monitoring, or assert global novelty. Benchmark the project yourself on documented inputs before adding performance metrics to your resume.

## Extension exercises for genuine ownership

1. Implement user-defined initial constraints and test why they reduce false positives.
2. Add interval predicates to model discounts and account balances without enumerating every value.
3. Add targeted test cases and benchmark the verifier across increasing domain and graph sizes.
4. Design an algorithm for finding minimal causal rule subsets and compare it to rule-disabled replay.
5. Add model import/export file upload, graph layout editing, and safe version deletion.
