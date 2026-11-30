package com.aifashion.publishing.adapter.in;

import com.aifashion.publishing.application.InstagramTokenRefresh;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Inbound adapter: twice a day the clock asks whether the Instagram token is due for its refresh. */
@Component
class TokenRefresher {

	private final InstagramTokenRefresh refresh;
	private final boolean scheduling;

	TokenRefresher(InstagramTokenRefresh refresh, @Value("${app.scheduling.enabled:true}") boolean scheduling) {
		this.refresh = refresh;
		this.scheduling = scheduling;
	}

	@Scheduled(initialDelayString = "PT3M", fixedDelayString = "PT12H")
	void refresh() {
		if (scheduling) {
			refresh.refreshIfDue();
		}
	}

}
