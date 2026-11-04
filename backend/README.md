# Backend (planned)

This folder is reserved for the Spring Boot 3 / Java 21 REST API. It is
**empty on purpose** during the initialisation phase: no source code, build
file or endpoint exists yet.

## Target stack

- Java 21, Spring Boot 3
- Spring Web, Validation, Actuator
- Spring Data JPA + PostgreSQL driver
- Spring AI with Ollama (`bge-m3`, 1024-dimensional embeddings)
- Springdoc OpenAPI / Swagger UI
- Flyway for schema migrations
- JUnit 5, Mockito, Testcontainers

## Planned structure

```text
backend/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/smartdup/
    │   │   ├── config/
    │   │   ├── common/
    │   │   ├── customer/
    │   │   ├── product/
    │   │   ├── record/
    │   │   ├── embedding/
    │   │   ├── similarity/
    │   │   ├── review/
    │   │   └── api/
    │   └── resources/
    │       ├── application.yml
    │       └── db/migration/
    └── test/java/com/smartdup/
```

The package boundaries and data flow are described in
[`../docs/architecture.md`](../docs/architecture.md).

## Current phase

Not implemented. The next step is a minimal Spring Boot skeleton with:

1. `GET /actuator/health`
2. PostgreSQL connectivity
3. OpenAPI UI
4. A failing-first test setup

No business logic should be added before that foundation is verified.
