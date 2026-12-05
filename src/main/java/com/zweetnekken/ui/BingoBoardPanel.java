package com.zweetnekken.ui;

import com.zweetnekken.model.ZweetnekkenModels.BingoBoard;
import com.zweetnekken.model.ZweetnekkenModels.BingoEligibleDrop;
import com.zweetnekken.model.ZweetnekkenModels.BingoEvent;
import com.zweetnekken.model.ZweetnekkenModels.BingoMember;
import com.zweetnekken.model.ZweetnekkenModels.BingoTeam;
import com.zweetnekken.model.ZweetnekkenModels.BingoTile;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Graphics;
import java.awt.Color;
import java.awt.Insets;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.function.IntFunction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.plaf.basic.BasicHTML;
import net.runelite.client.util.AsyncBufferedImage;

final class BingoBoardPanel extends JPanel
{
	private BingoBoard board;
	private String teamId;
	private String rosterTeamId;
	private String tileId;
	private boolean dropsExpanded;
	private JButton selectedButton;
	private final IntFunction<AsyncBufferedImage> itemImage;
	private View view = View.BOARD;

	private enum View
	{
		BOARD("Bord"), LIST("Lijst"), SCORES("Scores"), TEAM("Team");

		private final String label;
		View(String label) { this.label = label; }
	}

	BingoBoardPanel(IntFunction<AsyncBufferedImage> itemImage)
	{
		this.itemImage = itemImage;
		setLayout(new javax.swing.BoxLayout(this, javax.swing.BoxLayout.Y_AXIS));
		setOpaque(false);
		setAlignmentX(Component.LEFT_ALIGNMENT);
		setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
		setVisible(false);
	}

	void refresh(BingoEvent event, BingoTeam ownTeam)
	{
		BingoBoard next = event == null ? null : event.board;
		if (next == null || board == null || !Objects.equals(next.boardId, board.boardId))
		{
			teamId = null;
			rosterTeamId = null;
			tileId = null;
			dropsExpanded = false;
			view = View.BOARD;
		}
		board = next;
		selectedButton = null;
		removeAll();
		setVisible(event != null);
		if (event == null) return;

		JLabel heading = ZweetnekkenPanel.sectionHeading("Bingo");
		heading.putClientProperty("html.disable", true);
		heading.setText(event.eventTitle == null ? "Bingo" : event.eventTitle);
		heading.setForeground(ZweetnekkenTheme.TEXT);
		add(heading);
		if (board != null && board.codeword != null && !board.codeword.isBlank())
			add(boardLabel("Codewoord · " + board.codeword));
		List<BingoTile> tiles = new ArrayList<>();
		if (board != null && board.tiles != null)
		{
			for (BingoTile tile : board.tiles)
				if (tile != null && tile.tileId != null && tile.target > 0) tiles.add(tile);
		}
		if (tiles.isEmpty())
		{
			add(ZweetnekkenPanel.muted("Het bingobord is nog niet beschikbaar."));
			revalidate();
			repaint();
			return;
		}

		List<BingoTeam> teams = new ArrayList<>();
		if (board.teams != null)
		{
			for (BingoTeam team : board.teams)
				if (team != null && team.teamId != null && team.teamName != null) teams.add(team);
		}
		if (ownTeam != null && indexOfTeam(teams, ownTeam.teamId) < 0) teams.add(ownTeam);
		int selectedTeam = indexOfTeam(teams, rosterTeamId);
		if (selectedTeam < 0 && ownTeam != null) selectedTeam = indexOfTeam(teams, ownTeam.teamId);
		if (selectedTeam < 0 && !teams.isEmpty()) selectedTeam = 0;
		teamId = ownTeam != null ? ownTeam.teamId : teams.isEmpty() ? null : teams.get(0).teamId;
		addNavigation(event, ownTeam);
		if (view == View.TEAM && selectedTeam >= 0)
		{
			if (ownTeam != null) add(ZweetnekkenPanel.muted("Jouw team · " + ownTeam.teamName));
			JComboBox<String> picker = new JComboBox<>(teams.stream()
				.map(team -> team.teamName).toArray(String[]::new));
			picker.putClientProperty("html.disable", true);
			picker.getAccessibleContext().setAccessibleName("Bingoteam");
			picker.setAlignmentX(Component.LEFT_ALIGNMENT);
			picker.setSelectedIndex(selectedTeam);
			picker.addActionListener(e -> {
				int index = picker.getSelectedIndex();
				if (index < 0) return;
				rosterTeamId = teams.get(index).teamId;
				refresh(event, ownTeam);
			});
			add(picker);
			addRoster(teams.get(selectedTeam));
		}
		if (view == View.SCORES)
		{
			addScores(teams, tiles);
		}
		else if (view == View.BOARD || view == View.LIST)
		{
			addTiles(tiles, event, ownTeam);
		}
		ZweetnekkenTheme.typography(this);
		revalidate();
		repaint();
	}

