package com.aifashion.styling.application;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.PatternScale;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.domain.engine.Dimension;
import com.aifashion.styling.domain.engine.EngineTables;
import com.aifashion.styling.domain.engine.Occasion;
import com.aifashion.styling.domain.engine.buy.BuyTemplate;
import com.aifashion.styling.domain.traits.FormalityTable;
import com.aifashion.styling.domain.traits.Keywords;
import com.aifashion.styling.domain.traits.MaterialTraits;
import com.aifashion.styling.domain.traits.PatternTraits;
import com.aifashion.styling.domain.traits.ShapeWords;
import com.aifashion.styling.domain.traits.SlotKeywords;
import com.aifashion.styling.domain.traits.StyleFamily;
import com.aifashion.styling.domain.traits.TraitTables;
import com.aifashion.styling.domain.traits.WarmthTable;
import com.aifashion.styling.domain.traits.color.ColorClassTable;
import com.aifashion.styling.domain.traits.color.ColorNames;
import com.aifashion.styling.domain.traits.color.Lab;
import com.aifashion.wardrobe.api.GarmentCategory;

/**
 * Reads the style rule tables (backend/src/main/resources/style, STYLE-RULES §0) once from the classpath and hands
 * them to the domain as {@link TraitTables} and {@link EngineTables}. A broken table fails start-up rather than
 * scoring outfits wrongly.
 */
@Component
public class StyleTables {

	private final TraitTables tables;
	private final EngineTables engine;
	private final List<BuyTemplate> buyTemplates;

	public StyleTables() {
		this.tables = new TraitTables(colorClasses(), colorNames(), warmth(), formality(), materials(), patterns(),
				styleFamilies(), shapeWords());
		this.engine = engineTables(readCsv("style/engine-weights.csv"), readCsv("style/engine-rules.csv"),
				readCsv("style/occasions.csv"), readCsv("style/clo-by-kind.csv"));
		this.buyTemplates = buyTemplates(readCsv("style/buy-templates.csv"));
	}

	public TraitTables traitTables() {
		return tables;
	}

	public EngineTables engineTables() {
		return engine;
	}

	/** The "이걸 사면" candidate garments (SR-6), in table order. */
	public List<BuyTemplate> buyTemplates() {
		return buyTemplates;
	}

	/** buy-templates.csv: category, subtype, nameKo, colorKo, hex, fit, lengthLevel, legShape, warmth, formulaCount. */
	static List<BuyTemplate> buyTemplates(Csv csv) {
		List<BuyTemplate> out = new ArrayList<>();
		for (List<String> r : csv.rows()) {
			out.add(new BuyTemplate(GarmentCategory.valueOf(r.get(0)), r.get(1), r.get(2), r.get(3), r.get(4),
					r.get(5).isEmpty() ? null : Fit.valueOf(r.get(5)),
					r.get(6).isEmpty() ? null : Integer.valueOf(r.get(6)),
					r.get(7).isEmpty() ? null : LegShape.valueOf(r.get(7)),
					r.get(8).isEmpty() ? null : Warmth.valueOf(r.get(8)), Integer.parseInt(r.get(9))));
		}
		return List.copyOf(out);
	}

	/** engine-weights.csv, engine-rules.csv, occasions.csv and the MID words of clo-by-kind.csv (SR-3). */
	static EngineTables engineTables(Csv weights, Csv rules, Csv occasions, Csv cloByKind) {
		Map<String, Double> w = new HashMap<>();
		for (List<String> r : weights.rows()) {
			if (w.put(r.get(0), Double.valueOf(r.get(1))) != null) {
				throw new IllegalStateException("engine-weights.csv: duplicate key " + r.get(0));
			}
		}
		Map<String, EngineTables.Rule> byId = new HashMap<>();
		for (List<String> r : rules.rows()) {
			EngineTables.Rule rule = new EngineTables.Rule(r.get(0), Dimension.valueOf(r.get(1)),
					Double.parseDouble(r.get(2)), r.get(3));
			if (byId.put(rule.id(), rule) != null) {
				throw new IllegalStateException("engine-rules.csv: duplicate rule " + rule.id());
			}
		}
		Map<Occasion, EngineTables.Range> ranges = new EnumMap<>(Occasion.class);
		for (List<String> r : occasions.rows()) {
			ranges.put(Occasion.valueOf(r.get(0)),
					new EngineTables.Range(Double.parseDouble(r.get(1)), Double.parseDouble(r.get(2))));
		}
		List<String> mid = new ArrayList<>();
		for (List<String> r : cloByKind.rows()) {
			if ("MID".equals(r.get(0)) && !SlotKeywords.FALLBACK.equals(r.get(1))) {
				mid.add(r.get(1));
			}
		}
		return new EngineTables(w, byId, ranges, mid);
	}

	/** A CSV table: header and rows, "#" comment lines and blank lines left out. */
	public record Csv(List<String> header, List<List<String>> rows) {
	}

	/** Reads a comma-separated table from the classpath; every row must have as many cells as the header. */
	public static Csv readCsv(String path) {
		List<String> header = null;
		List<List<String>> rows = new ArrayList<>();
		for (String line : lines(path)) {
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			List<String> cells = split(line);
			if (header == null) {
				header = cells;
				continue;
			}
			if (cells.size() != header.size()) {
				throw new IllegalStateException(path + ": " + header.size() + " columns expected, " + cells.size()
						+ " in: " + line);
			}
			rows.add(cells);
		}
		if (header == null) {
			throw new IllegalStateException(path + ": no header");
		}
		return new Csv(header, rows);
	}

