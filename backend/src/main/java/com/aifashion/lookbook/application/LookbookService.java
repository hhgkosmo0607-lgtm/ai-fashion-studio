package com.aifashion.lookbook.application;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.lookbook.api.StylePreset;
import com.aifashion.lookbook.application.port.LookbookRepository;
import com.aifashion.lookbook.domain.Lookbook;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LookbookService implements Lookbooks {

	private final LookbookRepository lookbooks;
	private final Wardrobe wardrobe;
	private final Clock clock;

	LookbookService(LookbookRepository lookbooks, Wardrobe wardrobe, Clock clock) {
		this.lookbooks = lookbooks;
		this.wardrobe = wardrobe;
		this.clock = clock;
	}

	@Override
	@Transactional
	public LookbookView create(String title, UUID anchorGarmentId, StylePreset preset, GenderMode genderMode) {
		var garment = wardrobe.find(anchorGarmentId).orElseThrow(() -> new NotFoundException("garment", anchorGarmentId));
		String name = title == null || title.isBlank() ? garment.displayName() + " 룩북" : title;
		var lookbook = Lookbook.start(Ids.newId(clock), name, anchorGarmentId, preset == null ? StylePreset.CLASSIC_HERITAGE : preset,
				genderMode == null ? GenderMode.MALE : genderMode, clock.instant());
		lookbooks.insert(lookbook);
		return view(lookbook);
	}

	@Transactional(readOnly = true)
	public List<LookbookView> recent() {
		return lookbooks.recent(50).stream().map(LookbookService::view).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<LookbookView> find(UUID lookbookId) {
		return lookbooks.findById(lookbookId).map(LookbookService::view);
	}

	@Override
	@Transactional
	public LookbookView advanceTo(UUID lookbookId, LookbookStatus target) {
		Lookbook lookbook = lookbooks.findById(lookbookId).orElseThrow(() -> new NotFoundException("lookbook", lookbookId));
		if (lookbook.status() == target) {
			return view(lookbook);
		}
		lookbook.advanceTo(target, clock.instant());
		lookbooks.update(lookbook);
		return view(lookbook);
	}

	@Transactional
	public LookbookView rename(UUID lookbookId, String title) {
		Lookbook lookbook = lookbooks.findById(lookbookId).orElseThrow(() -> new NotFoundException("lookbook", lookbookId));
		lookbook.rename(title, clock.instant());
		lookbooks.update(lookbook);
		return view(lookbook);
	}

	static LookbookView view(Lookbook l) {
		var s = l.snapshot();
		return new LookbookView(s.id(), s.title(), s.anchorGarmentId(), s.status(), s.stylePreset(), s.genderMode(),
				s.aiDisclosure(), s.createdAt(), s.updatedAt());
	}

}
