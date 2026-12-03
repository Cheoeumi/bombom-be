package com.bombom.image;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * 실제 Tomcat 의 multipart 한도(spring.servlet.multipart) 확인.
 * MockMvc 는 multipart 한도를 적용하지 않으므로 실제 서버로 요청한다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImageUploadSizeLimitTest {

	private static final String BOUNDARY = "----bombomTestBoundary";

	@LocalServerPort
	int port;

	private final HttpClient client = HttpClient.newHttpClient();

	@Test
	void 정확히_1MB_파일은_서버_한도에_걸리지_않고_201() throws Exception {
		HttpResponse<String> response = upload(login(), ImageServiceTest.jpegBytes(1_048_576));

		assertThat(response.statusCode()).isEqualTo(201);
		assertThat(response.body()).contains("\"imageId\"");
	}

	@Test
	void multipart_한도를_넘는_요청은_400_IMAGE_INVALID() throws Exception {
		HttpResponse<String> response = upload(login(), ImageServiceTest.jpegBytes(1_500_000));

		assertThat(response.statusCode()).isEqualTo(400);
		assertThat(response.body()).contains("\"code\":\"IMAGE_INVALID\"");
	}

	private String login() throws Exception {
		HttpRequest request = HttpRequest.newBuilder(uri("/api/auth/login"))
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"admin123@example.com\",\"password\":\"123\"}"))
			.build();
		HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).isEqualTo(200);
		String setCookie = response.headers().firstValue("Set-Cookie").orElseThrow();
		return setCookie.split(";", 2)[0];
	}

	private HttpResponse<String> upload(String cookie, byte[] data) throws Exception {
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		body.write(("--" + BOUNDARY + "\r\n"
			+ "Content-Disposition: form-data; name=\"file\"; filename=\"place.jpg\"\r\n"
			+ "Content-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		body.write(data);
		body.write(("\r\n--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));

		HttpRequest request = HttpRequest.newBuilder(uri("/api/uploads"))
			.header("Cookie", cookie)
			.header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
			.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
			.build();
		return client.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}
}
