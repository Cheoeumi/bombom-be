# bombom-be

봄봄 백엔드 서버

## Tech Stack
- Java 21
- Spring Boot 4.2 (Web MVC, Data JPA, Security, Validation)
- PostgreSQL
- Gradle

## 실행 방법

### Neon DB 사용 (기본)

1. Neon CLI 설치 후 로그인: `npm i -g neon`, `neon login`
2. 프로젝트 루트에서 접속 정보 받기: `neon env pull` → `.env.local` (커밋하지 않는 파일)
3. 실행 (테이블은 Flyway가 `db/migration`의 SQL로 만듭니다)

로컬 설정은 `application.yml`의 `local` 프로필 부분에 있어 별도 파일 없이 실행됩니다. 개인 설정이 더 필요하면 `application-local.yml`(커밋하지 않음)을 만들어 덮어쓰세요.

```bash
./gradlew bootRun
```

- 앱 쿼리는 pooled `DATABASE_URL`, Flyway 마이그레이션은 direct `DATABASE_URL_UNPOOLED`를 씁니다 (`NeonDatabaseEnvironmentPostProcessor`).
- 배포(Render)에서는 환경 변수 `DATABASE_URL`, `DATABASE_URL_UNPOOLED`만 넣으면 됩니다.

### 로컬 PostgreSQL 사용

`DATABASE_URL`이 없으면 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`(기본 `localhost:5432/bombom`)로 접속합니다.

기본 프로필은 `local`이며, 배포 시에는 `SPRING_PROFILES_ACTIVE=prod`로 실행합니다.

헬스 체크: `GET http://localhost:8080/api/health`

## 테스트

```bash
./gradlew test
```

테스트는 `test` 프로필(`application-test.yml`)로 H2 인메모리 DB(PostgreSQL 모드)에서 실행됩니다.

## 로그인

세션 쿠키 방식입니다. 회원가입 전까지는 서버 시작 시 만들어지는 관리자 계정으로 로그인합니다.
- 로컬: 기본값 `admin123@example.com` / `123` (`ADMIN_EMAIL`, `ADMIN_PASSWORD`로 변경 가능)
- 배포(prod): 기본값 없음. 환경 변수 `ADMIN_EMAIL`, `ADMIN_PASSWORD`를 넣었을 때만 만듭니다
요청 예시는 `http/auth.http`에 있습니다.

## 패키지 구조

```
com.bombom
├── auth      로그인·로그아웃, 사용자
└── common    예외 처리, 응답 형식, 설정
```
