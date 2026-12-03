package com.bombom.common.config;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

/**
 * Neon 접속 정보를 Spring 데이터소스 설정으로 바꾼다.
 *
 * <p>Neon은 {@code postgresql://user:pass@host/db?sslmode=require} 형식의 URL을 준다
 * ({@code neon env pull} → {@code .env.local}, 또는 Render 환경 변수). JDBC는 사용자·비밀번호를
 * URL에 넣을 수 없으므로 나눠서 넣는다.
 * <ul>
 *   <li>{@code DATABASE_URL} (pooled) → 앱 쿼리용 {@code spring.datasource.*}</li>
 *   <li>{@code DATABASE_URL_UNPOOLED} (direct) → Flyway 마이그레이션용 {@code spring.flyway.*}</li>
 * </ul>
 *
 * <p>{@code bombom.neon.enabled=true} 인 프로필(local, prod)에서만 동작하고, {@code DATABASE_URL}이 없으면
 * 기존 {@code DB_URL}, {@code DB_USERNAME}, {@code DB_PASSWORD} 설정을 그대로 쓴다.
 * 접속 정보는 로그에 남기지 않는다.
 */
public class NeonDatabaseEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

	static final String ENABLED = "bombom.neon.enabled";
	static final String ENV_FILE = "bombom.neon.env-file";
	static final String POOLED = "DATABASE_URL";
	static final String UNPOOLED = "DATABASE_URL_UNPOOLED";

	@Override
	public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
		if (!environment.getProperty(ENABLED, Boolean.class, false)) {
			return;
		}

		Map<String, String> envFile = readEnvFile(Path.of(environment.getProperty(ENV_FILE, ".env.local")));
		String pooled = firstNonBlank(environment.getProperty(POOLED), envFile.get(POOLED));
		String unpooled = firstNonBlank(environment.getProperty(UNPOOLED), envFile.get(UNPOOLED));
		if (!StringUtils.hasText(pooled)) {
			return;
		}

		Map<String, Object> props = new HashMap<>();
		JdbcConnection app = JdbcConnection.parse(pooled);
		props.put("spring.datasource.url", app.url());
		props.put("spring.datasource.username", app.username());
		props.put("spring.datasource.password", app.password());

		JdbcConnection migration = JdbcConnection.parse(firstNonBlank(unpooled, pooled));
		props.put("spring.flyway.url", migration.url());
		props.put("spring.flyway.user", migration.username());
		props.put("spring.flyway.password", migration.password());

		environment.getPropertySources().addFirst(new MapPropertySource("neonDatabase", props));
	}

	@Override
	public int getOrder() {
		// application.yml·프로필 설정을 읽은 뒤에 실행
		return Ordered.LOWEST_PRECEDENCE;
	}

	/** KEY=VALUE 또는 KEY="VALUE" 형식의 .env 파일을 읽는다. 파일이 없으면 빈 맵. */
	static Map<String, String> readEnvFile(Path path) {
		Map<String, String> values = new HashMap<>();
		if (!Files.isRegularFile(path)) {
			return values;
		}
		List<String> lines;
		try {
			lines = Files.readAllLines(path, StandardCharsets.UTF_8);
		} catch (IOException e) {
			return values;
		}
		for (String line : lines) {
			String trimmed = line.strip();
			int eq = trimmed.indexOf('=');
			if (trimmed.isEmpty() || trimmed.startsWith("#") || eq < 1) {
				continue;
			}
			String key = trimmed.substring(0, eq).strip();
			String value = trimmed.substring(eq + 1).strip();
			if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"")
				|| value.startsWith("'") && value.endsWith("'"))) {
				value = value.substring(1, value.length() - 1);
			}
			values.put(key, value);
		}
		return values;
	}

	private static String firstNonBlank(String first, String second) {
		return StringUtils.hasText(first) ? first : second;
	}

	/** postgresql://user:pass@host[:port]/db?params → JDBC URL + 사용자 + 비밀번호 */
	record JdbcConnection(String url, String username, String password) {

		static JdbcConnection parse(String databaseUrl) {
			URI uri = URI.create(databaseUrl.strip());
			String scheme = uri.getScheme();
			if (!"postgresql".equals(scheme) && !"postgres".equals(scheme)) {
				throw new IllegalStateException("DATABASE_URL 은 postgresql:// 형식이어야 합니다.");
			}
			String userInfo = uri.getRawUserInfo();
			if (userInfo == null || !userInfo.contains(":")) {
				throw new IllegalStateException("DATABASE_URL 에 사용자와 비밀번호가 없습니다.");
			}
			int colon = userInfo.indexOf(':');
			String username = decode(userInfo.substring(0, colon));
			String password = decode(userInfo.substring(colon + 1));

			StringBuilder url = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
			if (uri.getPort() != -1) {
				url.append(':').append(uri.getPort());
			}
			url.append(uri.getRawPath());
			String query = toJdbcQuery(uri.getRawQuery());
			if (!query.isEmpty()) {
				url.append('?').append(query);
			}
			return new JdbcConnection(url.toString(), username, password);
		}

		/** libpq 파라미터 이름을 pgjdbc 이름으로 바꾼다 (channel_binding → channelBinding). sslmode가 없으면 require. */
		private static String toJdbcQuery(String rawQuery) {
			StringBuilder query = new StringBuilder();
			boolean hasSslMode = false;
			if (rawQuery != null) {
				for (String param : rawQuery.split("&")) {
					if (param.isEmpty()) {
						continue;
					}
					String name = param.contains("=") ? param.substring(0, param.indexOf('=')) : param;
					if (name.equals("sslmode")) {
						hasSslMode = true;
					}
					String renamed = name.equals("channel_binding") ? "channelBinding" + param.substring(name.length()) : param;
					if (!query.isEmpty()) {
						query.append('&');
					}
					query.append(renamed);
				}
			}
			if (!hasSslMode) {
				if (!query.isEmpty()) {
					query.append('&');
				}
				query.append("sslmode=require");
			}
			return query.toString();
		}

		private static String decode(String value) {
			return URLDecoder.decode(value, StandardCharsets.UTF_8);
		}
	}
}
