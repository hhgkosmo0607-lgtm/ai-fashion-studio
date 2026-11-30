package com.aifashion.export.adapter.out.render;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.aifashion.export.application.port.SlideTemplate;
import com.aifashion.export.domain.Slide;
import com.aifashion.export.domain.SlideType;
import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.Template;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Fills the slide template. Mustache escapes every value, so user-typed text can never inject markup.
 */
@Component
public class MustacheSlideTemplate implements SlideTemplate {

	private final Template template;
	private final Template explainerTemplate;
	private final DiagramRenderer diagrams = new DiagramRenderer();

	public MustacheSlideTemplate() {
		try (var reader = new InputStreamReader(new ClassPathResource("render/slide.mustache").getInputStream(),
				StandardCharsets.UTF_8)) {
			this.template = Mustache.compiler().defaultValue("").compile(reader);
			try (var explainerReader = new InputStreamReader(new ClassPathResource("render/explainer.mustache").getInputStream(),
					StandardCharsets.UTF_8)) {
				this.explainerTemplate = Mustache.compiler().defaultValue("").compile(explainerReader);
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public String render(Slide slide, Layer layer, String base, String photoUrl) {
		if (slide.type().name().startsWith("EX_")) return renderExplainer(slide, layer, base);
		Map<String, Object> model = new HashMap<>();
		model.put("base", base);
		model.put("photoUrl", photoUrl == null ? "" : photoUrl);
		model.put("content", slide.content());
		model.put("anchorHex", slide.content().getOrDefault("anchorHex", "#3B2418"));
		model.put("cropX", slide.cropX());
		model.put("cropY", slide.cropY());
		model.put("formatClass", slide.format().cssName());
		model.put("layer", layer.name().toLowerCase());
		model.put("isCover", slide.type() == SlideType.COVER);
		model.put("isOutfit", slide.type() == SlideType.OUTFIT);
		model.put("isOutfitDetail", slide.type() == SlideType.OUTFIT_DETAIL);
		model.put("isClosing", slide.type() == SlideType.CLOSING);
		model.put("zoom", slide.content().getOrDefault("zoom", 1));
		if (slide.type() == SlideType.CLOSING) {
			model.put("closingLooks", ((List<?>) slide.content().get("looks")).stream().map(entry -> {
				Map<?, ?> look = (Map<?, ?>) entry;
				return Map.of("number", look.get("number"), "titleKo", look.get("titleKo"), "photoUrl",
						base.isEmpty() ? "assets/" + look.get("assetId") + ".png"
								: "/api/v1/assets/" + look.get("assetId") + "/image");
			}).toList());
		}
		model.put("isColorGuide", slide.type() == SlideType.COLOR_GUIDE);
		model.put("isLayering", slide.type() == SlideType.LAYERING_GUIDE);
		// CLOSET ARCHIVE frame and layouts (docs/CLOSET-ARCHIVE.md): same system as the explainer pages
		model.put("page", "%02d".formatted(slide.position()));
		model.put("total", "%02d".formatted(com.aifashion.export.domain.SlideComposer.CAROUSEL_SLIDES));
		Object number = slide.content().getOrDefault("number", "");
		model.put("label", switch (slide.type()) {
			case OUTFIT -> "LOOK · " + number;
			case OUTFIT_DETAIL -> "DETAIL · " + number;
			case COLOR_GUIDE -> "COLOR";
			case LAYERING_GUIDE -> "LAYERING";
			case CLOSING -> "THE EDIT";
			default -> "LOOKBOOK";
		});
		model.put("layout", switch (slide.type()) {
			case COVER -> "cover";
			// a full-length person needs the tall pane
			case OUTFIT -> slide.position() % 4 == 0 ? "split-right" : "split-left";
			case OUTFIT_DETAIL -> "top-photo";
			case COLOR_GUIDE -> "swatches";
			case LAYERING_GUIDE -> "list";
			case CLOSING -> "grid";
			default -> "text";
		});
		model.put("tone", List.of("cream", "mist", "blush", "stone").get(slide.position() % 4));
		model.put("theme", slide.content().getOrDefault("theme", "heritage"));
		// long reasons or concepts (older lookbooks) fall back to smaller type instead of overflowing
		model.put("density", slide.content().getOrDefault("density", "roomy"));
		return template.execute(model);
	}

	@SuppressWarnings("unchecked")
	private String renderExplainer(Slide slide, Layer layer, String base) {
		Map<String, Object> model = new HashMap<>();
		model.put("base", base);
		model.put("formatClass", slide.format().cssName());
		model.put("layer", layer.name().toLowerCase());
		model.put("content", slide.content());
		// the Chinese edition: its own faces and the few fixed words of the frame
		boolean zh = "zh".equals(slide.content().get("lang"));
		model.put("zh", zh);
		model.put("htmlLang", zh ? "zh-CN" : "ko");
		model.put("aiLabel", zh ? "AI 生成图片" : "AI 생성 이미지");
		model.put("weaveLegendText", zh ? "■ 经纱在上 · □ 纬纱在上" : "■ 경사가 위 · □ 위사가 위");
		String layout = String.valueOf(slide.content().getOrDefault("layout", "text"));
		model.put("layoutCover", layout.equals("cover"));
		model.put("layoutSplit", layout.startsWith("split-"));
		model.put("layoutTop", layout.equals("top-photo"));
		model.put("layoutText", layout.equals("text"));
		model.put("layoutFigure", layout.equals("figure"));
		model.put("layoutTimeline", layout.equals("timeline"));
		model.put("layoutSwatches", layout.equals("swatches"));
		model.put("layoutTable", layout.equals("table"));
		model.put("layoutList", layout.startsWith("list"));
		model.put("layoutClosing", layout.equals("closing"));
		model.put("framed", !layout.equals("cover") && !layout.equals("closing"));
		Object raw = slide.content().get("diagram");
		if (raw instanceof Map<?, ?> d) {
			String diagramKind = String.valueOf(d.get("kind"));
			model.put("diagramMarkup", switch (diagramKind) {
				case "WEAVE" -> diagrams.weave(String.valueOf(d.get("weavePreset")));
				case "COMPARE" -> diagrams.compare((List<String>) d.get("columns"),
						((List<Map<String, Object>>) d.get("rows")).stream()
								.map(r -> new com.aifashion.explainer.api.ManuscriptView.Row(
										String.valueOf(r.get("label")), (List<String>) r.get("cells"))).toList());
				case "STEPS" -> diagrams.steps(((List<Map<String, Object>>) d.get("steps")).stream()
						.map(st -> new com.aifashion.explainer.api.ManuscriptView.Step(
								String.valueOf(st.get("label")), String.valueOf(st.get("detail")))).toList());
				default -> "";
			});
			model.put("weaveLegend", "WEAVE".equals(diagramKind));
		}
		return explainerTemplate.execute(model);
	}
}
