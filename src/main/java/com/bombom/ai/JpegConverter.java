package com.bombom.ai;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * 장면 그림을 JPEG(품질 85)로 바꾼다 (CLAUDE.md 5장 이미지 저장). 투명한 부분은 흰 배경으로 채운다.
 */
public final class JpegConverter {

	static final float QUALITY = 0.85f;

	private JpegConverter() {
	}

	public static byte[] toJpeg(byte[] source) {
		BufferedImage input;
		try {
			input = ImageIO.read(new ByteArrayInputStream(source));
		} catch (IOException e) {
			throw new AiCallException("그림을 읽지 못했습니다.", e);
		}
		if (input == null) {
			throw new AiCallException("지원하지 않는 그림 형식입니다.");
		}

		BufferedImage rgb = new BufferedImage(input.getWidth(), input.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = rgb.createGraphics();
		graphics.setColor(Color.WHITE);
		graphics.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
		graphics.drawImage(input, 0, 0, null);
		graphics.dispose();

		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
			writer.setOutput(stream);
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(QUALITY);
			writer.write(null, new IIOImage(rgb, null, null), param);
		} catch (IOException e) {
			throw new AiCallException("JPEG로 바꾸지 못했습니다.", e);
		} finally {
			writer.dispose();
		}
		return out.toByteArray();
	}
}
