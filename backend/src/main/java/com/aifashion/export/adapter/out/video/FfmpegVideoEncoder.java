package com.aifashion.export.adapter.out.video;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import com.aifashion.export.application.port.VideoEncoder;
import com.aifashion.export.domain.ReelTimeline;
import com.aifashion.export.domain.VideoProbe;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.stereotype.Component;

/**
 * Builds the reel in two passes so text never shimmers: each scene zooms only its photo layer (rendered at 2×) and lays
 * the still text layer on top; then the scenes are joined with crossfades and encoded once (RENDERING-PIPELINE §5).
 */
@Component
public class FfmpegVideoEncoder implements VideoEncoder {

	private final JsonMapper json;

	public FfmpegVideoEncoder(JsonMapper json) {
		this.json = json;
	}

	@Override
	public void encode(List<Scene> scenes, ReelTimeline timeline, Path output) {
		try {
			Path dir = Files.createDirectories(output.getParent().resolve("scenes"));
			List<Path> clips = new ArrayList<>();
			for (int i = 0; i < scenes.size(); i++) {
				clips.add(scene(scenes.get(i), timeline.sceneFrames().get(i), timeline, dir.resolve("scene-%02d.mp4".formatted(i + 1))));
			}
			join(clips, timeline, output);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private Path scene(Scene s, int frames, ReelTimeline t, Path out) {
		int fps = t.fps();
		double z = s.zoom() - 1;
		String zoomExpr = switch (s.motion()) {
			case ZOOM_IN -> String.format(Locale.ROOT, "1+%.5f*on/%d", z, frames - 1);
			case ZOOM_OUT -> String.format(Locale.ROOT, "%.5f-%.5f*on/%d", 1 + z, z, frames - 1);
			case STILL -> "1";
		};
		String filter = ("[0:v]scale=%d:%d,zoompan=z='%s':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=%d:s=%dx%d:fps=%d[p];"
				+ "[1:v]format=rgba[o];[p][o]overlay=0:0:format=auto:shortest=1,format=yuv420p[v]")
			.formatted(t.width() * 2, t.height() * 2, zoomExpr, frames, t.width(), t.height(), fps);
		// the photo is a single frame that zoompan stretches over the scene; the text layer is looped to match
		run(List.of("ffmpeg", "-y", "-loglevel", "error", "-i", s.photo().toString(), "-loop", "1", "-framerate", String.valueOf(fps), "-i", s.overlay().toString(),
				"-filter_complex", filter, "-map", "[v]", "-frames:v", String.valueOf(frames), "-c:v",
				"libx264", "-preset", "medium", "-crf", "14", "-pix_fmt", "yuv420p", out.toString()));
		return out;
	}

	private void join(List<Path> clips, ReelTimeline t, Path output) {
		List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-loglevel", "error"));
		for (Path clip : clips) {
			cmd.addAll(List.of("-i", clip.toString()));
		}
		StringBuilder f = new StringBuilder();
		String prev = "[0:v]";
		double fade = t.seconds(t.crossfadeFrames());
		for (int i = 1; i < clips.size(); i++) {
			String next = i == clips.size() - 1 ? "[xf]" : "[x" + i + "]";
			f.append(prev).append("[").append(i).append(":v]xfade=transition=fade:duration=")
				.append(String.format(Locale.ROOT, "%.4f", fade))
				.append(":offset=")
				.append(String.format(Locale.ROOT, "%.4f", t.seconds(t.fadeOffsetFrames(i))))
				.append(next)
				.append(';');
			prev = next;
		}
		// sRGB slides → BT.709 video; tagging alone would shift colors (RENDERING-PIPELINE §5.3)
		f.append("[xf]colorspace=all=bt709:iall=bt601-6-625:fast=1,format=yuv420p[v]");
		cmd.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]", "-frames:v", String.valueOf(t.totalFrames()),
				"-r", String.valueOf(t.fps()), "-c:v", "libx264", "-profile:v", "high", "-level", "4.1", "-preset", "slow",
				"-crf", "18", "-g", String.valueOf(t.fps()), "-pix_fmt", "yuv420p", "-color_primaries", "bt709",
				"-color_trc", "bt709", "-colorspace", "bt709", "-movflags", "+faststart", "-an", output.toString()));
		run(cmd);
	}

	@Override
	public VideoProbe probe(Path video) {
		String out = run(List.of("ffprobe", "-v", "error", "-count_frames", "-select_streams", "v:0", "-show_entries",
				"stream=width,height,codec_name,profile,pix_fmt,r_frame_rate,nb_read_frames:format=duration", "-of", "json",
				video.toString()));
		JsonNode root = json.readTree(out);
		JsonNode s = root.path("streams").path(0);
		return new VideoProbe(s.path("width").asInt(), s.path("height").asInt(), s.path("codec_name").asString(),
				s.path("profile").asString(), s.path("pix_fmt").asString(), s.path("r_frame_rate").asString(),
				s.path("nb_read_frames").asInt(), root.path("format").path("duration").asDouble(), moovFirst(video));
	}

	/** faststart: the moov atom comes before mdat, so phones can start playing before the download ends. */
	private static boolean moovFirst(Path video) {
		try (var in = Files.newInputStream(video)) {
			byte[] head = in.readNBytes(1 << 16);
			String s = new String(head, StandardCharsets.ISO_8859_1);
			int moov = s.indexOf("moov");
			int mdat = s.indexOf("mdat");
			return moov >= 0 && (mdat < 0 || moov < mdat);
		}
		catch (IOException e) {
			return false;
		}
	}

	private static final java.time.Duration TIME_LIMIT = java.time.Duration.ofMinutes(10);

	private static String run(List<String> command) {
		Path log = null;
		Process p = null;
		try {
			// the output goes to a file: reading the pipe to its end would wait for as long as ffmpeg lives,
			// and the time limit below would never be reached
			log = Files.createTempFile("ffmpeg-", ".log");
			p = new ProcessBuilder(command).redirectErrorStream(true)
				.redirectInput(ProcessBuilder.Redirect.from(new java.io.File("/dev/null")))
				.redirectOutput(log.toFile())
				.start();
			if (!p.waitFor(TIME_LIMIT.toMillis(), TimeUnit.MILLISECONDS)) {
				throw new IllegalStateException(command.getFirst() + " did not finish within " + TIME_LIMIT);
			}
			String output = Files.readString(log, StandardCharsets.UTF_8);
			if (p.exitValue() != 0) {
				throw new IllegalStateException(command.getFirst() + " failed: " + output.lines().limit(5).toList());
			}
			return output;
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("interrupted", e);
		}
		finally {
			if (p != null && p.isAlive()) {
				p.destroyForcibly();
			}
			if (log != null) {
				try {
					Files.deleteIfExists(log);
				}
				catch (IOException ignored) {
					// a leftover log in the temp folder harms nothing
				}
			}
		}
	}

}
