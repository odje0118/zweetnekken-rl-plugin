package com.zweetnekken.ui;

import com.zweetnekken.model.ZweetnekkenModels;
import com.zweetnekken.service.CharacterPortraitAnimation;
import com.zweetnekken.service.CharacterPortraitService;
import com.zweetnekken.service.ZweetnekkenDataService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.event.HierarchyEvent;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.QuantityFormatter;

/** Public roster profile opened from a leaderboard member name. */
final class ZweetnekkenMemberProfilePanel extends JPanel
{
	private static final Color GOLD = ZweetnekkenTheme.GOLD;
	private static final Color MUTED = ZweetnekkenTheme.MUTED;
	private final ZweetnekkenDataService data;
	private final ItemManager itemManager;
	private final CharacterPortraitService characterPortraits;
	private final Consumer<String> backAction;
	private final JPanel content = new JPanel();
	private String memberName;
	private ZweetnekkenModels.Profile profile;
	private final JLabel memberAvatar = new JLabel();
	private final Timer avatarPlayback = new Timer(CharacterPortraitAnimation.FRAME_MILLIS, event -> memberAvatar.repaint());
	private boolean avatarAnimated;
	private final List<ZweetnekkenModels.Profile> linkedProfiles = new ArrayList<>();
	private final Map<String, ZweetnekkenModels.PvmDiaryStatus> diariesByRsn = new HashMap<>();
	private final Set<String> pendingDiaryRsns = new HashSet<>();
	private final Set<String> unavailableDiaryRsns = new HashSet<>();
	private boolean loading;
	private String message = "";
	private String diaryViewRsn;
	private String diaryCategory;
	private long requestGeneration;
	private String diaryCatalogueVersion;

