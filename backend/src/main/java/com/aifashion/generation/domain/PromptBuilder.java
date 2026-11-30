package com.aifashion.generation.domain;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Turns lookbook facts into image prompts. Rules learned in Phase 0 are baked in here, not left to callers:
 * edit the approved model image (identity holds only in edit mode), say explicitly what must NOT carry over
 * (old background and pose), leave room under the feet (crops to 4:5 and 9:16), never ask for text.
 */
public final class PromptBuilder {

	public static final String MODEL_TEMPLATE = "model-reference";
	public static final String OUTFIT_TEMPLATE = "outfit";
	public static final String COVER_TEMPLATE = "cover";
	/** 2: poses and cover framing follow the hero garment's category instead of assuming a coat (2026-11-27). */
	public static final int VERSION = 2;

	private static final String PREAMBLE = "Do not read any files or skills. Directly call your built-in image generation "
			+ "tool%s. Then save the result in the current working directory as %s (copying the generated file there is the "
			+ "only command you may run). Do not do anything else.\n\n";

	private static final String NO_TEXT = "No text, letters, logos, labels or watermarks anywhere in the image.";

	/** Tried in Phase 0 with a coat as the hero garment; three of them move the coat. */
	private static final List<String> COAT_POSES = List.of("standing relaxed, one hand in a trouser pocket, slight three-quarter turn",
			"walking slowly toward the camera mid-stride, arms relaxed", "leaning lightly against a wall, hands in coat pockets",
			"standing, looking off to the side, one hand adjusting the coat lapel",
			"standing with weight on one leg, holding the coat open slightly with one hand",
			"walking past the camera, head turned slightly toward it");

	/**
	 * For any other hero garment: asking for coat gestures made the model add a coat that is not in the look
	 * (review of 2026-11-27). Same rhythm of standing, walking and leaning, nothing that names a garment.
	 */
	private static final List<String> POSES = List.of("standing relaxed, one hand in a trouser pocket, slight three-quarter turn",
			"walking slowly toward the camera mid-stride, arms relaxed", "leaning lightly against a wall, arms relaxed",
			"standing, looking off to the side, one hand resting lightly at the waist",
			"standing with weight on one leg, one hand loosely at the side",
			"walking past the camera, head turned slightly toward it");

	/** What one look consists of, already reduced to words. */
	public record LookBrief(int position, String title, List<String> otherItems, List<String> paletteNames) {
	}

	/**
	 * The anchor garment as confirmed by the user.
	 *
	 * @param category the confirmed category's name (OUTER, TOP, BOTTOM, DRESS, SHOES, BAG, ACCESSORY)
	 */
	public record AnchorBrief(String category, String subtype, String colorName, String hex, String material,
			String pattern, List<String> details) {

		boolean outerwear() {
			return "OUTER".equals(category);
		}

		/** The cover is cut from mid-thigh up; trousers and shoes would be out of the frame. */
		String coverFraming() {
			return switch (category == null ? "" : category) {
				case "OUTER" -> "three-quarter length from mid-thigh up, person slightly turned, gazing off to the side, one "
						+ "hand at the coat collar";
				case "BOTTOM", "SHOES" -> "full length, the whole figure from head to shoes, person slightly turned, gazing "
						+ "off to the side, with the hero garment clearly in view";
				default -> "three-quarter length from mid-thigh up, person slightly turned, gazing off to the side, the hero "
						+ "garment fully in view";
			};
		}

		String describe() {
			return "%s, %s %s, %s%s; details: %s".formatted(subtype, colorName, hex, material,
					pattern == null || pattern.isBlank() || pattern.toLowerCase().startsWith("solid") ? "" : ", " + pattern,
					String.join("; ", details));
		}

	}

