package com.bombom.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

/**
 * F-03 장소 사진 업로드 / F-03·F-04·F-06 이미지 조회 — Service 단위 테스트
 */
@ExtendWith(MockitoExtension.class)
class ImageServiceTest {

	private static final Long USER_ID = 1L;
	private static final Long OTHER_USER_ID = 2L;

	@Mock
	ImageRepository imageRepository;

	@InjectMocks
	ImageService imageService;

	static byte[] jpegBytes(int size) {
		byte[] data = new byte[size];
		data[0] = (byte)0xFF;
		data[1] = (byte)0xD8;
		data[2] = (byte)0xFF;
		return data;
	}

	static byte[] pngBytes(int size) {
		byte[] data = new byte[size];
		byte[] signature = {(byte)0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
		System.arraycopy(signature, 0, data, 0, signature.length);
		return data;
	}

	private void givenSaveAssignsId(long id) {
		given(imageRepository.save(any(Image.class))).willAnswer(invocation -> {
			Image image = invocation.getArgument(0);
			ReflectionTestUtils.setField(image, "id", id);
			return image;
		});
	}

	private void assertImageInvalid(MockMultipartFile file) {
		assertThatThrownBy(() -> imageService.upload(USER_ID, file))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.IMAGE_INVALID);
		verify(imageRepository, never()).save(any());
	}

	@Test
	void jpg_업로드는_UPLOAD_종류로_저장하고_imageId를_돌려준다() {
		givenSaveAssignsId(10L);
		byte[] data = jpegBytes(100);

		Long imageId = imageService.upload(USER_ID, new MockMultipartFile("file", "a.jpg", "image/jpeg", data));

		assertThat(imageId).isEqualTo(10L);
		ArgumentCaptor<Image> captor = ArgumentCaptor.forClass(Image.class);
		verify(imageRepository).save(captor.capture());
		Image saved = captor.getValue();
		assertThat(saved.getUserId()).isEqualTo(USER_ID);
		assertThat(saved.getKind()).isEqualTo(ImageKind.UPLOAD);
		assertThat(saved.getContentType()).isEqualTo("image/jpeg");
		assertThat(saved.getData()).isEqualTo(data);
	}

	@Test
	void png_업로드는_image_png로_저장한다() {
		givenSaveAssignsId(11L);

		imageService.upload(USER_ID, new MockMultipartFile("file", "a.png", "image/png", pngBytes(100)));

		ArgumentCaptor<Image> captor = ArgumentCaptor.forClass(Image.class);
		verify(imageRepository).save(captor.capture());
		assertThat(captor.getValue().getContentType()).isEqualTo("image/png");
	}

	@Test
	void 정확히_1MB는_통과한다() {
		givenSaveAssignsId(12L);

		Long imageId = imageService.upload(USER_ID,
			new MockMultipartFile("file", "a.jpg", "image/jpeg", jpegBytes(1_048_576)));

		assertThat(imageId).isEqualTo(12L);
	}

	@Test
	void 크기가_1MB를_1바이트라도_넘으면_IMAGE_INVALID() {
		assertImageInvalid(new MockMultipartFile("file", "a.jpg", "image/jpeg", jpegBytes(1_048_577)));
	}

	@Test
	void jpg_png가_아닌_형식은_IMAGE_INVALID() {
		byte[] gif = "GIF89a....".getBytes();
		assertImageInvalid(new MockMultipartFile("file", "a.gif", "image/gif", gif));
	}

	@Test
	void Content_Type만_jpg이고_내용이_다르면_IMAGE_INVALID() {
		assertImageInvalid(new MockMultipartFile("file", "a.jpg", "image/jpeg", "not an image".getBytes()));
	}

	@Test
	void 내용은_png인데_Content_Type이_jpg이면_IMAGE_INVALID() {
		assertImageInvalid(new MockMultipartFile("file", "a.jpg", "image/jpeg", pngBytes(100)));
	}

	@Test
	void 빈_파일은_IMAGE_INVALID() {
		assertImageInvalid(new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[0]));
	}

	@Test
	void 파일이_없으면_IMAGE_INVALID() {
		assertThatThrownBy(() -> imageService.upload(USER_ID, null))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.IMAGE_INVALID);
	}

	@Test
	void 장면_그림은_SCENE_종류로_저장할_수_있다() {
		givenSaveAssignsId(20L);

		Image image = imageService.save(USER_ID, ImageKind.SCENE, "image/jpeg", jpegBytes(10));

		assertThat(image.getId()).isEqualTo(20L);
		assertThat(image.getKind()).isEqualTo(ImageKind.SCENE);
	}

	@Test
	void 내_이미지는_Content_Type과_바이트를_돌려준다() {
		byte[] data = pngBytes(50);
		given(imageRepository.findById(5L))
			.willReturn(Optional.of(new Image(USER_ID, ImageKind.UPLOAD, "image/png", data)));

		ImageFile file = imageService.getImage(USER_ID, 5L);

		assertThat(file.contentType()).isEqualTo("image/png");
		assertThat(file.data()).isEqualTo(data);
	}

	@Test
	void 없는_이미지는_IMAGE_NOT_FOUND() {
		given(imageRepository.findById(99L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> imageService.getImage(USER_ID, 99L))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.IMAGE_NOT_FOUND);
	}

	@Test
	void 다른_사용자의_이미지는_FORBIDDEN() {
		given(imageRepository.findById(5L))
			.willReturn(Optional.of(new Image(OTHER_USER_ID, ImageKind.UPLOAD, "image/jpeg", jpegBytes(10))));

		assertThatThrownBy(() -> imageService.getImage(USER_ID, 5L))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
	}

	@Test
	void ImageFile_toString에_바이트_내용이_들어가지_않는다() {
		byte[] data = jpegBytes(4);
		String text = new ImageFile("image/jpeg", data).toString();

		assertThat(text).contains("size=4").doesNotContain(Arrays.toString(data));
	}
}
