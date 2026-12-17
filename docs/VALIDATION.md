# Validation performed for this ZIP

- Java core compiled for Java 17 with Eclipse Java compiler using the available Java 21 runtime.
- All **9 core JUnit tests passed**, covering rule collision, cross-layer block, independent deadlock, repaired workflow, cycle, oscillation, invariant/reachability, invalid valuation and explicit exploration limits.
- React frontend **Vite production build passed** with the included npm lockfile.
- The Spring Boot 3.5.8 application was compiled and launched with its dependency JARs directly, using an in-memory H2 database. Live HTTP smoke tests passed for readiness, example loading, verification, normalized finding and witness-step counts, snapshot retrieval, repaired-version comparison, regression-test export and HTTP 400 for an invalid model.
- The generated regression-test Java source compiled and failed against the original known-bug model as expected (the intended red-test behavior).
- On this build machine Maven's remote dependency TLS trust configuration prevented running the normal Maven lifecycle, so the core tests and live Spring Boot API checks were performed through independent compiler/runner commands. The included Spring MockMvc test was not run through Maven here.
- Docker and a live PostgreSQL server are not installed in the build environment. The Docker Compose and PostgreSQL configuration/schema are provided but require verification on your machine. There was no rendered interactive browser test; the React production compilation passed.
- See `scripts/smoke_test.py` for a repeatable API smoke test after startup. It deliberately creates two saved snapshots each run.
