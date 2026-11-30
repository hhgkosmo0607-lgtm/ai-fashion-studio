package com.aifashion.styling.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;

import com.aifashion.styling.application.port.StylePrefs;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcStylePrefs implements StylePrefs {

	private final JdbcClient jdbc;
	private final Clock clock;

	JdbcStylePrefs(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Override
	public Optional<Prefs> current() {
		return jdbc.sql("SELECT cold_sensitivity, thermal_underwear FROM style_prefs WHERE id = 1")
			.query((rs, n) -> new Prefs(ColdSensitivity.valueOf(rs.getString("cold_sensitivity")),
					rs.getBoolean("thermal_underwear")))
			.optional();
	}

	@Override
	public void save(Prefs prefs) {
		jdbc.sql("""
				INSERT INTO style_prefs (id, cold_sensitivity, thermal_underwear, updated_at)
				VALUES (1, :coldSensitivity, :thermalUnderwear, :updatedAt)
				ON CONFLICT (id) DO UPDATE SET cold_sensitivity = EXCLUDED.cold_sensitivity,
				    thermal_underwear = EXCLUDED.thermal_underwear, updated_at = EXCLUDED.updated_at
				""")
			.param("coldSensitivity", prefs.coldSensitivity().name())
			.param("thermalUnderwear", prefs.thermalUnderwear())
			.param("updatedAt", Timestamp.from(clock.instant()))
			.update();
	}

}
