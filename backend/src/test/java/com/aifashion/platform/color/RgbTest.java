package com.aifashion.platform.color;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class RgbTest {

	@Test
	void parsesHexAndFormatsUppercaseWithLeadingZeros() {
		assertThat(Rgb.fromHex("#01aB0f")).isEqualTo(new Rgb(1, 171, 15));
		assertThat(new Rgb(1, 171, 15).toHex()).isEqualTo("#01AB0F");
		assertThat(new Rgb(0, 0, 0).toHex()).isEqualTo("#000000");
		assertThat(new Rgb(255, 255, 255).toHex()).isEqualTo("#FFFFFF");
	}

	@ParameterizedTest
	@ValueSource(strings = { "FFFFFF", "#FFF", "#1234567", "#GG0000", " #123456", "#123456\n" })
	void rejectsMalformedHex(String hex) {
		assertThatIllegalArgumentException().isThrownBy(() -> Rgb.fromHex(hex));
	}

	@ParameterizedTest
	@ValueSource(ints = { -1, 256, Integer.MIN_VALUE, Integer.MAX_VALUE })
	void rejectsOutOfRangeChannels(int channel) {
		assertThatIllegalArgumentException().isThrownBy(() -> new Rgb(channel, 0, 0));
		assertThatIllegalArgumentException().isThrownBy(() -> new Rgb(0, channel, 0));
		assertThatIllegalArgumentException().isThrownBy(() -> new Rgb(0, 0, channel));
	}

}
