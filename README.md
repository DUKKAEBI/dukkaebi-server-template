# dukkaebi-server-template

두깨비의 Spring MVC 서비스용 초기 프로젝트입니다. Java 21, Gradle Wrapper, PostgreSQL/JPA와 Flyway, 입력 검증, 공통 API 응답, Actuator, Spotless와 ArchUnit을 포함합니다. 컨트롤러는 `ApiResponse`로 성공 응답을 만들고 `GlobalExceptionHandler`가 실패 응답을 구성합니다. 생성·수정 시각을 기록할 JPA 엔티티는 `BaseEntity`를 상속합니다. `dukkaebi-auth-service`에서 인증과 사용자 프로필을 함께 관리합니다. [SecurityConfig](src/main/java/com/ducami/template/infra/security/config/SecurityConfig.java)가 공통 JWT 검증기와 오류 응답을 필터 체인에 연결합니다. [PathConfig](src/main/java/com/ducami/template/infra/security/config/PathConfig.java)에서 HTTP 메서드별 공개 경로와 역할을 지정합니다. 나머지 경로는 로그인해야 합니다.

## 서비스 생성

JDK 21과 Copier 9.19.1을 준비합니다. 예를 들어 `pipx install copier==9.19.1`로 설치한 뒤 `copier --version`을 확인합니다. 서비스 빌드와 실행에는 Copier가 필요하지 않습니다.

템플릿 레포에서 실행합니다. 아래 예시는 형제 디렉터리 `../dukkaebi-notice-service`에 독립 Git 레포를 만듭니다. 서비스명은 소문자 영문으로 지정합니다.

```bash
./scripts/new-service.sh notice 8085
```

RabbitMQ를 쓰는 서비스는 `--with amqp`, 다른 서비스에 HTTP 요청을 보내는 서비스는 `--with restclient`를 지정합니다. 둘 다 쓰면 `--with amqp,restclient`입니다. `--with amqp`는 `common-rabbitmq`를 추가하고 `.env.example`에 `rabbitmq` 프로필을 지정합니다. 트랜잭션 안에서 `EventSchema` 구현체를 Spring 이벤트로 발행하면 공통 리스너가 커밋 후 RabbitMQ로 전송합니다. `--out <디렉터리>`로 서비스 레포를 만들 상위 디렉터리를 정할 수 있습니다.

생성 기준은 체크아웃한 **커밋**입니다. 생성기는 서비스 이름을 적용한 뒤 Gradle Wrapper로 Java 소스를 포맷합니다. 생성 단계부터 JDK 21을 사용하고, 첫 실행 시 Gradle과 플러그인을 내려받을 수 있어야 합니다. 생성물의 `.dukkaebi-template`에 원본 커밋, 서비스명, 포트, 선택 기능이 기록됩니다. 첫 서비스 커밋에 이 파일을 함께 넣어야 이후에도 같은 조건으로 변경분을 구할 수 있습니다.

생성한 레포에서 `./gradlew check bootJar`를 실행하면 `build/libs/app.jar`가 생성됩니다. 로컬 실행 시 `.env.example`을 `.env`로 복사해 서비스 DB 계정에 맞게 채우고 `./scripts/run-local.sh`를 실행합니다. 새 서비스의 DB와 계정은 인프라 레포에서 생성합니다.

생성한 서비스는 JWT 검증 후 Redis에서 로그인 폐기와 역할 변경을 확인합니다. `REDIS_USERNAME=reader`를 사용하고 `REDIS_PASSWORD`에 인프라의 `REDIS_READER_PASSWORD`를 지정합니다. 로컬 기본 주소는 `localhost:16379`입니다.

## 공통 라이브러리

같은 상위 폴더의 `dukkaebi-common`을 Gradle이 찾아 사용합니다. 다른 위치의 소스를 쓰려면 `DUKKAEBI_COMMON_DIR`에 경로를 지정합니다. 독립 빌드는 GitHub Packages의 공통 모듈 버전을 사용하며, 패키지 읽기 권한이 있는 `GITHUB_ACTOR`와 `GITHUB_TOKEN`이 필요합니다.

Docker 이미지 빌드도 GitHub Packages에서 공통 모듈을 받습니다. 두 환경변수를 설정한 뒤 빌드 시크릿으로 전달합니다.

```bash
docker build --secret id=GITHUB_ACTOR --secret id=GITHUB_TOKEN -t dukkaebi-notice-service .
```

## 공통 설정 업데이트

새 서비스는 생성 시 Copier가 `.gitignore`, `.dockerignore`, `renovate.json`을 적용합니다. `.copier-answers.yml`에는 공개 템플릿 URL과 기준 커밋이 들어갑니다. 이 파일을 커밋하세요. 공통 파일은 템플릿 루트에서 한 번만 편집합니다. `service-config/`의 Jinja 파일이 각 원본을 읽습니다.