	private static ColorClassTable colorClasses() {
		List<ColorClassTable.Row> rows = new ArrayList<>();
		for (List<String> r : readCsv("style/color-classes.csv").rows()) {
			rows.add(new ColorClassTable.Row(r.get(0), r.get(1), r.get(2), new ColorClassTable.Bounds(num(r.get(3)),
					num(r.get(4)), num(r.get(5)), num(r.get(6)), num(r.get(7)), num(r.get(8)))));
		}
		return ColorClassTable.of(rows);
	}

	/** xkcd rgb.txt: "name<TAB>#rrggbb<TAB>", license line starts with "#". */
	private static ColorNames colorNames() {
		List<ColorNames.Named> names = new ArrayList<>();
		for (String line : lines("style/xkcd-color-names.txt")) {
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			String[] parts = line.split("\t");
			names.add(new ColorNames.Named(parts[0].trim(), Lab.fromHex(parts[1].trim())));
		}
		return new ColorNames(names);
	}

	private static WarmthTable warmth() {
		List<SlotKeywords.Row<WarmthTable.Clo>> rows = new ArrayList<>();
		for (List<String> r : readCsv("style/clo-by-kind.csv").rows()) {
			rows.add(new SlotKeywords.Row<>(r.get(0), r.get(1),
					new WarmthTable.Clo(num(r.get(2)), num(r.get(3)), num(r.get(4)), r.get(5))));
		}
		return new WarmthTable(rows);
	}

	private static FormalityTable formality() {
		List<SlotKeywords.Row<FormalityTable.Base>> bases = new ArrayList<>();
		for (List<String> r : readCsv("style/formality.csv").rows()) {
			bases.add(new SlotKeywords.Row<>(r.get(0), r.get(1),
					new FormalityTable.Base(Double.parseDouble(r.get(2)), Boolean.parseBoolean(r.get(3)))));
		}
		List<FormalityTable.Modifier> modifiers = new ArrayList<>();
		for (List<String> r : readCsv("style/formality-modifiers.csv").rows()) {
			modifiers.add(FormalityTable.Modifier.of(r.get(0), r.get(1), Double.parseDouble(r.get(2))));
		}
		return new FormalityTable(bases, modifiers);
	}

	private static Keywords<MaterialTraits> materials() {
		List<Keywords.Entry<MaterialTraits>> entries = new ArrayList<>();
		for (List<String> r : readCsv("style/materials.csv").rows()) {
			entries.add(new Keywords.Entry<>(r.get(0), new MaterialTraits(num(r.get(1)),
					MaterialTraits.Texture.valueOf(r.get(2)), Integer.parseInt(r.get(3)),
					MaterialTraits.Season.valueOf(r.get(4)), Double.parseDouble(r.get(5)),
					Boolean.parseBoolean(r.get(6)))));
		}
		return new Keywords<>(entries);
	}

	private static Keywords<PatternTraits.Row> patterns() {
		List<Keywords.Entry<PatternTraits.Row>> entries = new ArrayList<>();
		for (List<String> r : readCsv("style/patterns.csv").rows()) {
			entries.add(new Keywords.Entry<>(r.get(0), new PatternTraits.Row(PatternTraits.Type.valueOf(r.get(1)),
					r.get(2).isEmpty() ? null : PatternScale.valueOf(r.get(2)), Integer.parseInt(r.get(3)),
					r.get(4).isEmpty() ? null : PatternTraits.Direction.valueOf(r.get(4)))));
		}
		return new Keywords<>(entries);
	}

	private static Keywords<StyleFamily> styleFamilies() {
		List<Keywords.Entry<StyleFamily>> entries = new ArrayList<>();
		for (List<String> r : readCsv("style/style-families.csv").rows()) {
			entries.add(new Keywords.Entry<>(r.get(0), StyleFamily.valueOf(r.get(1))));
		}
		return new Keywords<>(entries);
	}

	private static ShapeWords shapeWords() {
		List<ShapeWords.Row> rows = new ArrayList<>();
		for (List<String> r : readCsv("style/shape-words.csv").rows()) {
			rows.add(new ShapeWords.Row(r.get(0), r.get(1), r.get(2)));
		}
		return new ShapeWords(rows);
	}

	private static Double num(String cell) {
		return cell.isEmpty() ? null : Double.valueOf(cell);
	}

	private static List<String> lines(String path) {
		InputStream in = StyleTables.class.getClassLoader().getResourceAsStream(path);
		if (in == null) {
			throw new IllegalStateException("missing style table: " + path);
		}
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			return reader.lines().toList();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** One CSV line; double quotes wrap cells that hold commas (clo-garments.csv). */
	private static List<String> split(String line) {
		List<String> cells = new ArrayList<>();
		StringBuilder cell = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < line.length(); i++) {
			char c = line.charAt(i);
			if (c == '"') {
				if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
					cell.append('"');
					i++;
				}
				else {
					quoted = !quoted;
				}
			}
			else if (c == ',' && !quoted) {
				cells.add(cell.toString().trim());
				cell.setLength(0);
			}
			else {
				cell.append(c);
			}
		}
		cells.add(cell.toString().trim());
		return cells;
	}

}
