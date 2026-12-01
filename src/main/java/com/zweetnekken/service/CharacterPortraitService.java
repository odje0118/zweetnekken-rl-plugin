package com.zweetnekken.service;

import com.zweetnekken.api.ZweetnekkenApiClient;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Model;
import net.runelite.api.NPC;
import net.runelite.api.TextureProvider;
import net.runelite.api.Player;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.util.Filepath;

@Slf4j
@Singleton
public class CharacterPortraitService
{
	private static final int CYCLES_PER_FRAME = CharacterPortraitAnimation.FRAME_MILLIS / 20;
	private static final long ARM_TIMEOUT = TimeUnit.SECONDS.toNanos(20);
	private static final long CAPTURE_TIMEOUT = TimeUnit.SECONDS.toNanos(3);

	private final Client client;
	private final ZweetnekkenApiClient api;
	private final ClientThread clientThread;
	private final ScheduledExecutorService executor;
	private final Filepath directory;
	// Capture state is owned by the RuneLite client thread.
	private Recording recording;

	@Inject
	public CharacterPortraitService(Client client, ClientThread clientThread,
		ScheduledExecutorService executor, Filepath pluginDirectory, ZweetnekkenApiClient api)
	{
		this.client = client;
		this.api = api;
		this.clientThread = clientThread;
		this.executor = executor;
		directory = pluginDirectory.joinSegment("character-portraits");
	}

	public static String key(String rsn)
	{
		if (rsn == null) return null;
		String key = rsn.replace('\u00a0', ' ').replace('_', ' ').trim().toLowerCase(Locale.ROOT);
		return key.matches("[a-z0-9 -]{1,12}") ? key.replace(' ', '_') : null;
	}

	public CompletableFuture<Void> share(String key, boolean animated)
	{
		return CompletableFuture.supplyAsync(() ->
		{
			Filepath file = animated ? animationFile(key) : portraitFile(key);
			try (var input = file.openInputStream())
			{
				int max = ZweetnekkenApiClient.MAX_CHARACTER_PORTRAIT_BYTES;
				byte[] bytes = input.readNBytes(max + 1);
				if (bytes.length == 0 || bytes.length > max) throw new IOException("Onbekende of te grote profielfoto.");
				return bytes;
			}
			catch (IOException e)
			{
				throw new UncheckedIOException(e);
			}
		}, executor).thenCompose(bytes ->
		{
			CompletableFuture<Void> result = new CompletableFuture<>();
			api.uploadCharacterPortrait(key, bytes, animated, response ->
			{
				if (response.isSuccessful()) result.complete(null);
				else result.completeExceptionally(new IllegalStateException(response.error));
			});
			return result;
		});
	}

	public CompletableFuture<CharacterPortraitAnimation> loadShared(String key)
	{
		CompletableFuture<ZweetnekkenApiClient.PortraitPayload> response = new CompletableFuture<>();
		api.getCharacterPortrait(key, result -> response.complete(result.value));
		return response.thenApplyAsync(payload ->
		{
			if (payload == null) return null;
			try (var input = new ByteArrayInputStream(payload.bytes))
			{
				return payload.animated ? CharacterPortraitAnimation.read(input)
					: new CharacterPortraitAnimation(List.of(CharacterPortraitAnimation.readPng(input)));
			}
			catch (IOException e)
			{
				log.debug("Could not read shared character portrait", e);
				return null;
			}
		}, executor);
	}

	public CompletableFuture<BufferedImage> load(String key)
	{
		return CompletableFuture.supplyAsync(() ->
		{
			Filepath file = portraitFile(key);
			if (!file.isFile()) return null;
			try (var input = file.openInputStream())
			{
				BufferedImage image = ImageIO.read(input);
				return image != null && image.getWidth() == CharacterPortraitRenderer.SIZE
					&& image.getHeight() == CharacterPortraitRenderer.SIZE && image.getColorModel().hasAlpha()
					? image : null;
			}
			catch (IOException e)
			{
				log.debug("Could not read character portrait", e);
				return null;
			}
		}, executor);
	}

