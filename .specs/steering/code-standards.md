# Steering — Code standards

Index only. The linked sources are authoritative; don't restate them here.

| Topic | Source |
|---|---|
| Gates | spec-rules §7; for people, `CLAUDE.md` `## Gates` |
| Formatting | `.editorconfig:1-15` |
| Compiler warnings, Java and Maven floor, dependency convergence, no SNAPSHOT deps | `pom.xml:82`, `pom.xml:186-198` |
| Architecture rules (enforced) | `services/post-service/src/test/java/org/poc/newsfeed/post/ArchitectureTest.java`, `services/post-service/src/test/resources/archunit.properties:1` |
| Java: `final` locals, constructor injection, records for values, `@ConfigurationProperties` over `@Value` | convention, `services/post-service/src/main/java/org/poc/newsfeed/post/PostServiceApplication.java:7` scans for the properties |
| Tests: TDD, `should_doX_when_Y`, `*Test` in surefire and `*IT` in failsafe, jqwik property tests, Postgres in Testcontainers | `docs/superpowers/specs/2026-12-30-news-feed-design.md:379-381`, `pom.xml:90-95` |
| Coverage | JaCoCo line ≥ 85% per module, unit + IT: `pom.xml:162-168` |
| CI | `.github/workflows/ci.yml:29`, `.github/workflows/ci.yml:51-52` |
| Known limits taken on purpose | a `shortcut: <limit>, <upgrade trigger>` comment |
| Commits | Conventional Commits, scopes `contracts`, `post-service`, `timeline-service`, `edge`, `releases`, `build`; release-please derives versions from them (`release-please-config.json`) |
