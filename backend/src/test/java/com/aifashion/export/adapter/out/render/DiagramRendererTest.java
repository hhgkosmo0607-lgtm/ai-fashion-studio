package com.aifashion.export.adapter.out.render;

import java.nio.charset.StandardCharsets;
import com.aifashion.platform.Hashes;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class DiagramRendererTest {
	private final DiagramRenderer renderer = new DiagramRenderer();

	@Test void presetsFollowTheirMatrices() {
		for (int r = 0; r < 12; r++) {
			for (int c = 0; c < 12; c++) {
				assertThat(renderer.over("plain-1-1-v1", r, c)).isEqualTo((r + c) % 2 == 0);
				assertThat(renderer.over("twill-2-2-v1", r, c)).isEqualTo(Math.floorMod(c - r, 4) < 2);
				assertThat(renderer.over("satin-5-v1", r, c)).isEqualTo(Math.floorMod(c - 2 * r, 5) == 0);
				assertThat(renderer.over("herringbone-2-2-v1", r, c)).isEqualTo(c / 6 % 2 == 0
						? Math.floorMod(c - r, 4) < 2 : Math.floorMod(c + r, 4) >= 2);
			}
		}
		assertThat(renderer.weave("twill-2-2-v1")).isEqualTo(renderer.weave("twill-2-2-v1"));
	}

	@Test void twillGoldenHash() {
		assertThat(Hashes.sha256(renderer.weave("twill-2-2-v1").getBytes(StandardCharsets.UTF_8)))
				.isEqualTo("85399aea3ee6b0e806d76f32ebb2576e8d79f3a649e6bcd9c973ef62611425ae");
	}
}
