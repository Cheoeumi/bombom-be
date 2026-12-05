package com.bombom.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.bombom.ai.TextAiClient.ChatMessage;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class GroqClientTest {

	private static final String OK_BODY = "{\"choices\":[{\"message\":{\"content\":\"{\\\"pages\\\":[]}\"}}]}";
	private static final String RATE_LIMIT_BODY =
		"{\"error\":{\"message\":\"Rate limit reached on tokens per minute (TPM). Please try again in 1.5s.\","
			+ "\"type\":\"tokens\",\"code\":\"rate_limit_exceeded\"}}";

	private HttpServer server;

	@AfterEach
	void stopServer() {
		if (server != null) {
			server.stop(0);
		}
	}

	@Test
	void 사용량_초과_429면_retry_after만큼_기다렸다_다시_보낸다() throws IOException {
		AtomicInteger calls = new AtomicInteger();
		startServer(exchange -> {
			if (calls.incrementAndGet() == 1) {
				exchange.getResponseHeaders().add("retry-after", "2");
				respond(exchange, 429, RATE_LIMIT_BODY);
			} else {
				respond(exchange, 200, OK_BODY);
			}
		});
		RecordingGroqClient client = client();

		String content = client.chat(List.of(new ChatMessage("user", "hi")));

		assertThat(content).isEqualTo("{\"pages\":[]}");
		assertThat(calls.get()).isEqualTo(2);
		assertThat(client.waits).containsExactly(Duration.ofSeconds(2));
	}

	@Test
	void 사용량_초과가_아닌_실패는_기다리지_않고_다시_보낸다() throws IOException {
		AtomicInteger calls = new AtomicInteger();
		startServer(exchange -> {
			calls.incrementAndGet();
			respond(exchange, 500, "{\"error\":{\"message\":\"server error\"}}");
		});
		RecordingGroqClient client = client();

		assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "hi"))))
			.isInstanceOf(AiCallException.class);
		assertThat(calls.get()).isEqualTo(2);
		assertThat(client.waits).isEmpty();
	}

	@Test
	void 마지막_시도의_429_뒤에는_기다리지_않는다() throws IOException {
		startServer(exchange -> respond(exchange, 429, RATE_LIMIT_BODY));
		RecordingGroqClient client = client();

		assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "hi"))))
			.isInstanceOf(AiCallException.class);
		assertThat(client.waits).hasSize(1);
	}

	@Test
	void 기다리는_시간은_retry_after를_따르되_없으면_3초_길면_10초() {
		assertThat(GroqClient.retryDelay(headers("1.5"))).isEqualTo(Duration.ofMillis(1500));
		assertThat(GroqClient.retryDelay(headers("60"))).isEqualTo(GroqClient.MAX_RETRY_DELAY);
		assertThat(GroqClient.retryDelay(headers("abc"))).isEqualTo(GroqClient.DEFAULT_RETRY_DELAY);
		assertThat(GroqClient.retryDelay(headers("0"))).isEqualTo(GroqClient.DEFAULT_RETRY_DELAY);
		assertThat(GroqClient.retryDelay(new HttpHeaders())).isEqualTo(GroqClient.DEFAULT_RETRY_DELAY);
		assertThat(GroqClient.retryDelay(null)).isEqualTo(GroqClient.DEFAULT_RETRY_DELAY);
	}

	@Test
	void 오류_메시지는_error_message만_꺼낸다() {
		assertThat(GroqClient.errorMessage(RATE_LIMIT_BODY)).startsWith("Rate limit reached");
		assertThat(GroqClient.errorMessage("not json")).isEmpty();
		assertThat(GroqClient.errorMessage("")).isEmpty();
		assertThat(GroqClient.errorMessage("{\"error\":{\"message\":\"" + "가".repeat(400) + "\"}}")).hasSize(300);
	}

	private RecordingGroqClient client() {
		String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
		return new RecordingGroqClient(new AiProperties(false,
			new AiProperties.Groq(baseUrl, "test-key", "test-model", Duration.ofSeconds(5), 0.2), null));
	}

	private void startServer(Handler handler) throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/chat/completions", exchange -> {
			exchange.getRequestBody().readAllBytes();
			handler.handle(exchange);
		});
		server.start();
	}

	private static void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private static HttpHeaders headers(String retryAfter) {
		HttpHeaders headers = new HttpHeaders();
		headers.add(HttpHeaders.RETRY_AFTER, retryAfter);
		return headers;
	}

	private interface Handler {
		void handle(HttpExchange exchange) throws IOException;
	}

	/** 실제로 잠들지 않고 기다린 시간만 기록한다. */
	private static class RecordingGroqClient extends GroqClient {

		final List<Duration> waits = new ArrayList<>();

		RecordingGroqClient(AiProperties properties) {
			super(properties);
		}

		@Override
		void waitBeforeRetry(Duration delay) {
			waits.add(delay);
		}
	}
}
