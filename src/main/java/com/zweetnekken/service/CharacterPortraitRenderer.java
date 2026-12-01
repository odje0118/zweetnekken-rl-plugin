package com.zweetnekken.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.JagexColor;
import net.runelite.api.Model;
import net.runelite.api.TextureProvider;

/** An orthographic software renderer for a detached snapshot of a RuneLite model. */
final class CharacterPortraitRenderer
{
	static final int SIZE = 256;
	private static final int RASTER_SIZE = SIZE * 2;
	private static final int PADDING = 4;
	private static final double PET_GAP = 6;
	private static final double YAW = Math.toRadians(20);
	private static final double PITCH = Math.toRadians(20);

	private final Vertex[] vertices;
	private final List<Face> faces = new ArrayList<>();

	// Called on the client thread. All data needed by render() is owned by this snapshot.
	CharacterPortraitRenderer(Model model, TextureProvider textures)
	{
		float[] x = model.getVerticesX();
		float[] y = model.getVerticesY();
		float[] z = model.getVerticesZ();
		vertices = new Vertex[model.getVerticesCount()];
		for (int i = 0; i < vertices.length; i++)
		{
			vertices[i] = new Vertex(x[i], y[i], z[i]);
		}

		int[] a = model.getFaceIndices1();
		int[] b = model.getFaceIndices2();
		int[] c = model.getFaceIndices3();
		int[] colorA = model.getFaceColors1();
		int[] colorB = model.getFaceColors2();
		int[] colorC = model.getFaceColors3();
		byte[] transparencies = model.getFaceTransparencies();
		short[] textureIds = model.getFaceTextures();
		Map<Integer, Texture> loaded = new HashMap<>();
		double brightness = textures.getBrightness();

		for (int i = 0; i < model.getFaceCount(); i++)
		{
			int alpha = transparencies == null ? 255 : 255 - Byte.toUnsignedInt(transparencies[i]);
			if (colorC[i] == -2 || alpha == 0) continue;

			int textureId = textureIds == null || textureIds[i] == -1 ? -1 : Short.toUnsignedInt(textureIds[i]);
			Texture texture = textureId < 0 ? null : loaded.computeIfAbsent(textureId, id -> new Texture(textures, id));
			int[] corners = {a[i], b[i], c[i]};
			int[] colors = {colorA[i], colorC[i] == -1 ? colorA[i] : colorB[i],
				colorC[i] == -1 ? colorA[i] : colorC[i]};
			for (int j = 0; j < 3; j++)
			{
				colors[j] = texture == null ? rgb(colors[j], brightness) : grey(colors[j]);
			}
			double[][] uv = texture == null ? null : textureCoordinates(model, i, corners);
			faces.add(new Face(corners, colors, uv, texture, alpha));
		}
	}

	private double[][] textureCoordinates(Model model, int face, int[] corners)
	{
		double[][] uv = {{0, 0}, {1, 0}, {0, 1}};
		byte[] mapping = model.getTextureFaces();
		if (mapping == null || mapping[face] == -1) return uv;

		int index = Byte.toUnsignedInt(mapping[face]);
		Vertex origin = vertices[model.getTexIndices1()[index]];
		Vertex axisU = vertices[model.getTexIndices2()[index]].minus(origin);
		Vertex axisV = vertices[model.getTexIndices3()[index]].minus(origin);
		double uu = axisU.dot(axisU);
		double uvDot = axisU.dot(axisV);
		double vv = axisV.dot(axisV);
		double determinant = uu * vv - uvDot * uvDot;
		if (determinant <= 0) return uv;

		for (int i = 0; i < 3; i++)
		{
			Vertex offset = vertices[corners[i]].minus(origin);
			double alongU = offset.dot(axisU);
			double alongV = offset.dot(axisV);
			uv[i][0] = (alongU * vv - alongV * uvDot) / determinant;
			uv[i][1] = (alongV * uu - alongU * uvDot) / determinant;
		}
		return uv;
	}

