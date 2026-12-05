package com.zweetnekken.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zweetnekken.model.ZweetnekkenModels.BingoBoard;
import com.zweetnekken.model.ZweetnekkenModels.BingoApprovedDrop;
import com.zweetnekken.model.ZweetnekkenModels.BingoEvent;
import com.zweetnekken.model.ZweetnekkenModels.BingoEligibleDrop;
import com.zweetnekken.model.ZweetnekkenModels.BingoMember;
import com.zweetnekken.model.ZweetnekkenModels.BingoTeam;
import com.zweetnekken.model.ZweetnekkenModels.BingoTile;
import com.zweetnekken.model.ZweetnekkenModels.BingoTileSubmission;
import java.awt.Component;
import java.awt.Container;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class BingoBoardPanelTest
{
	@Test
	void memberCanOpenTileDetailsAndViewReviewProgress() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> {
			BingoBoardPanel panel = new BingoBoardPanel(itemId -> null);
			assertFalse(panel.isVisible());

			BingoEvent event = new BingoEvent();
			event.board = new BingoBoard();
			event.board.columns = 1;
			BingoTeam team = new BingoTeam();
			team.teamId = "amber";
			team.teamName = "Team Amber";
			event.board.teams.add(team);
			BingoTeam jade = new BingoTeam();
			jade.teamId = "jade";
			jade.teamName = "Team Jade";
			BingoMember member = new BingoMember();
			member.name = "Jade Player";
			jade.members = List.of(member);
			event.board.teams.add(jade);
			BingoTile tile = new BingoTile();
			tile.tileId = "bones";
			tile.title = "Bones";
			tile.target = 3;
			tile.progressScale = 2;
			BingoEligibleDrop drop = new BingoEligibleDrop();
			drop.name = "Bones";
			drop.weight = 0.5;
			drop.approved = true;
			tile.eligibleDrops = List.of(drop);
			tile.progressByTeamId.put(team.teamId, 1);
			tile.pendingByTeamId.put(team.teamId, 1);
			BingoApprovedDrop submittedItem = new BingoApprovedDrop();
			submittedItem.name = "Bones";
			submittedItem.quantity = 2;
			BingoTileSubmission submission = new BingoTileSubmission();
			submission.submitter = "Player A";
			submission.items = List.of(submittedItem);
			tile.submissions = List.of(submission);
			event.board.tiles.add(tile);
			panel.refresh(event, team);
			find(panel, JButton.class, "Bones").doClick(0);
			assertTrue(find(panel, JTextArea.class, "Voortgang").getText().contains("Bewijs wacht op beoordeling"));
			assertTrue(hasText(panel, "Bones ×2"));
			assertTrue(hasText(panel, "Ingediend door Player A"));
			assertTrue(hasText(panel, "In beoordeling"));
			assertTrue(find(panel, JTextArea.class, "Voortgang").getText().contains("0,5 / 1,5"));
			JToggleButton drops = find(panel, JToggleButton.class, "Geldige drops (1)");
			assertFalse(drops.isSelected());
			drops.doClick(0);
			assertTrue(drops.isSelected());
			assertEquals(ZweetnekkenTheme.GREEN, find(panel, JTextArea.class, "Bones (goedgekeurd)").getForeground());
			panel.refresh(event, team);
			assertTrue(find(panel, JToggleButton.class, "Geldige drops (1)").isSelected());
			find(panel, JButton.class, "Bones").doClick(0);
			assertNull(find(panel, JTextArea.class, "Voortgang"));
			find(panel, JButton.class, "Bones").doClick(0);
			assertFalse(find(panel, JToggleButton.class, "Geldige drops (1)").isSelected());
			BingoEligibleDrop secondDrop = new BingoEligibleDrop();
			secondDrop.name = "Big bones";
			secondDrop.weight = 1;
			tile.eligibleDrops = List.of(drop, secondDrop);
			tile.countingMode = "quantity";
			panel.refresh(event, team);
			assertTrue(find(panel, JToggleButton.class, "Geldige drops (2)") != null);
			assertTrue(hasText(panel, "Dupes zijn toegestaan."));
			assertFalse(hasText(panel, "Dupes zijn niet toegestaan."));
			tile.countingMode = "distinct";
			panel.refresh(event, team);
			assertTrue(find(panel, JToggleButton.class, "Benodigde drops (2)") != null);
			assertFalse(hasText(panel, "Dupes zijn toegestaan."));
			assertTrue(hasText(panel, "Dupes zijn niet toegestaan."));

			tile.progressByTeamId.put(team.teamId, 3);
			tile.pendingByTeamId.clear();
			submission.approved = true;
			submission.reviewer = "Reviewer";
			panel.refresh(event, team);
			assertTrue(hasText(panel, "Goedgekeurd"));
			assertFalse(hasText(panel, "Goedgekeurd door Reviewer"));
			find(panel, JButton.class, "Lijst").doClick(0);
			assertTrue(find(panel, JTextArea.class, "Voortgang").getText().contains("1,5 / 1,5"));
			assertFalse(find(panel, JTextArea.class, "Voortgang").getText().contains("Bewijs wacht op beoordeling"));
			find(panel, JButton.class, "Team").doClick(0);
			find(panel, JComboBox.class, "Bingoteam").setSelectedIndex(1);
			assertTrue(hasText(panel, "Jade Player"));
			assertTrue(hasText(panel, "Geen goedgekeurde drops"));
			find(panel, JButton.class, "Bord").doClick(0);
			assertTrue(find(panel, JTextArea.class, "Voortgang").getText().contains("1,5 / 1,5"));
			panel.refresh(null, null);
			assertFalse(panel.isVisible());
		});
	}

	private static boolean hasText(Container container, String text)
	{
		for (Component child : container.getComponents())
		{
			if (child instanceof JTextArea && text.equals(((JTextArea) child).getText())) return true;
			if (child instanceof Container && hasText((Container) child, text)) return true;
		}
		return false;
	}

	private static <T extends Component> T find(Container container, Class<T> type, String buttonText)
	{
		for (Component child : container.getComponents())
		{
			if (type.isInstance(child) && (buttonText == null || buttonText.equals(child.getAccessibleContext().getAccessibleName())))
				return type.cast(child);
			if (child instanceof Container)
			{
				T nested = find((Container) child, type, buttonText);
				if (nested != null) return nested;
			}
		}
		return null;
	}
}
