package com.aifashion.styling.domain;

import java.util.ArrayList;
import java.util.List;

/** Whether the outer layer of an outfit fits over the inner one, from the owned sizes (SIZE-CHART.md §8). Pure. */
public final class LayeringCheck {
	public static final String VERSION = "layering-v1";
	private static final double THIN_OK = 3;
	private static final double THIN_NO = 1;
	private static final double MEDIUM_OK = 5;
	private static final double MEDIUM_NO = 2;
	private static final double THICK_OK = 7;
	private static final double THICK_NO = 4;
	private static final double SHOULDER_TIGHT = 3;
	private static final double SLEEVE_VISIBLE = 2;
	private static final double LENGTH_VISIBLE = 3;

	public List<LayeringNote> check(List<OutfitItem> items, WardrobeSnapshot wardrobe) {
		List<OutfitItem> layers = new ArrayList<>();
		Slot base = items.stream().anyMatch(i -> i.slot() == Slot.TOP) ? Slot.TOP : Slot.DRESS;
		for (Slot slot : List.of(base, Slot.MID_LAYER, Slot.OUTER)) {
			items.stream().filter(i -> i.slot() == slot).findFirst().ifPresent(layers::add);
		}
		List<LayeringNote> result = new ArrayList<>();
		for (int i = 0; i < layers.size() - 1; i++) {
			OutfitItem inner = layers.get(i);
			OutfitItem outer = layers.get(i + 1);
			if (!inner.fromWardrobe() || !outer.fromWardrobe()) {
				continue;
			}
			var inside = wardrobe.find(inner.garmentId());
			var outside = wardrobe.find(outer.garmentId());
			if (inside.isEmpty() || outside.isEmpty() || inside.get().fit() == null || outside.get().fit() == null) {
				continue;
			}
			var note = compare(inside.get(), outside.get(), outer.slot());
			if (note != null) {
				result.add(note);
			}
		}
		return result;
	}

	private LayeringNote compare(WardrobeSnapshot.Entry inner, WardrobeSnapshot.Entry outer, Slot outerSlot) {
		var in = inner.fit().cm();
		var out = outer.fit().cm();
		Double chestIn = in.get("CHEST");
		Double chestOut = out.get("CHEST");
		Double shoulderIn = in.get("SHOULDER");
		Double shoulderOut = out.get("SHOULDER");
		if ((chestIn == null || chestOut == null) && (shoulderIn == null || shoulderOut == null)) {
			return null;
		}
		List<String> reasons = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		LayeringNote.Verdict verdict = LayeringNote.Verdict.OK;
		if (chestIn != null && chestOut != null) {
			double ease = chestOut - chestIn;
			Thickness thickness = inner.fit().thickness();
			double no = switch (thickness) {
				case THIN -> THIN_NO;
				case MEDIUM -> MEDIUM_NO;
				case THICK -> THICK_NO;
			};
			double ok = switch (thickness) {
				case THIN -> THIN_OK;
				case MEDIUM -> MEDIUM_OK;
				case THICK -> THICK_OK;
			};
			if (ease < no) {
				verdict = LayeringNote.Verdict.NO;
				reasons.add(chestIn > chestOut
						? outer.nameKo() + " 가슴 " + cm(chestOut) + " · " + inner.nameKo() + " " + cm(chestIn)
								+ " → " + cm(chestIn - chestOut) + " 작아서 안에 입기 어려워요"
						: "가슴 여유 " + cm(ease) + "로 안에 입기 어려워요");
			} else if (ease < ok) {
				verdict = LayeringNote.Verdict.TIGHT;
				reasons.add("가슴 여유 " + cm(ease) + " (" + switch (thickness) {
					case THIN -> "얇은 옷";
					case MEDIUM -> "보통 옷";
					case THICK -> "두꺼운 옷";
				} + " 기준 빠듯)");
			} else {
				reasons.add("가슴 여유 " + cm(ease) + "로 넉넉해요");
			}
		}
		if (shoulderIn != null && shoulderOut != null && shoulderIn - shoulderOut > SHOULDER_TIGHT) {
			if (verdict == LayeringNote.Verdict.OK) {
				verdict = LayeringNote.Verdict.TIGHT;
			}
			reasons.add("안쪽 어깨가 " + cm(shoulderIn - shoulderOut) + " 더 넓어 어깨가 뭉칠 수 있어요");
		} else if (reasons.isEmpty()) {
			reasons.add("어깨 여유가 있어요");
		}
		if (in.containsKey("SLEEVE") && out.containsKey("SLEEVE")
				&& in.get("SLEEVE") - out.get("SLEEVE") > SLEEVE_VISIBLE) {
			notes.add("소매가 밖으로 나와요");
		}
		if (outerSlot == Slot.OUTER && in.containsKey("LENGTH") && out.containsKey("LENGTH")
				&& in.get("LENGTH") - out.get("LENGTH") > LENGTH_VISIBLE) {
			notes.add("안 옷이 아래로 보여요");
		}
		return new LayeringNote(inner.id(), outer.id(), verdict, reasons, notes);
	}

	private static String cm(double value) {
		return (value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value)) + "cm";
	}
}