	public CompletableFuture<CharacterPortraitAnimation> loadAnimation(String key)
	{
		return CompletableFuture.supplyAsync(() ->
		{
			Filepath file = animationFile(key);
			if (!file.isFile()) return null;
			try
			{
				Filepath still = portraitFile(key);
				if (still.isFile() && file.getLastModifiedTime().compareTo(still.getLastModifiedTime()) <= 0) return null;
				try (var input = file.openInputStream())
				{
					return CharacterPortraitAnimation.read(input);
				}
			}
			catch (IOException e)
			{
				log.debug("Could not read character animation", e);
				return null;
			}
		}, executor);
	}

	public CompletableFuture<CharacterPortraitAnimation> recordAnimation(String key)
	{
		CompletableFuture<CharacterPortraitAnimation> result = new CompletableFuture<>();
		clientThread.invokeLater(() ->
		{
			Player player = currentPlayer(key);
			if (recording != null || player == null)
			{
				result.completeExceptionally(new IllegalStateException("Opname starten is nu niet mogelijk."));
				return;
			}
			recording = new Recording(key, result, player.getAnimation(), player.getAnimationFrame());
		});
		return result;
	}

	public void captureAnimationTick()
	{
		Recording capture = recording;
		if (capture == null) return;
		try
		{
			tick(capture);
		}
		catch (RuntimeException e)
		{
			recording = null;
			log.warn("Could not capture character animation", e);
			capture.result.completeExceptionally(new IllegalStateException("De opname is mislukt.", e));
		}
	}

	private void tick(Recording capture)
	{
		Player player = currentPlayer(capture.key);
		if (player == null)
		{
			cancelCapture("Opname gestopt doordat je niet meer bent ingelogd.");
			return;
		}

		long now = System.nanoTime();
		int animation = player.getAnimation();
		int frame = player.getAnimationFrame();
		if (capture.animation < 0)
		{
			if (now - capture.deadline >= 0)
			{
				cancelCapture("Geen nieuwe animatie gezien. Probeer het opnieuw.");
				return;
			}
			boolean started = animation >= 0 && (animation != capture.previousAnimation || frame < capture.previousFrame);
			capture.previousAnimation = animation;
			capture.previousFrame = frame;
			if (!started) return;

			capture.animation = animation;
			capture.deadline = now + CAPTURE_TIMEOUT;
			capture.nextCycle = client.getGameCycle();
		}
		else if (animation != capture.animation || frame < capture.previousFrame || now - capture.deadline >= 0)
		{
			finishCapture(capture);
			return;
		}

		capture.previousFrame = frame;
		int cycle = client.getGameCycle();
		if (cycle - capture.nextCycle < 0) return;
		Model model = player.getModel();
		if (model == null) return;

		TextureProvider textures = client.getTextureProvider();
		capture.poses.add(new CharacterPortraitRenderer(model, textures));
		if (capture.poses.size() == 1) capture.pet = snapshotPet(textures);
		capture.nextCycle = cycle + CYCLES_PER_FRAME;
		if (capture.poses.size() >= CharacterPortraitAnimation.MAX_FRAMES) finishCapture(capture);
	}

	private void finishCapture(Recording capture)
	{
		if (capture.poses.size() < 2)
		{
			cancelCapture("De animatie was te kort om op te nemen.");
			return;
		}
		CompletableFuture.supplyAsync(() ->
		{
			CharacterPortraitAnimation animation = new CharacterPortraitAnimation(
				CharacterPortraitRenderer.renderAnimation(capture.poses, capture.pet));
			try
			{
				save(animationFile(capture.key), animation::write);
			}
			catch (IOException e)
			{
				throw new UncheckedIOException(e);
			}
			return animation;
		}, executor).whenComplete((animation, error) ->
		{
			if (error == null) capture.result.complete(animation);
			else
			{
				log.warn("Could not save character animation", error);
				capture.result.completeExceptionally(new IllegalStateException("De animatie kon niet worden opgeslagen.", error));
			}
		});
		recording = null;
	}

