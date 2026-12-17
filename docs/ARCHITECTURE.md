# Architecture and algorithms

## System design
```mermaid
flowchart LR
    U[React workspace] -->|REST JSON| API[Spring Boot controller]
    API --> V[Java verification engine]
    V --> R[Rule fixed point]
    V --> B[BFS state exploration]
    B --> C[Rule-disabled replay]
    B --> D[DFS cycle witness]
    API -->|JDBC SQL| DB[(PostgreSQL / H2)]
    API --> T[JUnit regression export]
```

The engine is independent of HTTP and a database. Records describe the domain model, states, transitions, rules, invariants, steps, findings and reports. Immutable valuation snapshots are used as keys in maps and sets; mutable values must not escape those keys.

## Verification semantics

A state is a pair (workflow node, complete field valuation). Starting valuations are the Cartesian product of finite field domains; field names are sorted so generation order is deterministic. A rule contains an AND-conjunction of exact equality conditions and one or more assignments. Rule rounds use snapshot semantics: all matching rules read the same valuation, and proposed assignments are staged before commit.

1. Validate model: unique IDs, known fields/values, valid endpoints, at least one terminal node, no transitions out of terminal nodes.
2. Enumerate initial valuations subject to the scenario limit.
3. Settle rules to a fixed point. Simultaneous different writes to the same field yield a collision, with the two conflicting rule IDs. A repeated valuation indicates oscillation; exhausting the round limit is inconclusive.
4. Explore the reachable state graph via breadth-first search. For each state, check invariants; evaluate transition guards; apply each enabled transition effect and settle its rules. Hash keys prevent revisiting identical full states.
5. Record deadlocks when a nonterminal settled state has no enabled transition. To label a cross-layer block, replay the exact witnessed action path from the original valuation without rule effects. Every replay guard must remain valid and at least one guard at the blocked node must be enabled. Otherwise label it a workflow deadlock.
6. Traverse the explored graph using iterative DFS with white/gray/black colors. A back edge to a gray state demonstrates a reachable cycle in the fully valued state graph. Keep one witness per initial scenario.
7. Track reachable nodes. Report unreachable labels only when exploration finishes within the bounds. Finding signature = type + state ID + detail text + involved/observed rule IDs (issue signatures, not all affected scenarios). Keep a shorter witness for duplicate signatures.
8. Generate human-readable suggestions and optionally export a JUnit test. Persist versions and normalized traces in one DB transaction.

## Complexity

Let D be the number of initial valuations (product of domain sizes), F the number of variables, R rules, P the maximum condition/assignment size, N unique reachable valued states per scenario, E enabled edges and L fixed-point rounds (at most 64).

- Enumerating scenarios: O(D × F) time/space when stored; D capped at 256.
- One rule evaluation round: O(R × P) condition/assignment work, plus copying/comparing a valuation O(F log F) using sorted maps; a fixed point takes at most L rounds.
- BFS: O(N + E) traversal operations, with extra guard, invariant, rule-settling and state hashing work per examined transition/state. The state space may be exponential in field count; N ≤ workflow nodes × D before the global cap.
- DFS: O(N + E) time, O(N) stack/color space; no recursive traversal of the graph.
- Witness retrieval: O(path length) using BFS parent links. Rule-disabled replay is linear in path length times transition lookup and guard evaluation cost.
- Space: O(N × F + E × F) in the current scenario (edge steps retain valuations), plus reports and stored initial scenarios. Bounds and issue deduplication reduce but do not eliminate state explosion.

No blanket polynomial-time claim is made for unrestricted model checking. The reported milliseconds measure the actual server-side engine execution, not frontend rendering or DB latency.

## Relational schema

```mermaid
erDiagram
  MODEL_VERSION ||--o{ VERIFICATION_FINDING : contains
  VERIFICATION_FINDING ||--o{ WITNESS_STEP : explains
  MODEL_VERSION {
    varchar id PK
    varchar title
    varchar created_at
    text model_json
    text report_json
  }
  VERIFICATION_FINDING {
    varchar version_id PK,FK
    int finding_index PK
    varchar finding_type
    varchar state_id
    text detail
    text initial_json
    text rules_json
  }
  WITNESS_STEP {
    varchar version_id PK,FK
    int finding_index PK,FK
    int step_index PK
    varchar state_id
    text action_id
    text values_json
    text rules_json
  }
```

Version identity is a UUID. The finding composite key identifies a finding within a version, and the witness-step composite FK references a finding. Delete cascades ensure no orphaned rows. The aggregate query for version history joins these tables, counts distinct finding indices and counts witness steps. JSON preserves arbitrary model field names while normalized tables support relationship queries. All SQL inputs are parameterized via JdbcTemplate.

## Next engineering steps

Add explicit initial-state constraints, richer interval predicates, property-based test generation, reproducible performance benchmarks, SCC grouping across all cycles, asynchronous verification jobs, worker resource budgets and authentication. Only claim features after implementation and testing.