	BufferedImage render(CharacterPortraitRenderer pet)
	{
		ProjectedModel subject = projectModel();
		ProjectedModel companion = placePet(pet, subject.bounds());
		return renderScene(subject, companion, sceneBounds(subject.bounds(), companion));
	}

	static List<BufferedImage> renderAnimation(List<CharacterPortraitRenderer> poses, CharacterPortraitRenderer pet)
	{
		List<ProjectedModel> subjects = new ArrayList<>();
		Rectangle2D bounds = null;
		for (CharacterPortraitRenderer pose : poses)
		{
			ProjectedModel subject = pose.projectModel();
			subjects.add(subject);
			bounds = bounds == null ? subject.bounds() : bounds.createUnion(subject.bounds());
		}
		ProjectedModel companion = placePet(pet, bounds);
		Rectangle2D frame = sceneBounds(bounds, companion);
		List<BufferedImage> frames = new ArrayList<>();
		for (ProjectedModel subject : subjects) frames.add(renderScene(subject, companion, frame));
		return frames;
	}

	private ProjectedModel projectModel()
	{
		if (faces.isEmpty()) throw new IllegalStateException("Model has no visible faces");
		return new ProjectedModel(project(), faces);
	}

	private static ProjectedModel placePet(CharacterPortraitRenderer pet, Rectangle2D playerBounds)
	{
		if (pet == null || pet.faces.isEmpty()) return null;

		Vertex[] vertices = pet.project();
		Rectangle2D petBounds = bounds(vertices, pet.faces);
		double offsetX = playerBounds.getMaxX() + PET_GAP - petBounds.getMinX();
		double offsetY = playerBounds.getMaxY() - petBounds.getMaxY();
		for (int i = 0; i < vertices.length; i++)
		{
			Vertex p = vertices[i];
			vertices[i] = new Vertex(p.x + offsetX, p.y + offsetY, p.z);
		}
		return new ProjectedModel(vertices, pet.faces);
	}

	private static Rectangle2D sceneBounds(Rectangle2D subject, ProjectedModel companion)
	{
		return companion == null ? subject : subject.createUnion(companion.bounds());
	}

	private static BufferedImage renderScene(ProjectedModel subject, ProjectedModel companion, Rectangle2D frame)
	{
		int petStart = subject.vertices.length;
		Vertex[] projected = Arrays.copyOf(subject.vertices, petStart + (companion == null ? 0 : companion.vertices.length));
		List<Face> sceneFaces = new ArrayList<>(subject.faces);
		if (companion != null)
		{
			System.arraycopy(companion.vertices, 0, projected, petStart, companion.vertices.length);
			for (Face face : companion.faces)
			{
				int[] corners = {face.corners[0] + petStart, face.corners[1] + petStart, face.corners[2] + petStart};
				sceneFaces.add(new Face(corners, face.colors, face.uv, face.texture, face.alpha));
			}
		}

		double span = Math.max(frame.getWidth(), frame.getHeight());
		if (!(span > 0) || !Double.isFinite(span)) throw new IllegalStateException("Invalid model bounds");
		double scale = (SIZE - 2 * PADDING) * (RASTER_SIZE / (double) SIZE) / span;
		for (int i = 0; i < projected.length; i++)
		{
			Vertex p = projected[i];
			projected[i] = new Vertex(RASTER_SIZE / 2.0 + (p.x - frame.getCenterX()) * scale,
				RASTER_SIZE / 2.0 + (p.y - frame.getCenterY()) * scale, p.z);
		}

		BufferedImage raster = new BufferedImage(RASTER_SIZE, RASTER_SIZE, BufferedImage.TYPE_INT_ARGB);
		int[] pixels = ((DataBufferInt) raster.getRaster().getDataBuffer()).getData();
		double[] depth = new double[pixels.length];
		Arrays.fill(depth, Double.POSITIVE_INFINITY);
		List<Face> translucent = new ArrayList<>();
		for (Face face : sceneFaces)
		{
			if (face.alpha == 255) draw(face, projected, pixels, depth);
			else translucent.add(face);
		}
		// Blend translucent faces back to front, testing against the opaque depth buffer.
		Vertex[] sceneVertices = projected;
		translucent.sort(Comparator.comparingDouble((Face face) -> face.depth(sceneVertices)).reversed());
		for (Face face : translucent) draw(face, projected, pixels, depth);
		for (int pixel : pixels)
		{
			if (pixel != 0)
			{
				BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
				Graphics2D graphics = image.createGraphics();
				try
				{
					graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
					graphics.drawImage(raster, 0, 0, SIZE, SIZE, null);
				}
				finally
				{
					graphics.dispose();
				}
				return image;
			}
		}
		throw new IllegalStateException("Model produced an empty portrait");
	}

