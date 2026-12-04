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
	void 그림이_아니면_AiCallException() {
		assertThatThrownBy(() -> JpegConverter.toJpeg("not an image".getBytes()))
			.isInstanceOf(AiCallException.class);
	}
}
