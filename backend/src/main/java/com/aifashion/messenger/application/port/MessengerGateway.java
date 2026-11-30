package com.aifashion.messenger.application.port;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * Port to a chat service (Telegram today). Provider DTOs never leave the adapter; failures surface as
 * {@link MessengerException}.
 */
public interface MessengerGateway {

	/**
	 * Waits up to {@code wait} for new messages after {@code offset} (exclusive). Returns an empty list on timeout.
	 */
	List<Incoming> poll(long offset, Duration wait);

	/** @param buttons rows of buttons shown under the message; empty for none */
	void sendText(long chatId, String text, List<List<Button>> buttons);

	/** Up to 10 photos as one album; the caption goes on the first. Photos may be recompressed by the service. */
	void sendPhotos(long chatId, List<Path> photos, String caption);

	/** Up to 10 files as one group, delivered byte for byte (original quality). */
	void sendDocuments(long chatId, List<Path> files, String caption);

	void sendVideo(long chatId, Path video, String caption);

	/** Bytes of a file the user sent (photo or document). */
	byte[] download(String fileId);

	/** Acknowledges a button press so the client stops its spinner; {@code text} may be null. */
	void answerButton(String callbackId, String text);

	/**
	 * One incoming update. Exactly one of: text/command, photo, document, button press.
	 *
	 * @param photoFileId the largest size of a sent photo
	 * @param documentFileId an image sent as a file (no recompression)
	 * @param callbackData the data of the pressed button
	 */
	record Incoming(long updateId, long chatId, String text, String caption, String photoFileId, String documentFileId,
			String documentMime, String callbackId, String callbackData) {
	}

	record Button(String label, String data) {
	}

}
