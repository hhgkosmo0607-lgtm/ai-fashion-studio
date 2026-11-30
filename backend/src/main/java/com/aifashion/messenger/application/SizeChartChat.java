package com.aifashion.messenger.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.aifashion.analysis.api.SizeChartRead;
import com.aifashion.analysis.api.SizeChartView;
import com.aifashion.analysis.api.SizeCharts;
import com.aifashion.messenger.application.port.ChatMemory;
import com.aifashion.messenger.application.port.MessengerGateway;
import com.aifashion.messenger.domain.PhotoIntent;
import com.aifashion.messenger.domain.SizeChartText;
import com.aifashion.platform.DomainException;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * F3.4 over Telegram (docs/SIZE-CHART.md §5): keep a garment without a lookbook, send its size chart,
 * hear back what was saved or answer one button.
 */
@Service
public class SizeChartChat {

	static final String BUTTON_PREFIX = "size:";
	private static final int BUTTONS_PER_ROW = 4;

	private final ChatMemory memory;
	private final SizeCharts sizeCharts;
	private final Wardrobe wardrobe;
	private final ObjectProvider<MessengerGateway> gateway;

	SizeChartChat(ChatMemory memory, SizeCharts sizeCharts, Wardrobe wardrobe, ObjectProvider<MessengerGateway> gateway) {
		this.memory = memory;
		this.sizeCharts = sizeCharts;
		this.wardrobe = wardrobe;
		this.gateway = gateway;
	}

	/** "옷장 ..." caption: the garment goes into the wardrobe as owned; no lookbook starts. */
	public void keep(long chatId, byte[] photo, PhotoIntent intent) {
		var garment = wardrobe.registerOwned(photo, intent.note());
		memory.rememberGarment(chatId, garment.id());
		send(chatId, "옷장에 넣었어요. 분석이 끝나면 내 옷장에 보여요. 사이즈표는 캡션에 \"사이즈 M\"처럼 적어서 보내 주세요.", List.of());
	}

	/** "사이즈 M" caption: read the chart for the garment this chat sent last. */
	public void read(long chatId, byte[] screenshot, PhotoIntent intent) {
		var garmentId = memory.lastGarment(chatId);
		if (garmentId.isEmpty()) {
			send(chatId, "먼저 옷 사진을 보내 주세요. 그다음 사이즈표를 \"사이즈 M\" 캡션으로 보내면 그 옷에 붙여요.", List.of());
			return;
		}
		String name = wardrobe.find(garmentId.get()).map(g -> g.displayName()).orElse("마지막 옷");
		SizeChartView chart = sizeCharts.read(garmentId.get(), screenshot, intent.ownedSize());
		memory.rememberSizeChart(chart.id(), chatId);
		send(chatId, "사이즈표를 읽고 있어요 (" + name + "). 1분쯤 걸려요.", List.of());
	}

	/** @return true when the button belonged to a size chart */
	public boolean button(long chatId, String data) {
		if (data == null || !data.startsWith(BUTTON_PREFIX)) {
			return false;
		}
		String[] parts = data.substring(BUTTON_PREFIX.length()).split(":", 2);
		if (parts.length != 2) {
			return true;
		}
		UUID chartId;
		try {
			chartId = UUID.fromString(parts[0]);
		}
		catch (IllegalArgumentException e) {
			return true;
		}
		if (memory.chatOfSizeChart(chartId).filter(c -> c == chatId).isEmpty()) {
			return true;
		}
		var chart = sizeCharts.find(chartId);
		if (chart.isEmpty()) {
			return true;
		}
		try {
			SizeChartView saved = "READY".equals(chart.get().status()) ? sizeCharts.chooseSize(chartId, parts[1])
					: sizeCharts.confirm(chartId, null, parts[1]);
			send(chatId, saved(saved), List.of());
		}
		catch (DomainException e) {
			send(chatId, "저장하지 못했어요. 웹 앱의 내 옷장에서 확인해 주세요.", List.of());
		}
		return true;
	}

	@ApplicationModuleListener
	void on(SizeChartRead event) {
		var chatId = memory.chatOfSizeChart(event.sizeChartId());
		if (chatId.isEmpty() || gateway.getIfAvailable() == null) {
			return;
		}
		SizeChartView chart = sizeCharts.find(event.sizeChartId()).orElse(null);
		if (chart == null) {
			return;
		}
		long chat = chatId.get();
		switch (chart.status()) {
			case "CONFIRMED" -> send(chat, saved(chart), List.of());
			case "READY" -> send(chat, "사이즈표를 읽었어요. 산 사이즈를 골라 주세요.\n\n" + table(chart), sizeButtons(chart, ""));
			case "NEEDS_REVIEW" -> {
				StringBuilder text = new StringBuilder("확인이 필요해요:\n");
				chart.warnings().forEach(w -> text.append("- ").append(SizeChartText.warning(w)).append('\n'));
				text.append('\n').append(table(chart)).append("\n\n숫자가 맞으면 산 사이즈를 눌러 저장하세요. 틀렸으면 웹 앱의 내 옷장에서 고칠 수 있어요.");
				send(chat, text.toString(), sizeButtons(chart, " 저장"));
			}
			case "FAILED" -> send(chat, "NOT_A_SIZE_CHART".equals(chart.errorCode())
					? "사이즈표를 찾지 못했어요. 표가 보이게 다시 캡처해 주세요." : "사이즈표를 읽지 못했어요. 잠시 뒤 다시 보내 주세요.", List.of());
			default -> {
			}
		}
	}

	private static String saved(SizeChartView chart) {
		var owned = chart.rows().stream().filter(r -> r.label().equals(chart.ownedSize())).findFirst();
		return chart.ownedSize() + " 사이즈로 저장했어요\n" + owned.map(r -> SizeChartText.measurements(r.cm())).orElse("")
				+ "\n(cm, 가슴·허리 같은 너비는 단면)";
	}

	private static String table(SizeChartView chart) {
		return SizeChartText.table(chart.rows().stream().map(SizeChartView.MeasuredSize::label).toList(),
				chart.rows().stream().map(SizeChartView.MeasuredSize::cm).toList());
	}

	private static List<List<MessengerGateway.Button>> sizeButtons(SizeChartView chart, String suffix) {
		List<List<MessengerGateway.Button>> rows = new ArrayList<>();
		List<MessengerGateway.Button> row = new ArrayList<>();
		for (SizeChartView.MeasuredSize r : chart.rows()) {
			row.add(new MessengerGateway.Button(r.label() + suffix, BUTTON_PREFIX + chart.id() + ":" + r.label()));
			if (row.size() == BUTTONS_PER_ROW) {
				rows.add(row);
				row = new ArrayList<>();
			}
		}
		if (!row.isEmpty()) {
			rows.add(row);
		}
		return rows;
	}

	private void send(long chatId, String text, List<List<MessengerGateway.Button>> buttons) {
		MessengerGateway chat = gateway.getIfAvailable();
		if (chat != null) {
			chat.sendText(chatId, text, buttons);
		}
	}

}
