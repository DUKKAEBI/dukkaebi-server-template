# Dukkaebi 서비스 컨벤션 / 아키텍처 (헥사고날)

> 이 문서의 규칙 중 **구조 규칙은 ArchUnit(`HexagonalArchitectureTest`)이 `./gradlew build`에서 강제**한다.
> Spring MVC 서비스는 `dukkaebi-spring-template`에서 `scripts/new-service.sh`로 생성한다.

## 1. 저장소 / 버전
- 폴리레포: 서비스 1개 = 저장소 1개. 공통 *비즈니스* 코드는 공유하지 않는다 (공통 스타터는 중복이 확인된 뒤 분리).
- 버전은 `gradle.properties`에서만 관리: Java 21 (Temurin), Spring Boot 4.0.10, Spring Cloud 2025.1.5, Gradle 9.x(wrapper), Kotlin DSL, Jar.
- 패키지는 `com.ducami.<service>`를 사용한다. 예를 들어 문제 서비스의 루트는 `com.ducami.problem`이다.
- 문자셋 UTF-8, 시간은 UTC로 저장.

## 2. 패키지 구조
```
com.ducami.<service>
├─ <Service>Application
├─ config/                     # Spring 설정(보안, 메시징 토폴로지 등). 아무도 config를 참조하지 않는다.
├─ domain/                     # 순수 Java. Spring/JPA/Jackson 금지
│  ├─ model/                   # Aggregate, VO (예: User, UserId, Email)
│  ├─ event/                   # *Event record
│  └─ exception/               # DomainException 계열
├─ application/
│  ├─ port/in/                 # *UseCase(쓰기) / *Query(읽기) + Command/Result record
│  ├─ port/out/                # 유스케이스가 외부에 요청하는 기능별 *Port
│  └─ service/                 # *Service (UseCase 구현). @Transactional은 여기에만
└─ adapter/
   ├─ in/web/                  # *Controller, 요청/응답 DTO, GlobalExceptionHandler
   ├─ in/messaging/            # *Listener
   ├─ out/persistence/         # *JpaEntity, *JpaRepository, *PersistenceAdapter, mapper
   ├─ out/client/              # HTTP 클라이언트와 해당 포트 구현
   └─ out/messaging/           # *EventPublisher -> Publish*Port 구현
```

## 3. 의존 규칙 (ArchUnit 강제)
| 규칙 | 설명 |
|---|---|
| domain → 아무것도 모름 | `application`, `adapter`, `config`, Spring, jakarta, Hibernate, Jackson 의존 금지 |
| application → domain + port만 | `adapter`, `config` 금지. Spring web/http/data/amqp/jdbc, JPA 금지 (`@Service`, `@Transactional`만 허용) |
| adapter.in → port.in만 | `adapter.out`, `application.service`, `port.out` 직접 의존 금지 |
| adapter.out → port.out 구현 | `adapter.in`, `application.service`, `port.in` 의존 금지 |
| 네이밍 | port.in: `*UseCase`/`*Query`(interface), port.out: `*Port`(interface), service: `*Service`, event: `*Event`, controller: `*Controller`(adapter.in.web), JPA 엔티티: `*JpaEntity`(adapter.out.persistence) |
| `@Transactional` | `application.service`에서만 |

## 4. 변환 / DTO

웹 요청 record가 `toCommand()`로 입력을 변환하고, 웹 응답 record가 `from(Result)`로 결과를 변환한다. 예를 들어 문제 등록 컨트롤러는 `request.toCommand()`를 유스케이스에 전달한다. 입력 포트의 Command와 Result는 Java 타입만 사용한다. ID 하나만 받는 조회는 ID를 직접 인자로 받는다.

출력 포트는 호출하는 유스케이스에서 필요한 기능을 기준으로 묶는다. 문제를 불러오는 `LoadProblemPort`, 채점 작업을 요청하는 `RequestJudgingPort`처럼 이름을 짓는다. 조회와 저장을 따로 쓰는 유스케이스들이 있다면 각각 포트를 두고, 영속성 어댑터 하나가 두 포트를 구현할 수 있다. JPA 엔티티와 도메인 모델의 변환은 그 어댑터가 맡는다.