	public PromptSpec modelReference(AppearanceSpec appearance, String imageModel, String fileName) {
		String text = PREAMBLE.formatted("", fileName)
				+ "Create a photorealistic full-body model reference photo of " + appearance.describe() + ". "
				+ "Plain light warm-grey studio background, soft even daylight from the front-left. "
				+ "Wearing a plain charcoal crewneck knit, straight charcoal wool trousers and simple black leather shoes, "
				+ "so no garment distracts. Standing straight facing the camera, arms relaxed, neutral expression. "
				+ "Vertical 2:3, the whole figure visible with empty floor below the shoes (shoes end at about 88% of the "
				+ "image height). Natural skin texture, editorial casting photo quality. " + NO_TEXT;
		return new PromptSpec(MODEL_TEMPLATE, VERSION, text, List.of(), imageModel);
	}

	public PromptSpec outfit(LookBrief look, AnchorBrief anchor, String scenes, String imageModel, String fileName,
			List<String> fixHints) {
		List<String> poses = anchor.outerwear() ? COAT_POSES : POSES;
		String pose = poses.get((look.position() - 1) % poses.size());
		String others = look.otherItems().isEmpty() ? "" : "Also wearing: " + String.join("; ", look.otherItems()) + ". ";
		String fixes = fixHints.isEmpty() ? "" : "Important corrections from review: " + String.join("; ", fixHints) + ". ";
		String text = PREAMBLE.formatted(" in EDIT mode on the attached Image 1 (model.png), using Image 2 (garment.png) "
				+ "as the garment reference", fileName)
				+ "Image 1 = identity: preserve exactly the person's face, facial features, skin tone, hairstyle and body "
				+ "proportions.\n"
				+ "Image 2 = garment reference (ignore any person or other clothes in it): dress the person in this garment, "
				+ "reproduced exactly: " + anchor.describe() + ". Same color, material texture and construction.\n"
				+ others + "Color story of this look: " + String.join(", ", look.paletteNames()) + ". "
				+ "Do NOT keep the original background, clothes or pose of Image 1. New location: " + sceneFor(scenes, look.position())
				+ ". Pose: " + pose + ". " + fixes
				+ "Full-body fashion editorial photograph, vertical 2:3, 50mm lens at eye level, person centered and filling "
				+ "about the middle 55% of the width, head top near 8% of the height, shoes ending at about 88% of the "
				+ "height with clear empty ground below, never touching the bottom edge. Warm muted film grade, soft "
				+ "contrast, natural skin texture, hands natural. " + NO_TEXT;
		return new PromptSpec(OUTFIT_TEMPLATE, VERSION, text, List.of("image 1 = approved model reference",
				"image 2 = anchor garment crop"), imageModel);
	}

	public PromptSpec cover(AnchorBrief anchor, String scenes, String imageModel, String fileName) {
		String text = PREAMBLE.formatted(" in EDIT mode on the attached Image 1 (model.png), using Image 2 (garment.png) "
				+ "as the garment reference", fileName)
				+ "Image 1 = identity: preserve exactly the person's face, hairstyle and build. "
				+ "Image 2 = the hero garment, reproduced exactly: " + anchor.describe() + ". "
				+ "Do NOT keep the original background or pose of Image 1. "
				+ "Magazine cover portrait: " + anchor.coverFraming() + ". Location: " + scenes.split(",")[0] + ". "
				+ "Leave calm, uncluttered space above the head for a masthead (added later, not by you). Vertical 2:3. "
				+ "Warm muted film grade, soft light, shallow depth of field. " + NO_TEXT;
		return new PromptSpec(COVER_TEMPLATE, VERSION, text, List.of("image 1 = approved model reference",
				"image 2 = anchor garment crop"), imageModel);
	}

	/**
	 * Presets list several places ("stone arcades, wood-panelled library, ...; soft overcast light"). Each look gets its
	 * own place so six images do not share one backdrop; the light after ';' applies to all.
	 */
	public static String sceneFor(String scenes, int position) {
		String[] parts = scenes.split(";", 2);
		String[] places = parts[0].split(",");
		String place = places[(position - 1) % places.length].strip();
		return parts.length > 1 ? place + ";" + parts[1] : place;
	}

	/** One line per look for the judge and the UI. */
	public static String summarize(LookBrief look) {
		return look.title() + ": " + look.otherItems().stream().collect(Collectors.joining("; "));
	}

}