Auth, Gateway, Problem, Submission에도 동일한 세 파일만 적용합니다. Java 코드, 포맷 규칙, 빌드, CI, 환경 변수는 서비스가 관리합니다. 새 템플릿을 먼저 병합하고, 기준 커밋이 원격에 남도록 생성에 사용한 브랜치는 merge commit으로 병합하세요.

서비스의 작업 트리가 깨끗할 때 별도 브랜치에서 실행합니다.

```bash
git switch -c chore/update-service-config
copier update --defaults --vcs-ref=main
git status --short
git diff --check
git diff
```

업데이트는 직접 실행합니다. 충돌이 생기면 기존 서비스 설정을 확인해 해결하고, 예상한 설정 파일과 기준 파일만 바뀌었는지 확인합니다. 정확한 버전을 고정하려면 `main` 자리에 검토한 템플릿 커밋 SHA를 지정합니다. 템플릿에 실행 작업이 없으므로 `--trust`가 필요 없습니다.

## Renovate 운영

일반 업데이트는 한국 시간 월요일 0시부터 9시 전까지 처리합니다. 저장소별 일반 PR은 최대 두 개이고 병합은 사람이 합니다. Spring과 메이저 버전 변경은 Dependency Dashboard에서 먼저 승인합니다. GitHub Actions와 Gradle의 일반 업데이트는 각각 모아서 검토합니다.

Common 소비자는 `gradle.properties`의 `commonVersion`을 공개 저장소의 `v숫자.숫자.숫자` 태그와 비교합니다. Common은 요일 제한 없이 확인하고 패키지별 중복 제안은 끕니다. 태그가 패키지 게시보다 먼저 보일 수 있으므로 [게시 결과](https://github.com/DUKKAEBI/dukkaebi-common/actions)와 소비 서비스 CI를 확인한 뒤 병합하세요. 기존 Gradle 빌드의 GitHub Packages 인증은 유지합니다.

## 기존 서비스에 템플릿 변경 반영

`template-diff.sh`는 Copier 담당 파일을 제외합니다. `.dukkaebi-template`은 서비스 소스 생성 기준이고 `.copier-answers.yml`은 설정 동기화 기준입니다.

공통 구현은 `gradle.properties`의 `commonVersion`을 올려 반영합니다. 초기 구조나 실행 도구의 변경은 템플릿 패치로 적용할 수 있습니다. `template-diff.sh`는 그 서비스의 이름·포트·옵션으로 예전 커밋과 새 커밋을 각각 생성해 두 결과 사이의 Git 패치를 출력합니다. 서비스 작업 디렉터리는 읽기만 합니다.

템플릿 레포에서 다음을 실행합니다. 마지막 인자로 반영할 태그 또는 커밋을 지정할 수 있고, 생략하면 템플릿의 현재 커밋을 사용합니다.

```bash
./scripts/template-diff.sh ../dukkaebi-notice-service > /tmp/notice-template.patch
git -C ../dukkaebi-notice-service apply --stat -p2 /tmp/notice-template.patch
git -C ../dukkaebi-notice-service apply --check -p2 /tmp/notice-template.patch
```

패치가 비어 있으면 이미 그 커밋을 사용 중입니다. 확인을 통과하면 서비스의 작업 브랜치에서 `git apply -p2 /tmp/notice-template.patch`를 실행하고 변경분과 테스트 결과를 같은 PR에서 리뷰합니다. 같은 줄을 서비스에서도 편집해 검사가 실패하면 패치를 보고 두 변경을 합칩니다. 이때 `.dukkaebi-template`의 기준 커밋도 함께 반영합니다.

기존 서비스를 공통 모듈로 옮길 때는 `ApiResponse`와 `DomainException`의 import를 갱신하고 서비스 고유 오류 코드를 유지합니다.

기존 Problem과 Submission 초안은 버전 기록을 도입하기 전에 만든 레포입니다. 처음 한 번은 해당 서비스명·포트·옵션으로 현재 템플릿을 임시 경로에 생성해 공통 파일을 대조합니다. 서비스별 코드와 마이그레이션을 보존하면서 공통 변경을 검토한 뒤 그 생성물의 `.dukkaebi-template`를 함께 커밋하면 다음부터 같은 절차를 쓸 수 있습니다. 기존 API에 공통 응답을 적용할 때는 서비스 간 HTTP 클라이언트와 프런트엔드도 성공 본문의 `data`, 오류의 `error.code`와 `error.message`를 읽도록 함께 수정합니다. Gateway는 별도 WebFlux 프로젝트입니다.

## 템플릿 변경 검증

`./gradlew check bootJar`는 템플릿 자체의 스타일·테스트·빌드를 검사합니다. `./scripts/test-template.sh`와 GitHub Actions의 템플릿 검증은 서비스명과 선택 의존성을 적용한 생성물도 검사합니다. 생성기 검증에는 릴리스할 변경이 들어 있는 Git 커밋을 사용합니다.

패키지 구조, 서비스 간 통신과 오류 형식은 [서비스 컨벤션](docs/CONVENTIONS.md)에 있습니다.
