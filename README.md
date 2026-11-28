# dukkaebi-spring-template

Dukkaebi 폴리레포 MSA의 **기준 Spring 템플릿** (Java 21 · Spring Boot 4.0.10 · Spring Cloud 2025.1.5 · Gradle 9 Kotlin DSL).

- `docs/CONVENTIONS.md` — 헥사고날 구조, 의존 규칙, 네이밍, 에러 응답, 이벤트/설정 컨벤션
- `HexagonalArchitectureTest` — 위 규칙을 ArchUnit으로 강제 (`./gradlew build`에 포함)
- `scripts/new-service.sh <service> <port> [--with amqp,restclient]` — 서비스 저장소 생성 (로컬 `git init`만)
- 공통 설정: 보안 베이스라인(SecurityConfig), 공통 에러 응답(`GlobalExceptionHandler`), Flyway, Actuator, graceful shutdown, `.env.example` + `scripts/run-local.sh`

```bash
./gradlew build
```
