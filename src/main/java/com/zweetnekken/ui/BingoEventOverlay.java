package com.zweetnekken.ui;

import com.zweetnekken.ZweetnekkenConfig;
import com.zweetnekken.ZweetnekkenPlugin;
import com.zweetnekken.model.ZweetnekkenModels;
import com.zweetnekken.service.BingoService;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

public class BingoEventOverlay extends OverlayPanel
{
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("nl"));
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
	private final BingoService bingo;
	private final ZweetnekkenConfig config;
	private final Client client;

	@Inject
	public BingoEventOverlay(ZweetnekkenPlugin plugin, BingoService bingo, ZweetnekkenConfig config, Client client)
	{
		super(plugin);
		this.bingo = bingo;
		this.config = config;
		this.client = client;
		setPosition(OverlayPosition.TOP_LEFT);
		setPriority(PRIORITY_MED);
		panelComponent.setPreferredSize(new Dimension(260, 0));
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.bingoOverlayEnabled() || config.bingoOverlayScreenshotOnly()) return null;
		ZweetnekkenModels.BingoEvent board = bingo.boardEvent();
		ZweetnekkenModels.BingoEvent event = board == null ? bingo.current() : board;
		if (event == null || !event.active) return null;
		Color color = config.bingoOverlayTextColor() == null ? Color.WHITE : config.bingoOverlayTextColor();
		String title = event.eventTitle == null || event.eventTitle.isBlank() ? "Bingo-event" : event.eventTitle;
		ZweetnekkenModels.BingoTeam team = bingo.currentTeam();
		String teamName = team == null || team.teamName == null || team.teamName.isBlank()
			? "Niet toegewezen" : team.teamName;
		if (board != null) teamName = board.board.teams.get(0).teamName;
		Player localPlayer = client.getLocalPlayer();
		String rsn = localPlayer == null || localPlayer.getName() == null || localPlayer.getName().isBlank()
			? "Niet ingelogd" : localPlayer.getName();
		LocalDateTime now = LocalDateTime.now();
		panelComponent.getChildren().clear();
		panelComponent.getChildren().add(TitleComponent.builder().text(title).color(color).build());
		panelComponent.getChildren().add(LineComponent.builder()
			.left(teamName).leftColor(color).right(rsn).rightColor(color).build());
		panelComponent.getChildren().add(LineComponent.builder()
			.left(now.format(DATE)).leftColor(color).right(now.format(TIME)).rightColor(color).build());
		return super.render(graphics);
	}
}
