package com.aifashion.publishing.application;

import com.aifashion.publishing.application.port.InstagramGateway;
import com.aifashion.publishing.application.port.PublishException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Refreshes the Instagram token when it is due. Both beans exist only when Instagram is configured; without them this
 * does nothing. Kept here so the clock that triggers it does not reach the gateway port (review of 2026-11-30).
 */
@Component
public class InstagramTokenRefresh {

	private static final Logger log = LoggerFactory.getLogger(InstagramTokenRefresh.class);

	private final ObjectProvider<InstagramTokens> tokens;
	private final ObjectProvider<InstagramGateway> instagram;

	InstagramTokenRefresh(ObjectProvider<InstagramTokens> tokens, ObjectProvider<InstagramGateway> instagram) {
		this.tokens = tokens;
		this.instagram = instagram;
	}

	/** Never throws: a failure is logged and tried again on the next call. */
	public void refreshIfDue() {
		InstagramTokens known = tokens.getIfAvailable();
		InstagramGateway gateway = instagram.getIfAvailable();
		if (known == null || gateway == null) {
			return;
		}
		try {
			known.refreshIfDue(gateway);
		}
		catch (PublishException e) {
			// tried again on the next call; the message never carries the token
			log.warn("could not refresh the Instagram token ({}): {}{}", e.code(), e.getMessage(), known.expiresAt()
				.map(at -> "; the current one is valid until " + at)
				.orElse("; put a new token in .env within 60 days of making this one"));
		}
		catch (RuntimeException e) {
			log.warn("could not refresh the Instagram token", e);
		}
	}

}