	ZweetnekkenMemberProfilePanel(ZweetnekkenDataService data, ItemManager itemManager,
		CharacterPortraitService characterPortraits, Consumer<String> backAction)
	{
		this.data = data;
		this.itemManager = itemManager;
		this.characterPortraits = characterPortraits;
		this.backAction = backAction;
		setLayout(new BorderLayout());
		setOpaque(false);
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setOpaque(false);
		content.setAlignmentX(Component.LEFT_ALIGNMENT);
		add(content, BorderLayout.NORTH);
		memberAvatar.addHierarchyListener(event ->
		{
			if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) refreshAvatarPlayback();
		});
		render();
	}

	void load(String name)
	{
		memberName = name == null ? "" : name.trim();
		profile = null;
		memberAvatar.setIcon(null);
		avatarAnimated = false;
		refreshAvatarPlayback();
		linkedProfiles.clear();
		diariesByRsn.clear();
		pendingDiaryRsns.clear();
		unavailableDiaryRsns.clear();
		diaryViewRsn = null;
		diaryCategory = null;
		loading = true;
		message = "Profiel wordt geladen…";
		long generation = ++requestGeneration;
		render();
		data.lookupMemberProfile(memberName, result -> SwingUtilities.invokeLater(() ->
		{
			if (generation != requestGeneration) return;
			loading = false;
			if (result.isSuccessful() && result.value != null && result.value.member != null)
			{
				profile = result.value;
				message = "";
				loadMemberAvatar(generation, profile.member);
				loadDiaryStatus(generation, profile.member.name);
				loadLinkedProfiles(generation, profile);
			}
			else
			{
				profile = null;
				message = result.statusCode == 404
					? "Dit ledenprofiel is niet beschikbaar."
					: "Het ledenprofiel kon niet worden geladen.";
			}
			render();
		}));
	}

	private void loadMemberAvatar(long generation, ZweetnekkenModels.Member member)
	{
		String name = member.name == null ? memberName : member.name;
		String key = CharacterPortraitService.key(name);
		if (key == null)
		{
			loadRemoteAvatar(generation, name, member.avatarUrl);
			return;
		}
		characterPortraits.loadAnimation(key).whenComplete((animation, error) -> SwingUtilities.invokeLater(() ->
		{
			if (generation != requestGeneration) return;
			if (animation != null)
			{
				setMemberAvatar(generation, new ZweetnekkenPanel.CharacterPortraitIcon(animation.frames(), 80, 88), true);
				return;
			}
			characterPortraits.load(key).whenComplete((image, loadError) -> SwingUtilities.invokeLater(() ->
			{
				if (generation != requestGeneration) return;
				if (image == null) loadSharedAvatar(generation, key, name, member.avatarUrl);
				else setMemberAvatar(generation, new ZweetnekkenPanel.CharacterPortraitIcon(image, 80, 88), false);
			}));
		}));
	}

	private void loadSharedAvatar(long generation, String key, String name, String avatarUrl)
	{
		characterPortraits.loadShared(key).whenComplete((portrait, error) -> SwingUtilities.invokeLater(() ->
		{
			if (generation != requestGeneration) return;
			if (portrait == null)
			{
				loadRemoteAvatar(generation, name, avatarUrl);
				return;
			}
			setMemberAvatar(generation, new ZweetnekkenPanel.CharacterPortraitIcon(portrait.frames(), 80, 88),
				portrait.frames().size() > 1);
		}));
	}

	private void loadRemoteAvatar(long generation, String name, String avatarUrl)
	{
		data.loadProfileAvatar(name, avatarUrl, image -> SwingUtilities.invokeLater(() ->
		{
			if (generation != requestGeneration || image == null) return;
			setMemberAvatar(generation, new ImageIcon(ZweetnekkenPanel.scale(image, 64, 64)), false);
		}));
	}

	private void setMemberAvatar(long generation, Icon icon, boolean animated)
	{
		if (generation != requestGeneration) return;
		memberAvatar.setIcon(icon);
		avatarAnimated = animated;
		if (diaryViewRsn == null) render();
		refreshAvatarPlayback();
	}

	private void refreshAvatarPlayback()
	{
		if (avatarAnimated && memberAvatar.isShowing())
		{
			if (!avatarPlayback.isRunning()) avatarPlayback.start();
		}
		else
		{
			avatarPlayback.stop();
		}
	}

	private void render()
	{
		content.removeAll();
		if (diaryViewRsn != null)
		{
			renderDiaryPage();
			repaintContent();
			return;
		}
		JButton back = new JButton("‹  Leaderboards");
		back.setHorizontalAlignment(SwingConstants.LEFT);
		back.setForeground(ZweetnekkenTheme.TEXT);
		back.setBackground(ZweetnekkenTheme.BACKGROUND);
		back.setFont(ZweetnekkenTheme.font(true));
		back.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		back.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ZweetnekkenTheme.BORDER),
			BorderFactory.createEmptyBorder(7, 10, 7, 10)));
		back.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
		back.setAlignmentX(Component.LEFT_ALIGNMENT);
		back.addActionListener(e -> { if (backAction != null) backAction.accept(memberName); });
		content.add(back);
		content.add(Box.createVerticalStrut(10));

		if (loading || profile == null)
		{
			content.add(messageLabel(message));
			repaintContent();
			return;
		}

		content.add(memberCard());
		content.add(Box.createVerticalStrut(8));
		content.add(recentItemsCard("Recente drops", profile.recentDrops, true));
		content.add(Box.createVerticalStrut(8));
		content.add(recentItemsCard("Recente collection logs", profile.recentCollections, false));
		content.add(Box.createVerticalStrut(8));
		if (data.pvmDiaryConfig() != null)
		{
			content.add(pvmDiaryCard(profile.member.name, diaryStatus(profile.member.name)));
			content.add(Box.createVerticalStrut(8));
		}
		content.add(combatAchievementsCard(profile.combatAchievements));
		content.add(Box.createVerticalStrut(8));
		content.add(collectionLogCard(profile.collectionLog));
		for (ZweetnekkenModels.Profile linkedProfile : linkedProfiles)
		{
			if (linkedProfile == null || linkedProfile.member == null) continue;
			content.add(Box.createVerticalStrut(10));
			content.add(label(linkedProfile.member.name, true, ZweetnekkenTheme.TEXT));
			content.add(Box.createVerticalStrut(5));
			content.add(combatAchievementsCard(linkedProfile.combatAchievements));
			content.add(Box.createVerticalStrut(8));
			content.add(collectionLogCard(linkedProfile.collectionLog));
		}
		repaintContent();
	}

	private void loadLinkedProfiles(long generation, ZweetnekkenModels.Profile baseProfile)
	{
		if (baseProfile.member == null || baseProfile.member.linkedNames == null) return;
		Set<String> seen = new LinkedHashSet<>();
		seen.add(normalizeRsn(baseProfile.member.name));
		for (String linkedName : baseProfile.member.linkedNames)
		{
			if (linkedName == null || linkedName.isBlank() || !seen.add(normalizeRsn(linkedName))) continue;
			data.lookupMemberProfile(linkedName, result -> SwingUtilities.invokeLater(() ->
			{
				if (generation != requestGeneration || result == null || !result.isSuccessful()
					|| result.value == null || result.value.member == null) return;
				linkedProfiles.add(result.value);
				render();
			}));
		}
	}

	void refreshDiaryAccess()
	{
		if (profile == null || profile.member == null) return;
		ZweetnekkenModels.PvmDiaryConfig catalogue = data.pvmDiaryConfig();
		String version = catalogue == null ? null : catalogue.catalogueVersion;
		if (java.util.Objects.equals(diaryCatalogueVersion, version)) return;
		diaryCatalogueVersion = version;
		diaryViewRsn = null;
		diaryCategory = null;
		diariesByRsn.clear();
		unavailableDiaryRsns.clear();
		render();
		loadDiaryStatus(requestGeneration, profile.member.name);
	}

	private void loadDiaryStatus(long generation, String rsn)
	{
		ZweetnekkenModels.PvmDiaryConfig catalogue = data.pvmDiaryConfig();
		if (catalogue == null) return;
		String version = catalogue.catalogueVersion;
		diaryCatalogueVersion = version;
		String key = normalizeRsn(rsn);
		if (key.isBlank() || diariesByRsn.containsKey(key) || pendingDiaryRsns.contains(key)
			|| unavailableDiaryRsns.contains(key)) return;
		pendingDiaryRsns.add(key);
		data.lookupMemberPvmDiary(rsn, result -> SwingUtilities.invokeLater(() ->
		{
			if (generation != requestGeneration) return;
			pendingDiaryRsns.remove(key);
			if (!java.util.Objects.equals(version, diaryCatalogueVersion))
			{
				loadDiaryStatus(generation, rsn);
				return;
			}
			if (result != null && result.isSuccessful() && result.value != null)
				diariesByRsn.put(key, result.value);
			else
				unavailableDiaryRsns.add(key);
			render();
		}));
	}

	private ZweetnekkenModels.PvmDiaryStatus diaryStatus(String rsn)
	{
		ZweetnekkenModels.PvmDiaryStatus progress = diariesByRsn.get(normalizeRsn(rsn));
		return progress == null ? null : data.pvmDiaryView(progress);
	}

	private static String normalizeRsn(String name)
	{
		return name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "").replace("-", "");
	}

	private JPanel memberCard()
	{
		ZweetnekkenModels.Standings standings = profile.standings;
		JPanel card = ZweetnekkenTheme.surface();
		card.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

		JPanel heading = new JPanel(new BorderLayout(8, 0));
		heading.setOpaque(false);
		heading.setAlignmentX(Component.LEFT_ALIGNMENT);
		if (memberAvatar.getIcon() != null)
		{
			heading.add(memberAvatar, BorderLayout.WEST);
		}

		JPanel identity = ZweetnekkenPanel.verticalPanel();
		identity.setOpaque(false);
		identity.add(label(profile.member.name == null ? memberName : profile.member.name, true, ZweetnekkenTheme.TEXT));
		identity.add(Box.createVerticalStrut(2));
		identity.add(label(standings == null ? "—" : ZweetnekkenMemberSearchPanel.displayRank(
			standings.currentRank, standings.pvmPoints, standings.clanPoints), false, GOLD));

		JPanel details = new JPanel(new GridBagLayout());
		details.setOpaque(false);
		GridBagConstraints constraints = new GridBagConstraints();
		constraints.weightx = 1;
		constraints.fill = GridBagConstraints.HORIZONTAL;
		details.add(identity, constraints);
		heading.add(details, BorderLayout.CENTER);
		card.add(heading);
		card.add(Box.createVerticalStrut(8));

		if (standings == null)
		{
			card.add(messageLabel("Punten en posities zijn niet beschikbaar."));
			return card;
		}
		JPanel stats = new JPanel(new BorderLayout(5, 0));
		stats.setOpaque(false);
		stats.setAlignmentX(Component.LEFT_ALIGNMENT);
		JPanel points = statColumn("PvM-punten", number(standings.pvmPoints), ZweetnekkenTheme.BLUE, SwingConstants.LEFT);
		points.add(Box.createVerticalStrut(7));
		points.add(label("Clanpunten", false, MUTED));
		points.add(label(number(standings.clanPoints), true, ZweetnekkenTheme.GREEN));
		JPanel ranks = statColumn("PvM-rank", position(standings.pvmRank), ZweetnekkenTheme.BLUE, SwingConstants.LEFT);
		ranks.add(Box.createVerticalStrut(7));
		ranks.add(label("Clanrank", false, MUTED));
		ranks.add(label(position(standings.clanRank), true, ZweetnekkenTheme.GREEN));
		stats.add(points, BorderLayout.WEST);
		stats.add(ranks, BorderLayout.EAST);
		card.add(stats);
		return card;
	}

	private JPanel recentItemsCard(String title, List<ZweetnekkenModels.RecentProfileItem> items, boolean showValue)
	{
		JPanel card = ZweetnekkenTheme.surface();
		card.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		card.add(label(title, true, ZweetnekkenTheme.TEXT));
		card.add(Box.createVerticalStrut(6));
		if (items == null)
		{
			card.add(messageLabel("Historie is nog niet beschikbaar."));
			return card;
		}

		JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		row.setOpaque(false);
		row.setAlignmentX(Component.LEFT_ALIGNMENT);
		items.stream()
			.filter(item -> item != null && item.itemId > 0)
			.sorted(Comparator.comparing(ZweetnekkenMemberProfilePanel::itemTime).reversed())
			.limit(4)
			.forEach(item -> row.add(recentItemTile(item, showValue)));
		if (row.getComponentCount() == 0) card.add(messageLabel("Geen recente items."));
		else card.add(row);
		return card;
	}

	private JPanel recentItemTile(ZweetnekkenModels.RecentProfileItem item, boolean showValue)
	{
		JPanel tile = new JPanel(new BorderLayout());
		tile.setOpaque(false);
		tile.setPreferredSize(new Dimension(44, showValue ? 49 : 34));

		JLabel icon = new JLabel("", SwingConstants.CENTER);
		icon.setPreferredSize(new Dimension(36, 32));
		AsyncBufferedImage image = itemManager.getImage(item.itemId);
		if (image != null) image.addTo(icon);

		String name = item.itemName == null || item.itemName.isBlank() ? "Item " + item.itemId : item.itemName;
		String time = formatUpdatedAt(item.occurredAt);
		String tooltip = Math.max(1, item.quantity) + " × " + name
			+ (item.source == null || item.source.isBlank() ? "" : " · " + item.source)
			+ (time.isEmpty() ? "" : " · " + time)
			+ (!showValue || item.totalValueGp == null ? "" : " · " + number(item.totalValueGp) + " GP");
		icon.setToolTipText(tooltip);
		tile.add(icon, BorderLayout.CENTER);
		if (showValue)
		{
			String total = item.totalValueGp == null ? "—" : QuantityFormatter.quantityToStackSize(item.totalValueGp);
			JLabel price = label(total, false, GOLD, SwingConstants.CENTER);
			price.setToolTipText(tooltip);
			tile.add(price, BorderLayout.SOUTH);
		}
		return tile;
	}

	private static Instant itemTime(ZweetnekkenModels.RecentProfileItem item)
	{
		if (item.occurredAt == null) return Instant.MIN;
		try
		{
			return OffsetDateTime.parse(item.occurredAt).toInstant();
		}
		catch (DateTimeParseException e)
		{
			return Instant.MIN;
		}
	}

	private JPanel combatAchievementsCard(ZweetnekkenModels.CombatAchievementProgress progress)
	{
		JPanel card = ZweetnekkenTheme.surface();
		card.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		card.add(label("Combat Achievements", true, ZweetnekkenTheme.TEXT));
		card.add(Box.createVerticalStrut(7));
		if (progress == null)
		{
			card.add(messageLabel("Combat Achievement-gegevens zijn nog niet gepubliceerd voor dit lid."));
			return card;
		}
		card.add(statRow("Tier", value(progress.currentTier), "Tasks", progress.completedTasks + " / " + progress.totalTasks, GOLD));
		card.add(Box.createVerticalStrut(4));
		card.add(statRow("Points", number(progress.totalPoints), "", number(progress.totalPossiblePoints), ZweetnekkenTheme.BLUE));
		JProgressBar bar = new JProgressBar(0, 1000);
		bar.setValue(progress.totalPossiblePoints <= 0 ? 0 : (int) Math.min(1000,
			Math.max(0, progress.totalPoints * 1000L / progress.totalPossiblePoints)));
		bar.setBorderPainted(false);
		bar.setBackground(new Color(52, 55, 58));
		bar.setForeground(ZweetnekkenTheme.BLUE);
		bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 7));
		card.add(Box.createVerticalStrut(6));
		card.add(bar);
		String updatedAt = formatUpdatedAt(progress.updatedAt);
		if (!updatedAt.isEmpty())
		{
			card.add(Box.createVerticalStrut(6));
			card.add(messageLabel("Synced " + updatedAt));
		}
		return card;
	}

	private JPanel pvmDiaryCard(String rsn, ZweetnekkenModels.PvmDiaryStatus status)
	{
		JPanel card = ZweetnekkenTheme.surface();
		card.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		card.add(label("PvM Diary", true, ZweetnekkenTheme.TEXT));
		card.add(Box.createVerticalStrut(6));
		String key = normalizeRsn(rsn);
		if (status == null)
		{
			card.add(messageLabel(pendingDiaryRsns.contains(key)
				? "PvM Diary wordt geladen…" : unavailableDiaryRsns.contains(key)
					? "PvM Diary kon niet worden geladen." : "PvM Diary is niet beschikbaar."));
			return card;
		}

		card.add(ZweetnekkenPvmDiaryPanel.pair("PvM-punten", number(status.earnedPoints) + " / " + number(status.totalPoints), GOLD));
		card.add(Box.createVerticalStrut(3));
		card.add(ZweetnekkenPvmDiaryPanel.pair("Voltooide tiers", status.completedTiers + " / " + status.totalTiers, ZweetnekkenTheme.GREEN));
		card.add(Box.createVerticalStrut(7));
		card.add(ZweetnekkenPvmDiaryPanel.progress(status.earnedPoints, status.totalPoints, GOLD));

		JButton diary = new JButton("Bekijk PvM Diary");
		diary.setFont(ZweetnekkenTheme.font(false));
		diary.setForeground(MUTED);
		diary.setBackground(ZweetnekkenTheme.BACKGROUND);
		diary.setFocusPainted(false);
		diary.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		diary.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ZweetnekkenTheme.BORDER),
			BorderFactory.createEmptyBorder(5, 8, 5, 8)));
		diary.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
		diary.setAlignmentX(Component.LEFT_ALIGNMENT);
		diary.addActionListener(e ->
		{
			diaryViewRsn = rsn;
			diaryCategory = null;
			render();
		});
		card.add(Box.createVerticalStrut(8));
		card.add(diary);
		return card;
	}

	private void renderDiaryPage()
	{
		JButton leaderboardBack = diaryBackButton("‹  Leaderboards");
		leaderboardBack.addActionListener(e -> { if (backAction != null) backAction.accept(memberName); });
		content.add(leaderboardBack);
		content.add(Box.createVerticalStrut(6));
		JButton profileBack = diaryBackButton("‹  Profiel");
		profileBack.addActionListener(e -> { diaryViewRsn = null; diaryCategory = null; render(); });
		content.add(profileBack);
		content.add(Box.createVerticalStrut(8));
		String rsn = diaryViewRsn;
		content.add(label(profileDisplayName(), true, ZweetnekkenTheme.TEXT));
		content.add(Box.createVerticalStrut(8));
		ZweetnekkenModels.PvmDiaryStatus status = diaryStatus(rsn);
		if (status == null)
		{
			String key = normalizeRsn(rsn);
			content.add(messageLabel(pendingDiaryRsns.contains(key)
				? "PvM Diary wordt geladen…" : "PvM Diary kon niet worden geladen."));
			return;
		}
		if (diaryCategory == null) renderDiaryCategories(status);
		else renderDiaryCategory(status, diaryCategory);
	}

	private String profileDisplayName()
	{
		LinkedHashSet<String> names = new LinkedHashSet<>();
		if (profile != null && profile.member != null && profile.member.name != null)
			names.add(profile.member.name);
		for (ZweetnekkenModels.Profile linked : linkedProfiles)
			if (linked != null && linked.member != null && linked.member.name != null)
				names.add(linked.member.name);
		return String.join(" / ", names);
	}

	private void renderDiaryCategories(ZweetnekkenModels.PvmDiaryStatus status)
	{
		for (ZweetnekkenModels.PvmDiaryCategory category : status.categories == null
			? java.util.Collections.<ZweetnekkenModels.PvmDiaryCategory>emptyList() : status.categories)
		{
			content.add(ZweetnekkenPvmDiaryPanel.categoryCard(category, () -> { diaryCategory = category.name; render(); }));
			content.add(Box.createVerticalStrut(8));
		}
	}

	private void renderDiaryCategory(ZweetnekkenModels.PvmDiaryStatus status, String categoryName)
	{
		JButton back = diaryBackButton("‹  Alle diaries");
		back.addActionListener(e -> { diaryCategory = null; render(); });
		content.add(back);
		content.add(Box.createVerticalStrut(8));
		JLabel title = label(categoryName.toUpperCase(Locale.ROOT), true, GOLD);
		content.add(title);
		content.add(Box.createVerticalStrut(8));
		ZweetnekkenModels.PvmDiaryCategory category = null;
		for (ZweetnekkenModels.PvmDiaryCategory candidate : status.categories == null
			? java.util.Collections.<ZweetnekkenModels.PvmDiaryCategory>emptyList() : status.categories)
			if (candidate.name != null && candidate.name.equalsIgnoreCase(categoryName)) { category = candidate; break; }
		if (category != null)
		{
			content.add(ZweetnekkenPvmDiaryPanel.categoryCard(category, null));
			content.add(Box.createVerticalStrut(8));
		}
		boolean found = false;
		for (ZweetnekkenModels.PvmDiaryActivity activity : status.activities == null
			? java.util.Collections.<ZweetnekkenModels.PvmDiaryActivity>emptyList() : status.activities)
		{
			if (activity == null || activity.category == null || !activity.category.equalsIgnoreCase(categoryName)) continue;
			found = true;
			content.add(ZweetnekkenPvmDiaryPanel.activityCard(activity));
			content.add(Box.createVerticalStrut(8));
		}
		if (!found) content.add(messageLabel("Er zijn nog geen activiteiten in deze categorie."));
	}

	private static JButton diaryBackButton(String text)
	{
		JButton button = new JButton(text);
		button.setHorizontalAlignment(SwingConstants.LEFT);
		button.setForeground(ZweetnekkenTheme.TEXT);
		button.setBackground(ZweetnekkenTheme.BACKGROUND);
		button.setFont(ZweetnekkenTheme.font(true));
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ZweetnekkenTheme.BORDER),
			BorderFactory.createEmptyBorder(7, 10, 7, 10)));
		button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
		button.setAlignmentX(Component.LEFT_ALIGNMENT);
		return button;
	}

	private JPanel collectionLogCard(ZweetnekkenModels.CollectionLogProgress progress)
	{
		JPanel card = ZweetnekkenTheme.surface();
		card.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		card.add(label("Collection Log", true, ZweetnekkenTheme.TEXT));
		card.add(Box.createVerticalStrut(7));
		if (progress == null)
		{
			card.add(messageLabel("Collection Log is nog niet gesynchroniseerd."));
			return card;
		}
		card.add(statRow("Slots obtained", number(progress.obtainedCount), "", number(progress.totalCount), GOLD));
		JProgressBar bar = new JProgressBar(0, 1000);
		bar.setValue(progress.totalCount <= 0 ? 0 : (int) Math.min(1000,
			Math.max(0, progress.obtainedCount * 1000L / progress.totalCount)));
		bar.setBorderPainted(false);
		bar.setBackground(new Color(52, 55, 58));
		bar.setForeground(GOLD);
		bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 7));
		card.add(Box.createVerticalStrut(6));
		card.add(bar);
		String updatedAt = formatUpdatedAt(progress.updatedAt);
		if (!updatedAt.isEmpty())
		{
			card.add(Box.createVerticalStrut(6));
			card.add(messageLabel("Synced " + updatedAt));
		}
		return card;
	}

	private static JPanel statRow(String leftLabel, String leftValue, String rightLabel, String rightValue, Color valueColor)
	{
		JPanel row = new JPanel(new BorderLayout(5, 0));
		row.setOpaque(false);
		JPanel right = statColumn(rightLabel, rightValue, valueColor, SwingConstants.RIGHT);
		right.setAlignmentX(Component.RIGHT_ALIGNMENT);
		row.add(statColumn(leftLabel, leftValue, valueColor, SwingConstants.LEFT), BorderLayout.WEST);
		row.add(right, BorderLayout.EAST);
		row.setAlignmentX(Component.LEFT_ALIGNMENT);
		return row;
	}

	private static JPanel statColumn(String caption, String value, Color valueColor, int alignment)
	{
		JPanel column = new JPanel();
		column.setOpaque(false);
		column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
		column.add(label(caption, false, MUTED, alignment));
		column.add(label(value, true, valueColor, alignment));
		return column;
	}

	private static JLabel label(String text, boolean bold, Color color)
	{
		return label(text, bold, color, SwingConstants.LEFT);
	}

	private static JLabel label(String text, boolean bold, Color color, int alignment)
	{
		JLabel label = new JLabel(text, alignment);
		label.setForeground(color);
		label.setFont(ZweetnekkenTheme.font(bold));
		return label;
	}

	private static JLabel messageLabel(String text)
	{
		JLabel label = label(text, false, MUTED);
		label.setAlignmentX(Component.LEFT_ALIGNMENT);
		return label;
	}

	private static String number(long value)
	{
		return String.format(Locale.US, "%,d", value);
	}

	private static String position(Integer value)
	{
		return value == null || value <= 0 ? "—" : "#" + value;
	}

	private static String value(String value)
	{
		return value == null || value.isBlank() ? "—" : value;
	}

	private static String formatUpdatedAt(String value)
	{
		if (value == null || value.isBlank()) return "";
		try
		{
			ZonedDateTime timestamp;
			try
			{
				timestamp = OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault());
			}
			catch (RuntimeException ignored)
			{
				// Also accept timestamps without an explicit offset from older API responses.
				timestamp = LocalDateTime.parse(value).atZone(ZoneId.systemDefault());
			}
			return DateTimeFormatter.ofPattern("MMM d, HH:mm z", Locale.ENGLISH).format(timestamp);
		}
		catch (RuntimeException e)
		{
			return "";
		}
	}

	private void repaintContent()
	{
		ZweetnekkenTheme.typography(content);
		content.revalidate();
		content.repaint();
		revalidate();
		repaint();
	}
}
