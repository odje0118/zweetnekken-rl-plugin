package com.zweetnekken.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;

/** A short clip of transparent, equally spaced portrait frames. */
public final class CharacterPortraitAnimation
{
	public static final int FRAME_MILLIS = 40;
	static final int MAX_FRAMES = 60;
	private static final int MAX_PNG_BYTES = 512 * 1024;
	private final List<BufferedImage> frames;

	CharacterPortraitAnimation(List<BufferedImage> frames)
	{
		this.frames = List.copyOf(frames);
	}

	public List<BufferedImage> frames()
	{
		return frames;
	}

	void write(OutputStream output) throws IOException
	{
		try (ZipOutputStream zip = new ZipOutputStream(output))
		{
			for (int i = 0; i < frames.size(); i++)
			{
				ByteArrayOutputStream png = new ByteArrayOutputStream();
				if (!ImageIO.write(frames.get(i), "png", png)) throw new IOException("PNG encoder unavailable");
				zip.putNextEntry(new ZipEntry(entryName(i)));
				png.writeTo(zip);
				zip.closeEntry();
			}
		}
	}

	static CharacterPortraitAnimation read(InputStream input) throws IOException
	{
		List<BufferedImage> frames = new ArrayList<>();
		try (ZipInputStream zip = new ZipInputStream(input))
		{
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null)
			{
				if (frames.size() >= MAX_FRAMES || !entryName(frames.size()).equals(entry.getName()))
					throw new IOException("Unexpected portrait frame");
				byte[] png = zip.readNBytes(MAX_PNG_BYTES + 1);
				if (png.length > MAX_PNG_BYTES) throw new IOException("Portrait frame exceeds size limit");
				frames.add(readPng(new ByteArrayInputStream(png)));
			}
		}
		if (frames.size() < 2) throw new IOException("Not enough frames");
		return new CharacterPortraitAnimation(frames);
	}

	static BufferedImage readPng(InputStream png) throws IOException
	{
		try (var stream = ImageIO.createImageInputStream(png))
		{
			var readers = ImageIO.getImageReaders(stream);
			if (!readers.hasNext()) throw new IOException("Missing portrait image");
			var reader = readers.next();
			try
			{
				reader.setInput(stream);
				if (!"png".equalsIgnoreCase(reader.getFormatName()) || reader.getWidth(0) != CharacterPortraitRenderer.SIZE
					|| reader.getHeight(0) != CharacterPortraitRenderer.SIZE)
					throw new IOException("Unexpected portrait image format");
				BufferedImage image = reader.read(0);
				if (!image.getColorModel().hasAlpha()) throw new IOException("Missing portrait alpha channel");
				return image;
			}
			finally
			{
				reader.dispose();
			}
		}
	}

	private static String entryName(int index)
	{
		return "frame-" + index + ".png";
	}
}
