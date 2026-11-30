package com.aifashion.styling.application.port;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;

/** Port to a daily weather forecast for the closet looks (PLAN-CLOSET §0.1: thickness for today's temperature and rain). */
public interface WeatherForecast {

	/** Empty when the day is not in the forecast or the service could not be reached; never throws. */
	Optional<DayWeather> forecast(LocalDate day);

	/**
	 * @param rainChance the day's highest precipitation probability, %
	 * @param code WMO weather code
	 */
	record DayWeather(double minC, double maxC, double feelsMinC, double feelsMaxC, int rainChance, double rainMm, int code) {

		/** One Korean line, the same for the prompt and the app: "최저 -3°C (체감 -6°C), 최고 6°C, 비 확률 0%, 강수 0mm". */
		public String summary() {
			return "최저 %d°C (체감 %d°C), 최고 %d°C, 비 확률 %d%%, 강수 %smm".formatted(Math.round(minC), Math.round(feelsMinC),
					Math.round(maxC), rainChance, rainMm == Math.rint(rainMm) ? String.valueOf((long) rainMm)
							: String.format(Locale.ROOT, "%.1f", rainMm));
		}

	}

}
