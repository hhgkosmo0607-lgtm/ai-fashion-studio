package com.aifashion.platform.image;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class NormalizedBoxTest {

	@Test
	void rejectsOutOfRangeAndInvertedBoxes() {
		assertThatIllegalArgumentException().isThrownBy(() -> new NormalizedBox(0.5, 0, 0.4, 1));
		assertThatIllegalArgumentException().isThrownBy(() -> new NormalizedBox(0, 0, 1.2, 1));
		assertThatIllegalArgumentException().isThrownBy(() -> new NormalizedBox(Double.NaN, 0, 1, 1));
	}

	@Test
	void readsModelOutputLeniently() {
		assertThat(NormalizedBox.fromModel(List.of(-0.1, 0.2, 1.3, 0.9))).isEqualTo(new NormalizedBox(0, 0.2, 1, 0.9));
		assertThat(NormalizedBox.fromModel(List.of(0.5, 0.5, 0.5, 0.9))).isNull();
		assertThat(NormalizedBox.fromModel(List.of(0.1, 0.2))).isNull();
	}

	@Test
	void centerKeepsTheMiddle() {
		var core = new NormalizedBox(0, 0, 1, 1).center(0.6);
		assertThat(core.x0()).isCloseTo(0.2, org.assertj.core.data.Offset.offset(1e-9));
		assertThat(core.y1()).isCloseTo(0.8, org.assertj.core.data.Offset.offset(1e-9));
	}

}
