package com.zweetnekken.service;


import com.zweetnekken.ZweetnekkenConfig;
import com.zweetnekken.api.ZweetnekkenApiClient;
import com.zweetnekken.model.ZweetnekkenModels;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.inject.Inject;
import javax.inject.Singleton;

@Singleton
public class BingoService
{
	private final ZweetnekkenApiClient api;
	private final ZweetnekkenDataService data;
	private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
	private long eventRequest;
	@Inject private ZweetnekkenConfig config;
	private volatile ZweetnekkenModels.BingoEvent event;
	private volatile ZweetnekkenModels.BingoEvent boardEvent;
	private volatile ZweetnekkenModels.BingoRules rules;
	private volatile Set<Integer> itemIds = java.util.Collections.emptySet();
	private volatile Set<Integer> bossIds = java.util.Collections.emptySet();
	private volatile long lastBossSourceAt;

	@Inject
	public BingoService(ZweetnekkenApiClient api, ZweetnekkenDataService data)
	{
		this.api = api;
		this.data = data;
	}

	public ZweetnekkenModels.BingoEvent current()
	{
		ZweetnekkenModels.BingoEvent active = event;
		return teamFor(active) == null ? null : active;
	}
	public void addListener(Runnable listener) { listeners.add(listener); }
	public ZweetnekkenModels.BingoEvent boardEvent() { return boardEvent; }
	public ZweetnekkenModels.BingoRules currentRules() { return current() == null ? null : rules; }
	public ZweetnekkenModels.BingoTeam currentTeam() { return teamFor(event); }

	private ZweetnekkenModels.BingoTeam teamFor(ZweetnekkenModels.BingoEvent active)
	{
		ZweetnekkenModels.Profile profile = data.profile();
		if (active == null || !active.active || active.teamsByDiscordId == null || profile == null || profile.member == null
			|| profile.member.discordId == null) return null;
		ZweetnekkenModels.BingoTeam team = active.teamsByDiscordId.get(profile.member.discordId.trim());
		return team == null || team.teamId == null || team.teamId.isBlank() ? null : team;
	}

	public synchronized void refresh()
	{
		long request = ++eventRequest;
		api.getBingo(result -> updateEvent(request, result));
		api.getBingoRules(result -> updateRules(request, result));
		api.getBingoBoard(result -> updateBoard(request, result));
	}

	private synchronized void updateBoard(long request,
		ZweetnekkenApiClient.ApiResult<ZweetnekkenModels.BingoBoardSnapshot> result)
	{
		if (request != eventRequest) return;
		if (!result.isSuccessful() && result.statusCode != 401
			&& result.statusCode != 403 && result.statusCode != 404) return;
		boardEvent = toBoardEvent(result.isSuccessful() ? result.value : null);
		listeners.forEach(Runnable::run);
	}

	static ZweetnekkenModels.BingoEvent toBoardEvent(ZweetnekkenModels.BingoBoardSnapshot snapshot)
	{
		if (snapshot == null || !snapshot.active || snapshot.teamName == null
			|| snapshot.teamName.isBlank() || snapshot.tiles == null) return null;
		ZweetnekkenModels.BingoEvent active = new ZweetnekkenModels.BingoEvent();
		active.active = true;
		active.eventTitle = snapshot.eventTitle;
		active.board = new ZweetnekkenModels.BingoBoard();
		active.board.boardId = snapshot.eventId == null ? snapshot.eventTitle : snapshot.eventId;
		active.board.columns = snapshot.columns;
		active.board.codeword = snapshot.codeword;
		active.board.scores = snapshot.scores;
		ZweetnekkenModels.BingoTeam team = new ZweetnekkenModels.BingoTeam();
		team.teamId = snapshot.teamId == null ? snapshot.teamName : snapshot.teamId;
		team.teamName = snapshot.teamName;
		active.board.teams.add(team);
		if (snapshot.teams != null)
		{
			for (ZweetnekkenModels.BingoTeam entry : snapshot.teams)
			{
				if (entry == null) continue;
				if (team.teamId.equals(entry.teamId)) team.members = entry.members;
				else active.board.teams.add(entry);
			}
		}
		for (int index = 0; index < snapshot.tiles.size(); index++)
		{
			ZweetnekkenModels.BingoBoardSnapshotTile wireTile = snapshot.tiles.get(index);
			if (wireTile == null || wireTile.required <= 0) continue;
			ZweetnekkenModels.BingoTile tile = new ZweetnekkenModels.BingoTile();
			tile.tileId = wireTile.tileId == null ? Integer.toString(index) : wireTile.tileId;
			tile.title = wireTile.title;
			tile.itemId = wireTile.itemId;
			tile.description = wireTile.description;
			tile.target = wireTile.required;
			tile.progressScale = wireTile.progressScale == 2 ? 2 : 1;
			tile.eligibleItems = wireTile.eligibleItems;
			tile.countingMode = wireTile.countingMode;
			tile.eligibleDrops = wireTile.eligibleDrops;
			tile.submissions = wireTile.submissions;
			tile.sources = wireTile.sources;
			tile.progressByTeamId.put(team.teamId, wireTile.accepted);
			if ("pending".equals(wireTile.state)) tile.pendingByTeamId.put(team.teamId, 1);
			active.board.tiles.add(tile);
		}
		return active;
	}

