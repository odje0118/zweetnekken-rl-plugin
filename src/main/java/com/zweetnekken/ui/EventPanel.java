package com.zweetnekken.ui;

import java.awt.Component;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import com.zweetnekken.model.ZweetnekkenModels;

/** Displays the active event boards on the Event page. */
final class EventPanel extends JPanel
{
	private final Supplier<List<ZweetnekkenModels.EventPanelEvent>> eventSupplier;
	private final JPanel content = ZweetnekkenPanel.verticalPanel();
	private final BingoBoardPanel bingoBoard;

	EventPanel(Supplier<List<ZweetnekkenModels.EventPanelEvent>> eventSupplier, BingoBoardPanel bingoBoard)
	{
		this.eventSupplier = eventSupplier;
		this.bingoBoard = bingoBoard;
		setLayout(new javax.swing.BoxLayout(this, javax.swing.BoxLayout.Y_AXIS));
		setOpaque(false);
		setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 10, 10, 10));
		setAlignmentX(Component.LEFT_ALIGNMENT);

		content.setAlignmentX(Component.LEFT_ALIGNMENT);
		add(content);
		add(bingoBoard);
		refresh();
	}

	void refresh()
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(this::refresh);
			return;
		}
		content.removeAll();
		List<ZweetnekkenModels.EventPanelEvent> events;
		boolean unavailable = false;
		try
		{
			List<ZweetnekkenModels.EventPanelEvent> supplied = eventSupplier.get();
			events = supplied == null ? Collections.emptyList() : supplied;
		}
		catch (RuntimeException e)
		{
			events = Collections.emptyList();
			unavailable = true;
		}
		if (unavailable)
		{
			content.add(ZweetnekkenPanel.muted("Evenementgegevens tijdelijk niet beschikbaar"));
		}
		else if (events.isEmpty())
		{
			if (!bingoBoard.isVisible()) content.add(ZweetnekkenPanel.muted("Geen actief evenement"));
		}
		else
		{
			for (ZweetnekkenModels.EventPanelEvent event : events)
			{
				if (event == null) continue;
				content.add(ZweetnekkenPanel.sectionHeading(value(event.name, "Evenement")));
				List<ZweetnekkenModels.EventPanelEntry> entries = event.entries == null
					? Collections.emptyList() : event.entries;
				if (entries.isEmpty())
				{
					content.add(ZweetnekkenPanel.muted("Teamstanden zijn nog niet beschikbaar"));
					continue;
				}
				for (ZweetnekkenModels.EventPanelEntry entry : entries)
				{
					if (entry == null) continue;
					String label = value(entry.label, "Team");
					if (present(entry.value)) label += " — " + entry.value.trim();
					content.add(ZweetnekkenPanel.eventLeaderRow(entry.rank > 0 ? entry.rank : entries.indexOf(entry) + 1,
						value(entry.label, "Team"), value(entry.value, "—"), entry.progress));
					if (entries.indexOf(entry) < entries.size() - 1) content.add(Box.createVerticalStrut(3));
				}
			}
			if (content.getComponentCount() == 0)
				content.add(ZweetnekkenPanel.muted("Geen actief evenement"));
		}
		ZweetnekkenTheme.typography(content);
		content.revalidate();
		content.repaint();
	}

	private static boolean present(String text) { return text != null && !text.trim().isEmpty(); }
	private static String value(String text, String fallback) { return present(text) ? text.trim() : fallback; }
}
