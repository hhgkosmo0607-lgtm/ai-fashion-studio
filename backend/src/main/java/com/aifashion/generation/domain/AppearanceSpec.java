package com.aifashion.generation.domain;

import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.aifashion.platform.DomainException;

/**
 * How the lookbook's model looks, in neutral words (M3: no real people, nationalities or ethnic labels).
 */
public record AppearanceSpec(Presentation presentation, String age, String hair, String build, String features) {

	private static final List<String> FORBIDDEN = List.of("korean", "japanese", "chinese", "asian", "european", "caucasian",
			"african", "latino", "latina", "hispanic", "indian", "arab", "white person", "black person", "ethnic",
			"nationality", "celebrity", "actor", "actress", "idol", "lookalike", "look-alike", " like ", "resembl");

	public AppearanceSpec {
		String text = (" " + age + " " + hair + " " + build + " " + features + " ").toLowerCase(Locale.ROOT);
		for (String word : FORBIDDEN) {
			if (text.contains(word)) {
				throw new DomainException("APPEARANCE_FORBIDDEN_TERM", "appearance must not use \"" + word.strip() + "\"");
			}
		}
	}

	private static final List<String> MALE_HAIR = List.of("short black hair with a soft side part",
			"black wavy hair, medium length, swept back", "dark brown textured crop", "black hair with a loose middle part");
	private static final List<String> FEMALE_HAIR = List.of("long straight black hair tucked behind the ears",
			"dark brown shoulder-length hair with soft waves", "black low bun with loose strands", "black bob with a soft fringe");
	private static final List<String> MALE_BUILD = List.of("tall, slim and broad-shouldered", "tall, lean athletic build");
	private static final List<String> FEMALE_BUILD = List.of("tall and slender", "tall with a lean, graceful build");
	private static final List<String> MALE_FEATURES = List.of("calm, composed expression, natural skin texture",
			"quiet confident gaze, defined brows, natural skin texture", "soft serious expression, clean-shaven look, natural skin");
	/** Same draw as the men's list, so a seed picks the same slot; "clean-shaven" went to a third of the women. */
	private static final List<String> FEMALE_FEATURES = List.of("calm, composed expression, natural skin texture",
			"quiet confident gaze, defined brows, natural skin texture", "soft serious expression, bare natural makeup, natural skin");

	/** A new face per lookbook (PRD F5.5); the seed makes it reproducible. */
	public static AppearanceSpec random(Presentation presentation, long seed) {
		Random r = new Random(seed);
		boolean male = presentation == Presentation.MALE;
		return new AppearanceSpec(presentation, "mid-to-late twenties", pick(r, male ? MALE_HAIR : FEMALE_HAIR),
				pick(r, male ? MALE_BUILD : FEMALE_BUILD), pick(r, male ? MALE_FEATURES : FEMALE_FEATURES));
	}

	private static String pick(Random r, List<String> options) {
		return options.get(r.nextInt(options.size()));
	}

	public String describe() {
		return (presentation == Presentation.MALE ? "a man in his " : "a woman in her ") + age + ", " + hair + ", " + build
				+ ", " + features;
	}

}
