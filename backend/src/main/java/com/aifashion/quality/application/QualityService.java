package com.aifashion.quality.application;

import java.util.Optional;
import java.util.UUID;

import com.aifashion.platform.color.ColorSpace;
import com.aifashion.platform.color.DeltaE;
import com.aifashion.platform.color.Rgb;
import com.aifashion.platform.image.ImageColors;
import com.aifashion.platform.image.NormalizedBox;
import com.aifashion.quality.api.EvaluationInput;
import com.aifashion.quality.api.EvaluationResult;
import com.aifashion.quality.api.Quality;
import com.aifashion.quality.api.ReportView;
import com.aifashion.quality.application.port.ImageJudge;
import com.aifashion.quality.application.port.QualityReportRepository;
import com.aifashion.quality.domain.VerdictPolicy;

import org.springframework.stereotype.Service;

/** Use case: review one image against the G3 gate and keep the report. */
@Service
class QualityService implements Quality {

	/** C1 looks at the middle of the garment's box so background and skin at its edges drop out. */
	static final double GARMENT_CORE = 0.6;
	/** a color covering less than this of the garment area is a button, a shadow or a print, not the garment */
	static final double MAIN_SHARE = 0.25;

	private final ImageJudge judge;
	private final QualityReportRepository reports;
	private final ImageColors colors;
	private final VerdictPolicy policy = new VerdictPolicy();

	QualityService(ImageJudge judge, QualityReportRepository reports, ImageColors colors) {
		this.judge = judge;
		this.reports = reports;
		this.colors = colors;
	}

	@Override
	public EvaluationResult evaluate(EvaluationInput input) {
		var reading = judge.judge(input);
		Double deltaE = deltaE(input, reading.reading().anchorBox());
		var outcome = policy.decide(reading.reading(), deltaE, input.fullBody());
		reports.save(input.assetId(), "AUTO_VLM", VerdictPolicy.VERSION, outcome.scores(), outcome.verdict(),
				reading.reading().summaryKo(), reading.reading().fixHints());
		return new EvaluationResult(outcome.verdict(), outcome.softScore(), outcome.scores(), reading.reading().summaryKo(),
				reading.reading().fixHints(), reading.attempt());
	}

	@Override
	public Optional<ReportView> latest(UUID assetId) {
		return reports.latest(assetId);
	}

	/**
	 * The distance from the confirmed color to the nearest of the garment area's main colors (each at least
	 * {@link #MAIN_SHARE} of it). Only the largest color used to count, so an open coat failed on the color of the knit
	 * under it (review of 2026-11-27). Null when there is no confirmed color or no garment box: C1 then warns.
	 */
	private Double deltaE(EvaluationInput input, NormalizedBox anchorBox) {
		if (anchorBox == null || input.anchorHex() == null) {
			return null;
		}
		var confirmed = ColorSpace.toLab(Rgb.fromHex(input.anchorHex()));
		var nearest = colors.clusters(input.image(), anchorBox.center(GARMENT_CORE), false).stream()
			.filter(c -> c.share() >= MAIN_SHARE)
			.mapToDouble(c -> DeltaE.ciede2000(ColorSpace.toLab(c.rgb()), confirmed))
			.min();
		return nearest.isPresent() ? nearest.getAsDouble() : null;
	}

}