	public void cancelAnimation()
	{
		clientThread.invoke(() -> cancelCapture("De opname is gestopt."));
	}

	private void cancelCapture(String message)
	{
		Recording capture = recording;
		recording = null;
		if (capture != null) capture.result.completeExceptionally(new IllegalStateException(message));
	}

	private Player currentPlayer(String key)
	{
		Player player = client.getGameState() == GameState.LOGGED_IN ? client.getLocalPlayer() : null;
		return player != null && key.equals(key(player.getName())) ? player : null;
	}

	private CharacterPortraitRenderer snapshotPet(TextureProvider textures)
	{
		NPC follower = client.getFollower();
		Model model = follower == null ? null : follower.getModel();
		return model == null ? null : new CharacterPortraitRenderer(model, textures);
	}

	public CompletableFuture<BufferedImage> update(String key)
	{
		CompletableFuture<BufferedImage> result = new CompletableFuture<>();
		clientThread.invokeLater(() ->
		{
			try
			{
				Player player = currentPlayer(key);
				Model model = player == null ? null : player.getModel();
				if (model == null) throw new IllegalStateException("Spelermodel is nog niet beschikbaar.");
				TextureProvider textures = client.getTextureProvider();
				CharacterPortraitRenderer character = new CharacterPortraitRenderer(model, textures);
				CharacterPortraitRenderer pet = snapshotPet(textures);
				CompletableFuture.supplyAsync(() -> renderAndSave(key, character, pet), executor)
					.whenComplete((image, error) ->
					{
						if (error == null) result.complete(image);
						else result.completeExceptionally(error);
					});
			}
			catch (RuntimeException e)
			{
				result.completeExceptionally(e);
			}
		});
		return result.whenComplete((image, error) ->
		{
			if (error != null) log.warn("Could not update character portrait", error);
		});
	}

	private BufferedImage renderAndSave(String key, CharacterPortraitRenderer character, CharacterPortraitRenderer pet)
	{
		BufferedImage image = character.render(pet);
		try
		{
			save(portraitFile(key), output ->
			{
				if (!ImageIO.write(image, "png", output)) throw new IOException("PNG encoder unavailable");
			});
			return image;
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}

	private Filepath portraitFile(String key)
	{
		return directory.joinSegment("rsn-" + key + ".png");
	}

	private Filepath animationFile(String key)
	{
		return directory.joinSegment("rsn-" + key + ".frames.zip");
	}

	private void save(Filepath target, PortraitWriter writer) throws IOException
	{
		directory.createDirectories();
		Filepath temporary = directory.createTempFile("portrait-", ".tmp");
		try
		{
			try (var output = temporary.openOutputStream())
			{
				writer.write(output);
			}
			temporary.moveTo(target,
				StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		}
		finally
		{
			temporary.deleteIfExists();
		}
	}

	@FunctionalInterface
	private interface PortraitWriter
	{
		void write(OutputStream output) throws IOException;
	}

	private static final class Recording
	{
		final String key;
		final CompletableFuture<CharacterPortraitAnimation> result;
		final List<CharacterPortraitRenderer> poses = new ArrayList<>();
		long deadline = System.nanoTime() + ARM_TIMEOUT;
		int previousAnimation;
		int previousFrame;
		int animation = -1;
		int nextCycle;
		CharacterPortraitRenderer pet;

		Recording(String key, CompletableFuture<CharacterPortraitAnimation> result, int animation, int frame)
		{
			this.key = key;
			this.result = result;
			previousAnimation = animation;
			previousFrame = frame;
		}
	}

}
