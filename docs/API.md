# Model & API reference

All requests go through the same-origin frontend proxy. The development backend is http://127.0.0.1:8080. API errors return an error message for malformed input.

| Method | Route | Purpose |
|---|---|---|
| GET | /api/health | Engine readiness indicator |
| GET | /api/examples/refund | Sample model (also collision, loop, healthy) |
| POST | /api/verify | Verify model JSON |
| GET | /api/versions | Latest 100 saved snapshots with joined counts |
| POST | /api/versions | Save { "title": "...", "model": {...} } |
| GET | /api/versions/{id} | Read snapshot and report |
| GET | /api/compare?baseline=ID&candidate=ID | Compare stored finding signatures |
| POST | /api/regression-test | Export Java test text for a reproducible finding |

## Rule model example

```json
{
  "name": "Account refund",
  "domains": {"risk":["normal","suspicious"],"account":["active","frozen"]},
  "rules":[{"id":"SEC-01","name":"Freeze suspicious accounts","when":{"risk":"suspicious"},"set":{"account":"frozen"}}],
  "start":"review",
  "nodes":[{"id":"review","label":"Review refund","terminal":false},{"id":"done","label":"Refunded","terminal":true}],
  "transitions":[{"id":"T1","from":"review","to":"done","label":"Issue refund","guard":{"account":"active"},"set":{}}],
  "invariants":[]
}
```

Invariant objects contain id, at (node ID or "*" for all states), when (conditions) and require (conditions that must hold).
IDs accept ASCII letters, digits, underscores and hyphens, max 64 characters. Rule assignment maps cannot be empty. Transition guard and effect maps may be empty. Terminal nodes cannot have outgoing transitions.

## PowerShell API examples

```powershell
$model = Invoke-RestMethod http://localhost:5173/api/examples/refund
$report = Invoke-RestMethod -Uri http://localhost:5173/api/verify -Method Post -ContentType "application/json" -Body ($model | ConvertTo-Json -Depth 30)
$report | ConvertTo-Json -Depth 30
```

To export a test manually, send the original model and the finding's initial, type, node, detail, and rules fields to POST /api/regression-test. The engine first verifies the supplied scenario reproduces that exact finding. LIMIT findings cannot be exported as definitive regressions.

A report contains scenarios, possibleScenarios, states, edges, complete, findingsOmitted, elapsedMs, unreachable, and findings. Each finding has initial valuation, a witness path (node/action/values/firedRules), observed rule IDs, detail, and suggested remediation.