	private Vertex[] project()
	{
		Vertex[] projected = new Vertex[vertices.length];
		for (int i = 0; i < vertices.length; i++)
		{
			Vertex p = vertices[i];
			double x = p.x * Math.cos(YAW) - p.z * Math.sin(YAW);
			double z = p.x * Math.sin(YAW) + p.z * Math.cos(YAW);
			projected[i] = new Vertex(x, p.y * Math.cos(PITCH) - z * Math.sin(PITCH),
				p.y * Math.sin(PITCH) + z * Math.cos(PITCH));
		}
		return projected;
	}

	private static Rectangle2D bounds(Vertex[] projected, List<Face> faces)
	{
		Vertex first = projected[faces.get(0).corners[0]];
		Rectangle2D bounds = new Rectangle2D.Double(first.x, first.y, 0, 0);
		for (Face face : faces)
		{
			for (int index : face.corners)
			{
				Vertex p = projected[index];
				bounds.add(p.x, p.y);
			}
		}
		return bounds;
	}

	private static void draw(Face face, Vertex[] vertices, int[] pixels, double[] depth)
	{
		Vertex a = vertices[face.corners[0]];
		Vertex b = vertices[face.corners[1]];
		Vertex c = vertices[face.corners[2]];
		double area = edge(a, b, c.x, c.y);
		// Render both sides so thin equipment is visible from either winding.
		if (Math.abs(area) < 1e-8) return;

		int minX = Math.max(0, (int) Math.floor(Math.min(a.x, Math.min(b.x, c.x))));
		int minY = Math.max(0, (int) Math.floor(Math.min(a.y, Math.min(b.y, c.y))));
		int maxX = Math.min(RASTER_SIZE - 1, (int) Math.ceil(Math.max(a.x, Math.max(b.x, c.x))));
		int maxY = Math.min(RASTER_SIZE - 1, (int) Math.ceil(Math.max(a.y, Math.max(b.y, c.y))));
		for (int y = minY; y <= maxY; y++)
		{
			for (int x = minX; x <= maxX; x++)
			{
				double wa = edge(b, c, x + .5, y + .5) / area;
				double wb = edge(c, a, x + .5, y + .5) / area;
				double wc = edge(a, b, x + .5, y + .5) / area;
				if (wa < 0 || wb < 0 || wc < 0) continue;

				int offset = y * RASTER_SIZE + x;
				double z = wa * a.z + wb * b.z + wc * c.z;
				if (z >= depth[offset]) continue;

				int texel = 0xffffff;
				if (face.texture != null)
				{
					double u = wa * face.uv[0][0] + wb * face.uv[1][0] + wc * face.uv[2][0];
					double v = wa * face.uv[0][1] + wb * face.uv[1][1] + wc * face.uv[2][1];
					texel = face.texture.sample(u, v);
					if (texel == 0) continue;
				}

				int color = 0;
				for (int shift = 0; shift <= 16; shift += 8)
				{
					double light = wa * channel(face.colors[0], shift)
						+ wb * channel(face.colors[1], shift) + wc * channel(face.colors[2], shift);
					color |= (int) Math.round(light * channel(texel, shift) / 255) << shift;
				}

				if (face.alpha == 255)
				{
					depth[offset] = z;
					pixels[offset] = 0xff000000 | color;
				}
				else
				{
					pixels[offset] = blend(color, face.alpha, pixels[offset]);
				}
			}
		}
	}

