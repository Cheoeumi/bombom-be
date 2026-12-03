package com.bombom.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import com.bombom.common.config.NeonDatabaseEnvironmentPostProcessor.JdbcConnection;

class NeonDatabaseEnvironmentPostProcessorTest {

	private final NeonDatabaseEnvironmentPostProcessor processor = new NeonDatabaseEnvironmentPostProcessor();

	@Test
	void Neon_URL을_JDBC_URL과_사용자_비밀번호로_나눈다() {
		JdbcConnection connection = JdbcConnection.parse(
			"postgresql://neondb_owner:p%40ss@ep-x-pooler.ap-southeast-1.aws.neon.tech/neondb?channel_binding=require&sslmode=require");

		assertThat(connection.url()).isEqualTo(
			"jdbc:postgresql://ep-x-pooler.ap-southeast-1.aws.neon.tech/neondb?channelBinding=require&sslmode=require");
		assertThat(connection.username()).isEqualTo("neondb_owner");
		assertThat(connection.password()).isEqualTo("p@ss");
	}

	@Test
	void sslmode가_없으면_require를_붙인다() {
		JdbcConnection connection = JdbcConnection.parse("postgres://u:p@host:5433/db");

		assertThat(connection.url()).isEqualTo("jdbc:postgresql://host:5433/db?sslmode=require");
	}

	@Test
	void postgresql_형식이_아니면_실패한다() {
		assertThatThrownBy(() -> JdbcConnection.parse("mysql://u:p@host/db"))
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void env_파일에서_pooled는_데이터소스로_unpooled는_Flyway로_넣는다(@TempDir Path dir) throws IOException {
		Path envFile = dir.resolve(".env.local");
		Files.writeString(envFile, """
			# neon env pull
			DATABASE_URL="postgresql://u:p@ep-x-pooler.neon.tech/neondb?sslmode=require"
			DATABASE_URL_UNPOOLED="postgresql://u:p@ep-x.neon.tech/neondb?sslmode=require"
			""");
		MockEnvironment environment = new MockEnvironment()
			.withProperty("bombom.neon.enabled", "true")
			.withProperty("bombom.neon.env-file", envFile.toString());

		processor.postProcessEnvironment(environment, new SpringApplication());

		assertThat(environment.getProperty("spring.datasource.url"))
			.isEqualTo("jdbc:postgresql://ep-x-pooler.neon.tech/neondb?sslmode=require");
		assertThat(environment.getProperty("spring.flyway.url"))
			.isEqualTo("jdbc:postgresql://ep-x.neon.tech/neondb?sslmode=require");
		assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("u");
	}

	@Test
	void 꺼져_있으면_아무것도_바꾸지_않는다(@TempDir Path dir) throws IOException {
		Path envFile = dir.resolve(".env.local");
		Files.writeString(envFile, "DATABASE_URL=postgresql://u:p@host/db\n");
		MockEnvironment environment = new MockEnvironment()
			.withProperty("bombom.neon.env-file", envFile.toString());

		processor.postProcessEnvironment(environment, new SpringApplication());

		assertThat(environment.getProperty("spring.datasource.url")).isNull();
	}
}
