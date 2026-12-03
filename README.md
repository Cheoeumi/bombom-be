# bombom-be

봄봄 백엔드 서버

## Tech Stack
- Java 21
- Spring Boot 4.2 (Web MVC, Data JPA, Security, Validation)
- PostgreSQL
- Gradle

## 실행 방법

1. PostgreSQL에 `bombom` 데이터베이스를 생성합니다.
2. 필요하면 환경변수로 DB 접속 정보를 지정합니다. (`.env.example` 참고, 기본값 `localhost:5432/bombom`, `postgres`/`postgres`)
3. 실행 (테이블은 Flyway가 `db/migration`의 SQL로 만듭니다)

로컬 설정은 `application.yml`의 `local` 프로필 부분에 있어 별도 파일 없이 실행됩니다. 개인 설정이 더 필요하면 `application-local.yml`(커밋하지 않음)을 만들어 덮어쓰세요.

```bash
./gradlew bootRun
```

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