	private void addNavigation(BingoEvent event, BingoTeam ownTeam)
	{
		JPanel navigation = new JPanel(new GridLayout(1, 0, 2, 0));
		navigation.setOpaque(false);
		navigation.setAlignmentX(Component.LEFT_ALIGNMENT);
		for (View tab : View.values())
		{
			JButton button = new JButton(tab.label);
			button.setMargin(new Insets(0, 0, 0, 0));
			button.setForeground(tab == view ? ZweetnekkenTheme.GOLD : ZweetnekkenTheme.TEXT);
			button.setContentAreaFilled(false);
			button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 2, 0,
				tab == view ? ZweetnekkenTheme.GOLD : ZweetnekkenTheme.BORDER),
				BorderFactory.createEmptyBorder(4, 0, 4, 0)));
			button.addActionListener(e -> {
				view = tab;
				refresh(event, ownTeam);
			});
			navigation.add(button);
		}
		add(navigation);
		add(Box.createVerticalStrut(5));
	}

	private void addTiles(List<BingoTile> tiles, BingoEvent event, BingoTeam ownTeam)
	{
		BingoTile selected = null;
		int complete = 0;
		int columns = Math.max(1, Math.min(10, board.columns));
		boolean tiled = view == View.BOARD;
		JPanel grid = new JPanel();
		grid.setLayout(tiled ? new GridLayout(0, columns, 3, 3) : new BoxLayout(grid, BoxLayout.Y_AXIS));
		grid.setAlignmentX(Component.LEFT_ALIGNMENT);
		grid.setOpaque(false);
		for (BingoTile tile : tiles)
		{
			boolean done = progress(tile) >= tile.target;
			boolean pending = pending(tile) > 0;
			boolean focused = tile.tileId.equals(tileId);
			if (done) complete++;
			if (focused) selected = tile;
			String name = tile.title == null ? "Tegel" : tile.title;
			AsyncBufferedImage icon = tiled && tile.itemId != null ? itemImage.apply(tile.itemId) : null;
			String label = icon == null && tiled ? name.substring(0, Math.min(2, name.length())) : "";
			JButton button = tiled ? tileButton(label, icon, done, pending, progress(tile), tile.target)
				: listTileButton(name, displayProgress(tile), done, pending);
			button.putClientProperty("html.disable", true);
			if (icon != null) icon.onLoaded(button::repaint);
			if (tiled) button.setPreferredSize(new Dimension(28, 32));
			button.setAlignmentX(Component.LEFT_ALIGNMENT);
			button.setMargin(new Insets(1, 1, 1, 1));
			button.setToolTipText("Tegel · " + name + " · " + displayProgress(tile) + (pending ? " · In beoordeling" : ""));
			button.getAccessibleContext().setAccessibleName(name);
			button.setForeground(done ? ZweetnekkenTheme.GREEN : pending ? ZweetnekkenTheme.GOLD : ZweetnekkenTheme.TEXT);
			button.setBackground(done ? new Color(40, 58, 39) : !tiled && focused
				? ZweetnekkenTheme.HOVER : ZweetnekkenTheme.BACKGROUND);
			Color outline = focused || pending ? ZweetnekkenTheme.GOLD : done ? ZweetnekkenTheme.GREEN : ZweetnekkenTheme.BORDER;
			button.setBorder(tiled ? BorderFactory.createLineBorder(outline)
				: BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(0, 0, 3, 0),
					BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(outline),
						BorderFactory.createEmptyBorder(5, 7, 5, 7))));
			if (focused) selectedButton = button;
			button.addActionListener(e -> {
				dropsExpanded = false;
				tileId = tile.tileId.equals(tileId) ? null : tile.tileId;
				refresh(event, ownTeam);
				if (selectedButton != null) selectedButton.requestFocusInWindow();
			});
			grid.add(button);
			if (!tiled && focused) addDetails(grid, tile);
		}
		if (tiled && columns > 6)
		{
			javax.swing.JScrollPane scroll = new javax.swing.JScrollPane(grid,
				javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
				javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
			scroll.setAlignmentX(Component.LEFT_ALIGNMENT);
			scroll.setBorder(null);
			scroll.setPreferredSize(new Dimension(165, grid.getPreferredSize().height + 20));
			add(scroll);
		}
		else add(grid);
		int lines = countLines(tiles, columns, teamId);
		add(boardLabel(lines + (lines == 1 ? " lijn · " : " lijnen · ") + complete + "/" + tiles.size() + " tegels · "
			+ columns + "×" + ((tiles.size() + columns - 1) / columns)));
		if (selected == null && tiled) add(boardLabel("Klik op een tegel voor de opdracht."));
		if (selected != null && tiled) addDetails(this, selected);
	}

	private static JLabel boardLabel(String text)
	{
		JLabel label = new JLabel();
		label.putClientProperty("html.disable", true);
		label.setText(text);
		label.setAlignmentX(Component.LEFT_ALIGNMENT);
		label.setFont(ZweetnekkenTheme.font(false));
		label.setForeground(ZweetnekkenTheme.TEXT);
		return label;
	}

	private JButton listTileButton(String name, String progressText, boolean done, boolean pending)
	{
		String escaped = name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		JLabel title = new JLabel("<html>" + escaped + "</html>");
		title.setFont(ZweetnekkenTheme.font(false));
		title.setForeground(ZweetnekkenTheme.TEXT);

		JLabel progress = new JLabel(progressText);
		progress.setFont(ZweetnekkenTheme.font(false));
		progress.setForeground(done ? ZweetnekkenTheme.GREEN : pending ? ZweetnekkenTheme.GOLD : ZweetnekkenTheme.MUTED);

		JButton button = new JButton()
		{
			@Override public Dimension getPreferredSize()
			{
				Insets insets = getInsets();
				int rowWidth = BingoBoardPanel.this.getWidth();
				if (rowWidth <= 0) rowWidth = 210;
				Dimension progressSize = progress.getPreferredSize();
				int titleWidth = Math.max(1, rowWidth - insets.left - insets.right - progressSize.width - 8);
				javax.swing.text.View html = (javax.swing.text.View) title.getClientProperty(BasicHTML.propertyKey);
				html.setSize(titleWidth, 0);
				int height = Math.max(progressSize.height,
					(int) Math.ceil(html.getPreferredSpan(javax.swing.text.View.Y_AXIS)));
				return new Dimension(rowWidth, height + insets.top + insets.bottom);
			}

			@Override public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		button.setLayout(new BorderLayout(8, 0));
		button.add(title, BorderLayout.CENTER);
		button.add(progress, BorderLayout.EAST);
		return button;
	}

	private static JButton tileButton(String label, AsyncBufferedImage icon, boolean done, boolean pending,
		int progress, int target)
	{
		return new JButton(label)
		{
			@Override protected void paintComponent(Graphics graphics)
			{
				super.paintComponent(graphics);
				if (icon != null)
				{
					int available = Math.max(1, Math.min(24, Math.min(getWidth(), getHeight()) - 6));
					double scale = (double) available / Math.max(icon.getWidth(), icon.getHeight());
					int width = Math.max(1, (int) (icon.getWidth() * scale));
					int height = Math.max(1, (int) (icon.getHeight() * scale));
					graphics.drawImage(icon, (getWidth() - width) / 2, (getHeight() - height) / 2, width, height, null);
				}
				if (done || pending)
				{
					graphics.setColor(done ? ZweetnekkenTheme.GREEN : ZweetnekkenTheme.GOLD);
					graphics.fillOval(getWidth() - 11, 3, 8, 8);
					if (done)
					{
						graphics.setColor(ZweetnekkenTheme.BACKGROUND);
						graphics.drawLine(getWidth() - 9, 7, getWidth() - 8, 8);
						graphics.drawLine(getWidth() - 8, 8, getWidth() - 6, 5);
					}
				}
				if (progress > 0 && !done)
				{
					graphics.setColor(ZweetnekkenTheme.BLUE);
					int width = Math.max(2, (int) ((getWidth() - 4) * ((double) progress / target)));
					graphics.fillRect(2, getHeight() - 4, width, 2);
				}
			}
		};
	}

	private void addScores(List<BingoTeam> teams, List<BingoTile> tiles)
	{
		if (board.scores != null && !board.scores.isEmpty())
		{
			for (var score : board.scores)
				if (score != null && score.teamName != null)
					addScoreCard(score.teamName, score.tiles, score.lines);
			return;
		}
		int columns = Math.max(1, Math.min(10, board.columns));
		List<BingoTeam> ranked = new ArrayList<>(teams);
		ranked.sort(java.util.Comparator.<BingoTeam>comparingInt(team -> countLines(tiles, columns, team.teamId))
			.thenComparingInt(team -> completedTiles(tiles, team.teamId)).reversed());
		for (BingoTeam team : ranked)
			addScoreCard(team.teamName, completedTiles(tiles, team.teamId), countLines(tiles, columns, team.teamId));
	}

	private void addScoreCard(String name, int tiles, int lines)
	{
		JPanel card = ZweetnekkenTheme.surface();
		card.putClientProperty("fill", ZweetnekkenTheme.HOVER);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ZweetnekkenTheme.BORDER, 1, true),
			BorderFactory.createEmptyBorder(8, 9, 9, 9)));
		card.add(detailText(name, ZweetnekkenTheme.TEXT, true));
		JPanel metrics = new JPanel(new GridLayout(1, 0, 6, 0));
		metrics.setOpaque(false);
		metrics.setAlignmentX(Component.LEFT_ALIGNMENT);
		metrics.add(scoreMetric("Tegels", tiles, ZweetnekkenTheme.GOLD));
		metrics.add(scoreMetric("Lijnen", lines, ZweetnekkenTheme.TEXT));
		card.add(Box.createVerticalStrut(6));
		card.add(metrics);
		add(Box.createVerticalStrut(7));
		add(card);
	}

	private static JPanel scoreMetric(String label, int value, Color numberColor)
	{
		JPanel metric = ZweetnekkenTheme.surface(new GridLayout(2, 1, 0, 2));
		metric.putClientProperty("fill", ZweetnekkenTheme.BACKGROUND);
		metric.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ZweetnekkenTheme.BORDER, 1, true),
			BorderFactory.createEmptyBorder(5, 2, 5, 2)));
		JLabel number = new JLabel(Integer.toString(value), JLabel.CENTER);
		number.setFont(ZweetnekkenTheme.font(true));
		number.setForeground(numberColor);
		JLabel caption = new JLabel(label, JLabel.CENTER);
		caption.setFont(ZweetnekkenTheme.font(false));
		caption.setForeground(ZweetnekkenTheme.MUTED);
		metric.add(number);
		metric.add(caption);
		return metric;
	}

	private void addRoster(BingoTeam team)
	{
		if (team.members == null || team.members.isEmpty())
		{
			add(Box.createVerticalStrut(6));
			add(ZweetnekkenPanel.muted(team.members == null ? "Teamgegevens niet beschikbaar." : "Geen teamleden."));
			return;
		}
		for (BingoMember member : team.members)
		{
			if (member == null || member.name == null) continue;
			JPanel card = ZweetnekkenTheme.surface();
			card.add(detailText(member.name, ZweetnekkenTheme.TEXT, true));
			StringJoiner drops = new StringJoiner("\n");
			if (member.approvedDrops != null)
			{
				for (var drop : member.approvedDrops)
				{
					if (drop == null || drop.name == null) continue;
					drops.add("• " + drop.name + (drop.quantity > 1 ? "  ×" + drop.quantity : ""));
				}
			}
			card.add(Box.createVerticalStrut(4));
			card.add(detailText(drops.length() == 0 ? "Geen goedgekeurde drops" : drops.toString(),
				drops.length() == 0 ? ZweetnekkenTheme.MUTED : ZweetnekkenTheme.TEXT, false));
			add(Box.createVerticalStrut(5));
			add(card);
		}
	}

	private static int completedTiles(List<BingoTile> tiles, String id)
	{
		return (int) tiles.stream().filter(tile -> progress(tile, id) >= tile.target).count();
	}

	static int countLines(List<BingoTile> tiles, int columns, String id)
	{
		int rows = tiles.size() / columns;
		if (rows == 0 || tiles.size() % columns != 0) return 0;
		int lines = 0;
		for (int row = 0; row < rows; row++)
			if (completeLine(tiles, id, row * columns, 1, columns)) lines++;
		for (int column = 0; column < columns; column++)
			if (completeLine(tiles, id, column, columns, rows)) lines++;
		if (rows == columns && rows > 1)
		{
			if (completeLine(tiles, id, 0, columns + 1, rows)) lines++;
			if (completeLine(tiles, id, columns - 1, columns - 1, rows)) lines++;
		}
		return lines;
	}

	private static boolean completeLine(List<BingoTile> tiles, String id, int start, int step, int length)
	{
		for (int offset = 0; offset < length; offset++)
		{
			BingoTile tile = tiles.get(start + offset * step);
			if (progress(tile, id) < tile.target) return false;
		}
		return true;
	}

	private void addDetails(JPanel parent, BingoTile tile)
	{
		parent.add(Box.createVerticalStrut(8));
		JPanel card = ZweetnekkenTheme.surface();
		card.add(detailText(tile.title == null ? "Tegel" : tile.title, ZweetnekkenTheme.TEXT, true));

		Color progressColor = progress(tile) >= tile.target ? ZweetnekkenTheme.GREEN : ZweetnekkenTheme.GOLD;
		String review = pending(tile) > 0 ? "\nBewijs wacht op beoordeling" : "";
		JTextArea progressText = detailText("Voortgang  " + displayProgress(tile) + review, progressColor, false);
		progressText.getAccessibleContext().setAccessibleName("Voortgang");
		card.add(progressText);
		addTileSubmissions(card, tile);
		if (tile.description != null && !tile.description.isBlank())
		{
			addDetailSection(card, "Info", tile.description);
		}

		JPanel drops = new JPanel();
		drops.setLayout(new BoxLayout(drops, BoxLayout.Y_AXIS));
		drops.setOpaque(false);
		drops.setAlignmentX(Component.LEFT_ALIGNMENT);
		int listedDrops = 0;
		double highestWeight = 0;
		double lowestWeight = Double.POSITIVE_INFINITY;
		if (tile.eligibleDrops != null)
		{
			NumberFormat weights = NumberFormat.getNumberInstance(Locale.forLanguageTag("nl-NL"));
			for (BingoEligibleDrop drop : tile.eligibleDrops)
			{
				if (drop == null || drop.name == null || drop.name.isBlank()) continue;
				highestWeight = Math.max(highestWeight, drop.weight);
				if (drop.weight > 0) lowestWeight = Math.min(lowestWeight, drop.weight);
				String weight = drop.weight == 1.0 ? "" : "  ×" + weights.format(drop.weight);
				JTextArea entry = detailText("• " + drop.name + weight,
					drop.approved ? ZweetnekkenTheme.GREEN : ZweetnekkenTheme.TEXT, false);
				entry.getAccessibleContext().setAccessibleName(drop.approved ? drop.name + " (goedgekeurd)" : drop.name);
				drops.add(entry);
				listedDrops++;
			}
		}
		int count = Math.max(listedDrops, tile.eligibleItems);
		if (count > 0)
		{
			double singleDropWeight = listedDrops == 0 ? 1 : highestWeight;
			boolean needsDifferentItems = "distinct".equals(tile.countingMode) && count > 1
				&& tile.target > singleDropWeight * tile.progressScale;
			String heading = (needsDifferentItems ? "Benodigde drops" : "Geldige drops") + " (" + count + ")";
			if ("quantity".equals(tile.countingMode) && tile.target > lowestWeight * tile.progressScale)
			{
				card.add(Box.createVerticalStrut(6));
				card.add(detailText("Dupes zijn toegestaan.", ZweetnekkenTheme.TEXT, false));
			}
			else if (needsDifferentItems)
			{
				card.add(Box.createVerticalStrut(6));
				card.add(detailText("Dupes zijn niet toegestaan.", ZweetnekkenTheme.TEXT, false));
			}
			if (listedDrops > 0) addDrops(card, heading, drops);
			else addDetailSection(card, heading, "");
		}
		if (tile.sources != null)
		{
			StringJoiner sources = new StringJoiner("\n");
			for (String source : tile.sources)
			{
				if (source != null && !source.isBlank()) sources.add(source);
			}
			if (sources.length() > 0) addDetailSection(card, "Bronnen", sources.toString());
		}
		parent.add(card);
		if (parent != this) parent.add(Box.createVerticalStrut(8));
	}

	private static void addTileSubmissions(JPanel card, BingoTile tile)
	{
		if (tile.submissions == null || tile.submissions.isEmpty()) return;
		card.add(Box.createVerticalStrut(8));
		card.add(detailText("Inzendingen", ZweetnekkenTheme.TEXT, true));
		for (var submission : tile.submissions)
		{
			if (submission == null) continue;
			StringJoiner items = new StringJoiner(", ");
			if (submission.items != null)
			{
				for (var item : submission.items)
				{
					if (item != null && item.name != null)
						items.add(item.name + (item.quantity > 1 ? " ×" + item.quantity : ""));
				}
			}
			card.add(Box.createVerticalStrut(4));
			if (items.length() > 0) card.add(detailText(items.toString(), ZweetnekkenTheme.TEXT, true));
			String submitter = submission.submitter == null || submission.submitter.isBlank()
				? "Inzender onbekend" : "Ingediend door " + submission.submitter;
			card.add(detailText(submitter, ZweetnekkenTheme.TEXT, false));
			if (submission.approved)
			{
				card.add(detailText("Goedgekeurd", ZweetnekkenTheme.GREEN, false));
			}
			else card.add(detailText("In beoordeling", ZweetnekkenTheme.GOLD, false));
		}
	}

	private void addDrops(JPanel card, String heading, JPanel entries)
	{
		card.add(Box.createVerticalStrut(8));
		JToggleButton toggle = new JToggleButton(heading, dropsExpanded);
		toggle.setAlignmentX(Component.LEFT_ALIGNMENT);
		toggle.setHorizontalAlignment(JToggleButton.LEFT);
		toggle.setForeground(ZweetnekkenTheme.TEXT);
		toggle.setBackground(ZweetnekkenTheme.BACKGROUND);
		toggle.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ZweetnekkenTheme.BORDER),
			BorderFactory.createEmptyBorder(4, 6, 4, 6)));
		toggle.getAccessibleContext().setAccessibleName(heading);
		toggle.setText((dropsExpanded ? "▾  " : "▸  ") + heading);
		entries.setVisible(dropsExpanded);
		toggle.addActionListener(e -> {
			dropsExpanded = toggle.isSelected();
			toggle.setText((dropsExpanded ? "▾  " : "▸  ") + heading);
			entries.setVisible(dropsExpanded);
			card.revalidate();
			card.repaint();
		});
		card.add(toggle);
		card.add(entries);
	}

	private static void addDetailSection(JPanel card, String heading, String body)
	{
		card.add(Box.createVerticalStrut(8));
		card.add(detailText(heading, ZweetnekkenTheme.TEXT, true));
		if (!body.isEmpty()) card.add(detailText(body, ZweetnekkenTheme.TEXT, false));
	}

	private static JTextArea detailText(String text, Color color, boolean bold)
	{
		JTextArea detail = new JTextArea(text);
		detail.setLineWrap(true);
		detail.setWrapStyleWord(true);
		detail.setEditable(false);
		detail.setOpaque(false);
		detail.setAlignmentX(Component.LEFT_ALIGNMENT);
		detail.setFont(ZweetnekkenTheme.font(bold));
		detail.setForeground(color);
		detail.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 0));
		return detail;
	}

	private String displayProgress(BingoTile tile)
	{
		return formatUnits(progress(tile), tile.progressScale) + " / " + formatUnits(tile.target, tile.progressScale);
	}

	private static String formatUnits(int units, int scale)
	{
		if (scale != 2) return Integer.toString(units);
		return (units / 2) + (units % 2 == 0 ? "" : ",5");
	}

	private int pending(BingoTile tile)
	{
		Integer count = teamId == null || tile.pendingByTeamId == null ? null : tile.pendingByTeamId.get(teamId);
		return count == null ? 0 : count;
	}

	private int progress(BingoTile tile)
	{
		return progress(tile, teamId);
	}

	private static int progress(BingoTile tile, String id)
	{
		Integer count = id == null || tile.progressByTeamId == null ? null : tile.progressByTeamId.get(id);
		return count == null ? 0 : Math.max(0, count);
	}

	private static int indexOfTeam(List<BingoTeam> teams, String id)
	{
		for (int index = 0; index < teams.size(); index++)
			if (Objects.equals(id, teams.get(index).teamId)) return index;
		return -1;
	}
}
