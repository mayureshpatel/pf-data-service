## Ticket
<!-- PF-XXX: one-line description. Write "None" for work without a ticket. -->

## Companion PR
<!-- Link the matching pf-ui PR when the change spans both repos, otherwise "None". -->

## What changed
<!-- Short bullets a reviewer needs: the changes, not a file list. -->

## Why
<!-- The problem, the approach chosen, and alternatives rejected. -->

## Verification
<!-- Tick what you ran and add the evidence: test counts, CI run, live check. Mark items that don't apply "N/A" instead of ticking them. -->
- [ ] `./scripts/verify.sh` passes locally
- [ ] Acceptance criteria from the ticket are met

### Backend checks
- [ ] Database: schema changes are in a new Flyway migration; no applied migration was edited
- [ ] Contract: if a DTO or endpoint changed, the pf-ui API types are regenerated (companion PR linked above)
- [ ] Architecture docs: if a controller, service, repository or migration was added, removed or significantly changed, `docs/technical/` is updated
- [ ] Static analysis: Checkstyle (runs in every build) and `./mvnw pmd:check` pass

## Policy
- [ ] No comments in code (only tool directives are allowed)
- [ ] No co-author trailers in any commit
- [ ] No mention of AI tools or models in commits, the title or this description
