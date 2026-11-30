# Backend (`pf-data-service`) Instructions

## Framework & Architecture
- **Framework:** Modern Spring Boot (3.5.x).
- **Layers:** Strictly follow the Controller -> Service -> Repository layer pattern.
- **Data Access:** Use **Spring JDBC Client** exclusively in the Repository layer for data access control.
- **Data Mapping:** Manually map objects; do **NOT** use mapper libraries (e.g., MapStruct). Use Lombok restrictively.

## Coding Standards & Documentation
- **Formatting:** Standard Java 4-space indentation. No formatter plugin (Spotless, etc.) is
  configured in `pom.xml` — this states the existing convention, not an enforcement tool.
- **API Design:** REST API endpoints must use **kebab-case plural nouns** (e.g., `/api/v1/bank-accounts`).
- **Database Schema:** All tables and columns must use **snake_case**.
- **Imports:** Always optimize imports and remove unused ones.
- **No Comments:** Code contains no comments of any kind — no Javadoc, no `//` or `/* */`
  comments. Express intent through names, small methods, and tests instead. The only exception is
  a tool directive (`// language=SQL`, `// NOPMD`, `// noinspection`). Checkstyle
  (`checkstyle.xml`, bound to the Maven `validate` phase) fails the build on any other comment.
  Flyway migrations (`src/main/resources/db/migration`) are out of scope: an applied migration must
  never be edited, since that changes its checksum.

## Error Handling & Logging
- **Logging Strategy:** 
	- `ERROR`: Use **ONLY** at the `@ExceptionHandler` level to prevent duplicate logs. Include full stack trace.
	- `INFO/DEBUG/TRACE/WARN`: Use appropriately for context without breaking the flow.

## Testing (Backend)
- **Tools:** JUnit5, Mockito, Testcontainers, AssertJ.
- **Structure:** Follow the AAA pattern, separating the arrange, act and assert sections with a
  single blank line (no `// arrange` style comments).
- **Quality:** PiTest (`pom.xml`) is opt-in: it's bound to the Maven `verify` phase only under the
  `mutation` profile, so a whole-codebase mutation run is `./mvnw clean verify -Pmutation`. A plain
  `./mvnw clean verify` — what `scripts/verify.sh` runs — does **not** run PiTest (it was moved out
  of the gate because it took ~7.5 of ~9 minutes and couldn't fail the build). It's deliberately
  informational only: no `mutationThreshold`/`coverageThreshold` is configured, so a low or failing
  mutation score reports but never fails the build on its own — a passing `verify.sh` run says
  nothing about mutation scores. For a fast, scoped check against a single class while writing
  tests, invoke the goal directly: `mvn org.pitest:pitest-maven:
  mutationCoverage -DtargetClasses=<FQCN> -DtargetTests=<FQCN>*`, then read
  `target/pit-reports/**/mutations.csv` directly rather than trusting the summary percentage.
  Adhere to Test-Driven Development (TDD) for bugs.
