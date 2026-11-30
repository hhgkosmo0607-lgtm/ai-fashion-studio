package com.aifashion.styling.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;

import com.aifashion.styling.application.port.WeatherPlaces;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcWeatherPlaces implements WeatherPlaces {

	private final JdbcClient jdbc;
	private final Clock clock;
	private final Place fallback;

	JdbcWeatherPlaces(JdbcClient jdbc, Clock clock, @Value("${app.closet.weather.place-name:서울}") String name,
			@Value("${app.closet.weather.latitude:37.566}") double latitude,
			@Value("${app.closet.weather.longitude:126.978}") double longitude) {
		this.jdbc = jdbc;
		this.clock = clock;
		this.fallback = new Place(name, latitude, longitude, Source.DEFAULT);
	}

	@Override
	public Optional<Place> current() {
		return jdbc.sql("SELECT name, latitude, longitude, source FROM weather_place WHERE id = 1")
			.query((rs, n) -> new Place(rs.getString("name"), rs.getDouble("latitude"), rs.getDouble("longitude"),
					Source.valueOf(rs.getString("source"))))
			.optional();
	}

	@Override
	public void save(Place place) {
		if (place.source() == Source.DEFAULT) {
			throw new IllegalArgumentException("source is CITY or DEVICE");
		}
		// the column is NUMERIC(4,1) too: Postgres rounds again on the way in
		jdbc.sql("""
				INSERT INTO weather_place (id, name, latitude, longitude, source, updated_at)
				VALUES (1, :name, :latitude, :longitude, :source, :updatedAt)
				ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, latitude = EXCLUDED.latitude,
				    longitude = EXCLUDED.longitude, source = EXCLUDED.source, updated_at = EXCLUDED.updated_at
				""")
			.param("name", place.name())
			.param("latitude", place.latitude())
			.param("longitude", place.longitude())
			.param("source", place.source().name())
			.param("updatedAt", Timestamp.from(clock.instant()))
			.update();
	}

	@Override
	public Place fallback() {
		return fallback;
	}

}
