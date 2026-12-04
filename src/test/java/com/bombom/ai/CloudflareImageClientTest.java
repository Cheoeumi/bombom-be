package com.bombom.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class CloudflareImageClientTest {

	@Test
	void 요청_주소의_모델_이름은_슬래시를_그대로_둔다() {
		assertThat(CloudflareImageClient.buildRequestUri("https://api.cloudflare.com/client/v4", "acc123",
			"@cf/black-forest-labs/flux-2-klein-4b").toString())
			.isEqualTo("https://api.cloudflare.com/client/v4/accounts/acc123/ai/run/@cf/black-forest-labs/flux-2-klein-4b");
	}

	@Test
	void 큰_업로드_사진과_768_장면_그림을_512_미만_JPEG로_줄인다() throws IOException {
		List<byte[]> prepared = CloudflareImageClient.prepareReferences(
			List.of(SceneTestImages.png(768, 768), SceneTestImages.png(4000, 3000)));

		assertThat(prepared).hasSize(2);
		for (byte[] image : prepared) {
			assertThat(SceneTestImages.isJpeg(image)).isTrue();
			BufferedImage read = ImageIO.read(new ByteArrayInputStream(image));
			assertThat(Math.max(read.getWidth(), read.getHeight())).isLessThan(512);
		}
		BufferedImage photo = ImageIO.read(new ByteArrayInputStream(prepared.get(1)));
		assertThat(photo.getWidth()).isEqualTo(CloudflareImageClient.REFERENCE_MAX_SIDE);
		assertThat(photo.getHeight()).isEqualTo(375);
	}

	@Test
	void 읽을_수_없는_그림은_빼고_나머지만_보낸다() {
		List<byte[]> prepared = CloudflareImageClient.prepareReferences(
			List.of("not an image".getBytes(), SceneTestImages.png(100, 100)));

		assertThat(prepared).hasSize(1);
	}

	@Test
	void 참고_이미지는_최대_4장() {
		byte[] image = SceneTestImages.png(100, 100);

		List<byte[]> prepared = CloudflareImageClient.prepareReferences(
			List.of(image, image, image, image, image));

		assertThat(prepared).hasSize(4);
	}
}
