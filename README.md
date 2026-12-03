# bombom-be

봄봄 백엔드 서버

## Tech Stack
- Java 21
- Spring Boot 4.2 (Web MVC, Data JPA, Security, Validation)
- PostgreSQL
- Gradle

## 실행 방법

1. PostgreSQL에 `bombom` 데이터베이스를 생성합니다.
2. 필요하면 환경변수로 DB 접속 정보를 지정합니다. (`.env.example` 참고, 기본값: `localhost:5432/bombom`, `postgres`/`postgres`)
3. 실행

```bash
./gradlew bootRun
```

기본 프로필은 `local`이며, 배포 시에는 `SPRING_PROFILES_ACTIVE=prod`로 실행합니다.

헬스 체크: `GET http://localhost:8080/api/health`

## 테스트

```bash
./gradlew test
```

테스트는 H2 인메모리 DB(PostgreSQL 모드)로 실행됩니다.

## 패키지 구조

```
com.cheoeumi.bombom
├── global      # 공통 설정, 공통 엔티티, 예외 처리 등
└── domain      # 도메인별 기능 (controller / service / repository / entity / dto)
```