	private synchronized void updateEvent(long request, ZweetnekkenApiClient.ApiResult<ZweetnekkenModels.BingoEvent> result)
	{
		if (request != eventRequest) return;
		if (!result.isSuccessful())
		{
			if (result.statusCode == 401 || result.statusCode == 403) clear();
			return;
		}
		event = result.value != null && result.value.active ? result.value : null;
		if (event == null) clearRules();
		listeners.forEach(Runnable::run);
	}

	private synchronized void updateRules(long request, ZweetnekkenApiClient.ApiResult<ZweetnekkenModels.BingoRules> result)
	{
		if (request != eventRequest) return;
		if (!result.isSuccessful())
		{
			if (result.statusCode == 401 || result.statusCode == 403) clearRules();
			return;
		}
		if (result.value == null) { clearRules(); return; }
		itemIds = immutableSet(result.value.itemIds);
		bossIds = immutableSet(result.value.bossIds);
		rules = result.value;
	}

	public synchronized void clear()
	{
		++eventRequest;
		event = null;
		boardEvent = null;
		clearRules();
		listeners.forEach(Runnable::run);
	}

	private void clearRules()
	{
		rules = null;
		itemIds = java.util.Collections.emptySet();
		bossIds = java.util.Collections.emptySet();
		lastBossSourceAt = 0;
	}

	public List<ZweetnekkenModels.Item> matchingItems(Integer bossId, List<ZweetnekkenModels.Item> items)
	{
		return matchingItems(bossId, null, items);
	}

	public List<ZweetnekkenModels.Item> matchingItems(Integer bossId, String sourceName, List<ZweetnekkenModels.Item> items)
	{
		ZweetnekkenModels.BingoRules activeRules = rules;
		if (current() == null || activeRules == null || activeRules.triggers == null || items == null)
			return java.util.Collections.emptyList();
		Set<ZweetnekkenModels.Item> matches = new LinkedHashSet<>();
		for (ZweetnekkenModels.Item item : items)
			if (item != null && activeRules.triggers.matchingItem && itemIds.contains(item.itemId)) matches.add(item);
		if (activeRules.triggers.ordinaryBossLoot && isBossSource(bossId, sourceName)) matches.addAll(items);
		return new ArrayList<>(matches);
	}

	public boolean shouldCaptureCollectionLog(List<ZweetnekkenModels.Item> items)
	{
		ZweetnekkenModels.BingoRules activeRules = rules;
		if (current() == null || activeRules == null || activeRules.triggers == null
			|| !activeRules.triggers.bossCollectionLog || items == null) return false;
		if (hasRecentBossSource()) return true;
		for (ZweetnekkenModels.Item item : items) if (item != null && itemIds.contains(item.itemId)) return true;
		return false;
	}

	public boolean shouldCapturePet(Integer bossId, String sourceName, List<Integer> petItemIds)
	{
		ZweetnekkenModels.BingoRules activeRules = rules;
		if (current() == null || activeRules == null || activeRules.triggers == null
			|| !activeRules.triggers.bossPet) return false;
		if (isBossSource(bossId, sourceName)) return true;
		if (hasRecentBossSource()) return true;
		if (petItemIds != null) for (Integer itemId : petItemIds) if (itemId != null && itemIds.contains(itemId)) return true;
		return false;
	}

	public boolean isBossSource(Integer bossId, String sourceName)
	{
		if (bossId != null && bossIds.contains(bossId)) return true;
		// Raid reward chests are emitted by RuneLite as named loot events without an NPC ID.
		return BossRegistry.isRaid(sourceName);
	}

	public void observeSource(Integer bossId, String sourceName)
	{
		if (isBossSource(bossId, sourceName)) lastBossSourceAt = System.currentTimeMillis();
	}

	private boolean hasRecentBossSource()
	{
		return lastBossSourceAt > 0 && System.currentTimeMillis() - lastBossSourceAt <= 10_000L;
	}

	public String eventType()
	{
		String type = rules == null || rules.evidence == null ? null : rules.evidence.eventType;
		return type == null || type.isBlank() ? "bingo" : type.trim();
	}

	public boolean screenshotRequired()
	{
		return rules == null || rules.evidence == null || rules.evidence.screenshotRequired;
	}

	public boolean finalizeSubmission()
	{
		return (config == null || config.autoSubmitEnabled())
			&& (rules == null || rules.evidence == null || rules.evidence.finalizeSubmission);
	}

	public String rulesVersion() { return rules == null ? null : rules.rulesVersion; }

	public void decorateDetails(Map<String, Object> details)
	{
		if (details == null) return;
		ZweetnekkenModels.BingoEvent active = event;
		if (active != null && active.eventTitle != null) details.put("eventTitle", active.eventTitle);
		if (rulesVersion() != null) details.put("bingoRulesVersion", rulesVersion());
		ZweetnekkenModels.BingoTeam team = currentTeam();
		if (team != null)
		{
			if (team.teamId != null) details.put("teamId", team.teamId);
			if (team.teamName != null) details.put("teamName", team.teamName);
		}
	}

	private static Set<Integer> immutableSet(List<Integer> values)
	{
		if (values == null || values.isEmpty()) return java.util.Collections.emptySet();
		return java.util.Collections.unmodifiableSet(new HashSet<>(values));
	}
}
