package com.aifashion.styling.application.port;

import com.aifashion.styling.application.port.WeatherPlaces.Place;
import com.aifashion.styling.application.port.WeatherPlaces.Source;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Work unit CL-10: nothing finer than one decimal (about 10 km) is ever kept or asked for. */
class WeatherPlacesTest {

	@Test
	void coordinatesAreRoundedToOneDecimal() {
		Place p = new Place("  강남구 ", 37.49791, 127.02762, Source.DEVICE);
		assertThat(p).isEqualTo(new Place("강남구", 37.5, 127.0, Source.DEVICE));
		assertThat(new Place("남쪽", -33.86882, -151.20929, Source.CITY))
			.extracting(Place::latitude, Place::longitude)
			.containsExactly(-33.9, -151.2);
		// -0.04 is 0.0, not -0.0
		assertThat(new Place("적도", -0.04, 0.04, Source.CITY).latitude()).isEqualTo(0.0);
		assertThat(Double.toString(new Place("적도", -0.04, 0.04, Source.CITY).latitude())).isEqualTo("0.0");
		assertThat(new Place("끝", 90, -180, Source.CITY)).extracting(Place::latitude, Place::longitude)
			.containsExactly(90.0, -180.0);
	}

	@Test
	void badPlacesAreRefused() {
		assertThatThrownBy(() -> new Place("북쪽", 90.1, 0, Source.CITY)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Place("서쪽", 0, -180.5, Source.CITY)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Place("숫자 아님", Double.NaN, 0, Source.CITY)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Place(" ", 0, 0, Source.CITY)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Place(null, 0, 0, Source.CITY)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Place("가".repeat(81), 0, 0, Source.CITY)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Place("서울", 0, 0, null)).isInstanceOf(IllegalArgumentException.class);
		assertThat(new Place("가".repeat(80), 0, 0, Source.CITY).name()).hasSize(80);
	}

}
