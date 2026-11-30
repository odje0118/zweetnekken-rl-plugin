package com.zweetnekken.pb;

import com.zweetnekken.evidence.EventPipeline;
import com.zweetnekken.model.ZweetnekkenModels;
import com.zweetnekken.service.PartyTracker;
import com.zweetnekken.service.ZweetnekkenDataService;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.events.ChatMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PersonalBestTimingTest
{
	@Test
	void recognizesDt2BossKillCountsForDiaryTiming()
	{
		assertEquals("Duke Sucellus", PersonalBestService.specialActivityFromKillCount("Your Duke Sucellus kill count is: 4."));
		assertEquals("Leviathan", PersonalBestService.specialActivityFromKillCount("Your The Leviathan kill count is: 4."));
		assertEquals("Whisperer", PersonalBestService.specialActivityFromKillCount("Your The Whisperer kill count is: 4."));
		assertEquals("Vardorvis", PersonalBestService.specialActivityFromKillCount("Your Vardorvis kill count is: 4."));
		assertNull(PersonalBestService.specialActivityFromKillCount("You have failed Perfect Duke Sucellus."));
	}

	@ParameterizedTest
	@CsvSource({
		"duke-sucellus, Duke Sucellus, Duke Sucellus",
		"test-vardorvis, Vardorvis, Vardorvis",
		"whisperer, Whisperer, The Whisperer",
		"leviathan, Leviathan, The Leviathan"
	})
	void capturesDt2DiaryFromKillCountAndFightDuration(String activityId, String boss, String chatBoss) throws Exception
	{
		ZweetnekkenModels.PvmDiaryActivity activity = new ZweetnekkenModels.PvmDiaryActivity();
		activity.id = activityId;
		activity.kind = "time";
		activity.sourceActivity = boss;
		activity.teamSize = 1;
		ZweetnekkenModels.PvmDiaryTier easy = new ZweetnekkenModels.PvmDiaryTier();
		easy.target = 120_000L;
		activity.tiers.add(easy);
		ZweetnekkenModels.PvmDiaryConfig config = new ZweetnekkenModels.PvmDiaryConfig();
		config.activities = List.of(activity);

		PersonalBestService service = new PersonalBestService();
		Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) -> "getName".equals(method.getName()) ? "Test Player" : null);
		Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) -> "getLocalPlayer".equals(method.getName()) ? player : null);
		inject(service, "client", client);
		inject(service, "data", new ZweetnekkenDataService()
		{
			@Override public ZweetnekkenModels.PvmDiaryConfig pvmDiaryConfig(String name) { return config; }
		});
		inject(service, "parties", new PartyTracker()
		{
			@Override public ZweetnekkenModels.Party snapshot(String sourceName, boolean individualAward)
			{
				ZweetnekkenModels.Party party = new ZweetnekkenModels.Party();
				party.detectedPartySize = 1;
				return party;
			}
		});

		List<Object> results = new ArrayList<>();
		inject(service, "pipeline", new EventPipeline()
		{
			@Override public void capture(String type, String key, ZweetnekkenModels.Source source,
				List<ZweetnekkenModels.Item> items, Map<String, Object> details, ZweetnekkenModels.Party party)
			{
				assertEquals("diary", type);
				assertEquals(boss, source.name);
				assertEquals(1, party.detectedPartySize);
				results.add(details.get("pvmDiary"));
			}
		});

		service.onChatMessage(gameMessage("Your " + chatBoss + " kill count is: <col=ff0000>227</col>."));
		service.onChatMessage(gameMessage("Fight duration: <col=ff0000>1:14</col>. Personal best: 0:44"));
		assertEquals(List.of(Map.of("activityId", activityId, "value", 74_000L)), results);
	}

	@Test
	void sendsTheSameDoomDiaryResultForBothCompletionMessages() throws Exception
	{
		ZweetnekkenModels.PvmDiaryActivity doom = new ZweetnekkenModels.PvmDiaryActivity();
		doom.id = "doom";
		doom.kind = "wave";
		doom.sourceActivity = "Doom of Mokhaiotl";
		doom.teamSize = 1;
		ZweetnekkenModels.PvmDiaryTier easy = new ZweetnekkenModels.PvmDiaryTier();
		easy.target = 10L;
		doom.tiers.add(easy);
		ZweetnekkenModels.PvmDiaryConfig config = new ZweetnekkenModels.PvmDiaryConfig();
		config.activities = List.of(doom);

		PersonalBestService service = new PersonalBestService();
		Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
			(proxy, method, args) -> "getName".equals(method.getName()) ? "Test Player" : null);
		Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
			(proxy, method, args) -> "getLocalPlayer".equals(method.getName()) ? player : null);
		inject(service, "client", client);
		inject(service, "data", new ZweetnekkenDataService()
		{
			@Override public ZweetnekkenModels.PvmDiaryConfig pvmDiaryConfig(String name) { return config; }
		});
		inject(service, "parties", new PartyTracker()
		{
			@Override public ZweetnekkenModels.Party snapshot(String sourceName, boolean individualAward)
			{
				return new ZweetnekkenModels.Party();
			}
		});

		List<String> evidenceKeys = new ArrayList<>();
		inject(service, "pipeline", new EventPipeline()
		{
			@Override public void capture(String type, String key, ZweetnekkenModels.Source source,
				List<ZweetnekkenModels.Item> items, Map<String, Object> details, ZweetnekkenModels.Party party)
			{
				assertEquals("diary", type);
				assertEquals("Doom of Mokhaiotl", source.name);
				assertEquals(Map.of("activityId", "doom", "resultKind", "wave", "value", 10L), details.get("pvmDiary"));
				assertEquals(1, party.detectedPartySize);
				evidenceKeys.add(key);
			}
		});

		service.onChatMessage(gameMessage("Level 10 Complete!"));
		service.onChatMessage(gameMessage("Delve level 8+ (10) duration: @red@1:56@red@, Personal best: 0:53"));
		service.onChatMessage(gameMessage("Delve level 8+ (10) entered"));
		service.onChatMessage(gameMessage("Level 9 Complete!"));
		assertEquals(List.of("doom|10", "doom|10"), evidenceKeys);
	}

	private static ChatMessage gameMessage(String text)
	{
		return new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", text, "", 0);
	}

	private static void inject(PersonalBestService service, String name, Object value) throws ReflectiveOperationException
	{
		Field field = PersonalBestService.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(service, value);
	}

	@Test
	void readsTheCurrentRunRatherThanTheEarlierPersonalBest()
	{
		String message = PersonalBestService.normalizeCompletionMessage(
			"Fight duration: <col=ff0000>2:10.00</col>. Personal best: @red@2:01.80.");
		assertEquals(130.0, PersonalBestService.observedActivityDuration(message));
		assertNull(PersonalBestService.newPersonalBestDuration(message));

		String newPb = "Duration: 2:00.60 (new personal best)";
		assertEquals(120.6, PersonalBestService.observedActivityDuration(newPb));
		assertEquals(120.6, PersonalBestService.newPersonalBestDuration(newPb));
	}

	@Test
	void takesTheCompletedColosseumTimeAndIgnoresEarlierWaves()
	{
		assertNull(PersonalBestService.colosseumCompletionDuration("Wave 11 completed! Wave duration: 1:05.20"));
		assertEquals(1320.6, PersonalBestService.colosseumCompletionDuration(
			"Wave 12 completed! Wave duration: 22:00.60"));
	}

	@Test
	void keepsTheRaidDurationAndTeamSizeSeparateFromOtherTimes()
	{
		ZweetnekkenModels.PbRecord cox = PersonalBestService.coxCompletionRecord(
			"Team size: 3 players Duration: 21:02.40 Personal best: 19:44.40 Olm duration: 4:22.80");
		assertEquals(3, cox.teamSize);
		assertEquals(1_262_400L, cox.durationMillis);
		assertEquals(1_200_600L, PersonalBestService.raidCompletionDurationMillis(
			"Tombs of Amascut: Total completion time: 20:00.60."));
		assertEquals(1_140_000L, PersonalBestService.tobCompletionTimeMillis(
			"Theatre of Blood Hard Mode completion time: 19:00."));
	}
}