	private static double edge(Vertex a, Vertex b, double x, double y)
	{
		return (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x);
	}

	private static int blend(int source, int alpha, int destination)
	{
		double remaining = (destination >>> 24) * (1 - alpha / 255.0);
		double combined = alpha + remaining;
		int result = (int) Math.round(combined) << 24;
		for (int shift = 0; shift <= 16; shift += 8)
		{
			result |= (int) Math.round((channel(source, shift) * alpha
				+ channel(destination, shift) * remaining) / combined) << shift;
		}
		return result;
	}

	private static int channel(int rgb, int shift)
	{
		return (rgb >>> shift) & 255;
	}

	private static int grey(int lightness)
	{
		return Math.min(255, Math.max(0, lightness * 2)) * 0x010101;
	}

	private static int rgb(int packed, double brightness)
	{
		short hsl = (short) packed;
		float hue = (JagexColor.unpackHue(hsl) + .5f) / 64;
		float saturation = (JagexColor.unpackSaturation(hsl) + .5f) / 8;
		float lightness = JagexColor.unpackLuminance(hsl) / 128f;
		float value = lightness + saturation * Math.min(lightness, 1 - lightness);
		int rgb = Color.HSBtoRGB(hue, value == 0 ? 0 : 2 * (1 - lightness / value), value);
		int adjusted = 0;
		for (int shift = 0; shift <= 16; shift += 8)
		{
			adjusted |= (int) (255 * Math.pow(channel(rgb, shift) / 255.0, brightness)) << shift;
		}
		return adjusted;
	}

	private static final class Vertex
	{
		final double x, y, z;

		Vertex(double x, double y, double z)
		{
			this.x = x;
			this.y = y;
			this.z = z;
		}

		Vertex minus(Vertex origin)
		{
			return new Vertex(x - origin.x, y - origin.y, z - origin.z);
		}

		double dot(Vertex other)
		{
			return x * other.x + y * other.y + z * other.z;
		}
	}

	private static final class ProjectedModel
	{
		final Vertex[] vertices;
		final List<Face> faces;

		ProjectedModel(Vertex[] vertices, List<Face> faces)
		{
			this.vertices = vertices;
			this.faces = faces;
		}

		Rectangle2D bounds()
		{
			return CharacterPortraitRenderer.bounds(vertices, faces);
		}
	}

	private static final class Face
	{
		final int[] corners;
		final int[] colors;
		final double[][] uv;
		final Texture texture;
		final int alpha;

		Face(int[] corners, int[] colors, double[][] uv, Texture texture, int alpha)
		{
			this.corners = corners;
			this.colors = colors;
			this.uv = uv;
			this.texture = texture;
			this.alpha = alpha;
		}

		double depth(Vertex[] vertices)
		{
			return (vertices[corners[0]].z + vertices[corners[1]].z + vertices[corners[2]].z) / 3;
		}
	}

	private static final class Texture
	{
		final int[] pixels;
		final int size;
		final int fallback;

		Texture(TextureProvider provider, int id)
		{
			int[] loaded = provider.load(id);
			size = loaded == null ? 0 : (int) Math.sqrt(loaded.length);
			pixels = size > 0 && size * size == loaded.length ? loaded.clone() : null;
			fallback = pixels == null ? Math.max(1, rgb(provider.getDefaultColor(id), provider.getBrightness())) : 0;
		}

		int sample(double u, double v)
		{
			if (pixels == null) return fallback;
			int x = Math.floorMod((int) Math.floor(u * size), size);
			int y = Math.floorMod((int) Math.floor(v * size), size);
			return pixels[y * size + x] & 0xffffff;
		}
	}
}