## 5. 예외 / 에러 응답
- 각 서비스는 도메인별 enum에 `StatusCode`를 구현한다. `getCode()`는 안정된 코드(보통 enum의 `name()`), `getStatus()`는 HTTP 상태를 나타내는 정수, `getMessage()`는 사용자에게 보여줄 문장을 반환한다. 도메인 패키지는 Spring 타입을 참조하지 않는다.
- 예를 들어 중복 등록을 표현하는 `ProblemStatusCode.PROBLEM_ALREADY_EXISTS`를 정의한 서비스는 `throw new DomainException(ProblemStatusCode.PROBLEM_ALREADY_EXISTS)`로 409를 응답한다. 기존 `NotFoundException(code, message)`과 `InvalidInputException(code, message)`도 각각 404와 400으로 처리한다.
- `adapter.in.web.GlobalExceptionHandler`가 공통 응답으로 변환: `{"code": "...", "message": "..."}`.
- 에러 코드는 서비스별로 관리 (`USER_NOT_FOUND`, `INVALID_INPUT` …), 형식만 통일. 검증 실패 = `INVALID_INPUT`.
- Spring MVC가 결정한 HTTP 상태와 헤더를 보존한다. 지원하지 않는 메서드는 405와 `Allow` 헤더, 지원하지 않는 요청 미디어 타입은 415로 응답한다. 처리하지 못한 예외는 서버에 기록하고 사용자에게는 `INTERNAL_ERROR`와 공통 안내 문구를 보낸다.

## 6. API
- 경로 `/api/v1/<resources>` (복수형, kebab-case). 생성 201, 조회 200, 없음 404, 검증 실패 400.
- 게이트웨이 라우팅: `/api/v1/users/**`→user(8081), `/api/v1/submissions/**`→submission(8082), `/api/v1/problems/**`→problem(8083).

## 7. 서비스 간 통신
- 동기 HTTP 호출은 출력 포트를 구현하는 `out/client` 어댑터에서 `RestClient`로 처리한다. 서비스 간 참조에는 `userId` 같은 식별자를 사용한다.
- 비동기(RabbitMQ): exchange `dukkaebi.events`(topic), routing key `<aggregate>.<past-verb>` (`submission.created`, `user.updated`, `judge.completed`), queue `<consumer-service>.<routing-key>` (예: `problem-service.submission.created`). 메시지는 JSON, 소비자는 자기 쪽 DTO로 역직렬화(타입 헤더에 의존하지 않음). 이후 DLQ/Outbox 도입.

## 8. 설정 / 비밀
- 서비스 전용 설정값은 사용하는 어댑터 곁에 `@ConfigurationProperties`를 붙인 `*Properties` record로 묶는다. 예를 들어 사용자 서비스 주소는 HTTP 어댑터의 `UserClientProperties`가 받는다. 메인 클래스의 `@ConfigurationPropertiesScan`이 하위 패키지를 검색한다.
- 생성 시각이나 마감 시각을 판단하는 서비스는 생성자로 `Clock`을 받고 `clock.instant()`를 사용한다. `ClockConfig`는 UTC 시계를 제공하며 테스트에서는 `Clock.fixed(...)`로 경곗값을 재현한다.
- `application.yml`(공통), `application-local.yml`, `-dev`, `-prod`. 기본 프로필은 `local`.
- 비밀값(DB 비밀번호, RabbitMQ 계정, JWT 키)은 **환경변수만**, 기본값 없음. 저장소에는 `.env.example`만 커밋, `.env`는 git 제외.
- Spring은 `.env`를 자동으로 읽지 않는다 → `scripts/run-local.sh`(export 후 bootRun) 또는 IDE/Compose로 주입.
- 환경변수: `SERVER_PORT, DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD, RABBITMQ_HOST, RABBITMQ_PORT, RABBITMQ_USER, RABBITMQ_PASSWORD`.
- DB: 서비스당 database+계정 1개 (`user_db/user_svc`, `problem_db/problem_svc`, `submission_db/submission_svc`). 스키마 변경은 Flyway(`db/migration/V<n>__<desc>.sql`)만, `ddl-auto: validate`.

## 9. 코드 스타일 / Git
- Google Java Format (Spotless): `./gradlew spotlessApply`, CI는 `spotlessCheck`. `.editorconfig` 참고.
- 브랜치: `main`, `develop`, `feat/{issue}-{desc}`, `fix/{issue}-{desc}`, `chore/{desc}`. 커밋: Conventional Commits. PR은 최소 1명 리뷰, Squash merge.
- 테스트: domain=순수 단위 테스트, application=포트 mock, adapter=slice/통합(Testcontainers 도입 예정), 구조=ArchUnit.
- 테스트 클래스 이름은 `*Test`, 동작 테스트 메서드 이름은 `대상_조건_기대결과` 순서로 작성한다. 예를 들어 잘못된 JSON 요청은 HTTP 400과 응답의 `INVALID_INPUT` 코드를 함께 검증한다.

## 10. 새 서비스 만들기
```bash
scripts/new-service.sh catalog 8084 --with amqp
```
