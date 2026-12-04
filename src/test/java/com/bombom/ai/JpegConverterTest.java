package com.bombom.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class JpegConverterTest {

	@Test
	void PNG를_같은_크기의_JPEG로_바꾼다() throws IOException {
		byte[] jpeg = JpegConverter.toJpeg(SceneTestImages.png(768, 768));

		assertThat(SceneTestImages.isJpeg(jpeg)).isTrue();
		BufferedImage read = ImageIO.read(new ByteArrayInputStream(jpeg));
		assertThat(read.getWidth()).isEqualTo(768);
		assertThat(read.getHeight()).isEqualTo(768);
	}

	@Test
	void 긴_변이_최대값을_넘으면_비율을_유지하며_줄인다() throws IOException {
		byte[] jpeg = JpegConverter.toJpeg(SceneTestImages.png(2000, 1000), 500);

		BufferedImage read = ImageIO.read(new ByteArrayInputStream(jpeg));
		assertThat(read.getWidth()).isEqualTo(500);
		assertThat(read.getHeight()).isEqualTo(250);
	}

	@Test
	void 최대값보다_작으면_크기는_그대로_둔다() throws IOException {
		byte[] jpeg = JpegConverter.toJpeg(SceneTestImages.png(300, 200), 500);

		BufferedImage read = ImageIO.read(new ByteArrayInputStream(jpeg));
		assertThat(read.getWidth()).isEqualTo(300);
		assertThat(read.getHeight()).isEqualTo(200);
	}

	@Test
	void 그림이_아니면_AiCallException() {
		assertThatThrownBy(() -> JpegConverter.toJpeg("not an image".getBytes()))
			.isInstanceOf(AiCallException.class);
	}
}
