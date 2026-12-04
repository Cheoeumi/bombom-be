# 빌드: Gradle로 실행 가능한 jar 생성
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon -q > /dev/null 2>&1 || true

COPY src src
RUN ./gradlew bootJar --no-daemon -x test

# 실행: JRE만 포함한 작은 이미지
# Render 무료 서버(CPU 0.15)는 잠들었다 깨어날 때 시작에 2분 가까이 걸려서 시작 시간을 줄인다 (#61)
FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /app/build/libs/*-SNAPSHOT.jar app.jar
# jar를 풀어 두면 실행할 때 압축된 jar 안을 뒤지지 않아 클래스를 더 빨리 읽는다
RUN java -Djarmode=tools -jar app.jar extract --destination extracted && rm app.jar
WORKDIR /app/extracted

# TieredStopAtLevel=1: 시작할 때 무거운 JIT 최적화(C2)에 적은 CPU를 쓰지 않게 한다
ENV SPRING_PROFILES_ACTIVE=prod \
    TZ=Asia/Seoul \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1"

# CDS 학습 실행: 스프링 설정까지만 띄웠다가 바로 끝내고, 그동안 읽은 클래스를 app.jsa 로 저장한다.
# 빌드 중에는 DB가 없으므로 DB에 연결하는 Flyway·스키마 검사를 끄고 가짜 주소를 준다 (연결은 하지 않음).
# DB에 묻지 않으면 Hibernate가 DB 종류를 알 수 없으므로 PostgreSQL dialect를 직접 알려 준다 (#64).
RUN java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
    -Dspring.datasource.url=jdbc:postgresql://127.0.0.1:1/cds \
    -Dspring.datasource.username=cds -Dspring.datasource.password=cds \
    -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
    -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
    -Dspring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect \
    -jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-jar", "app.jar"]
