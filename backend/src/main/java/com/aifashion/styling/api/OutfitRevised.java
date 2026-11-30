package com.aifashion.styling.api;

import java.util.UUID;

/** An outfit's items changed (O2): images made for earlier revisions no longer show this outfit. */
public record OutfitRevised(UUID lookbookId, UUID outfitId, int revision) {
}
