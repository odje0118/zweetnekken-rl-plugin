package com.zweetnekken.evidence;

import com.zweetnekken.model.ZweetnekkenModels;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PvmDiaryResultTest
{
	@Test
	void requiresStrictlyFasterTimeForTheSameActivity()
	{
		ZweetnekkenModels.PvmDiaryStatus status = new ZweetnekkenModels.PvmDiaryStatus();
		ZweetnekkenModels.PvmDiaryActivity solo = new ZweetnekkenModels.PvmDiaryActivity();
		solo.id = "cox-solo";
		solo.bestResult = new ZweetnekkenModels.PvmDiaryBestResult();
		solo.bestResult.value = 1_110_000L;
		status.activities.add(solo);

		assertTrue(PvmDiaryResult.improvesPublishedResult("cox-solo", 1_109_999L, false, status));
		assertFalse(PvmDiaryResult.improvesPublishedResult("cox-solo", 1_110_000L, false, status));
		assertFalse(PvmDiaryResult.improvesPublishedResult("cox-solo", 1_110_001L, false, status));
		assertTrue(PvmDiaryResult.improvesPublishedResult("cox-trios", 1_000_000L, false, status));
	}

	@Test
	void canSubmitATimeAlreadyVisibleOnTheClanProfile()
	{
		ZweetnekkenModels.PvmDiaryStatus status = new ZweetnekkenModels.PvmDiaryStatus();
		status.includesObservedTimes = true;
		ZweetnekkenModels.PvmDiaryActivity solo = new ZweetnekkenModels.PvmDiaryActivity();
		solo.id = "cox-solo";
		solo.bestResult = new ZweetnekkenModels.PvmDiaryBestResult();
		solo.bestResult.value = 1_100_000L;
		status.activities.add(solo);

		assertTrue(PvmDiaryResult.improvesPublishedResult("cox-solo", 1_100_000L, false, status));
		solo.approvedBestResult = solo.bestResult;
		assertFalse(PvmDiaryResult.improvesPublishedResult("cox-solo", 1_100_000L, false, status));
	}

	@Test
	void allowsFirstQualifyingTimeWithoutAPublishedBest()
	{
		assertTrue(PvmDiaryResult.improvesPublishedResult("cox-solo", 1_200_000L, false, null));
		assertTrue(PvmDiaryResult.improvesPublishedResult(
			"cox-solo", 1_200_000L, false, new ZweetnekkenModels.PvmDiaryStatus()));
	}

	@Test
	void requiresAHigherWaveForPublishedAndLocalDoomResults()
	{
		ZweetnekkenModels.PvmDiaryStatus status = new ZweetnekkenModels.PvmDiaryStatus();
		ZweetnekkenModels.PvmDiaryActivity doom = new ZweetnekkenModels.PvmDiaryActivity();
		doom.id = "doom";
		doom.bestResult = new ZweetnekkenModels.PvmDiaryBestResult();
		doom.bestResult.value = 1L;
		status.activities.add(doom);

		assertFalse(PvmDiaryResult.improvesPublishedResult("doom", 1L, true, status));
		assertTrue(PvmDiaryResult.improvesPublishedResult("doom", 2L, true, status));

		ZweetnekkenModels.EventEnvelope previous = new ZweetnekkenModels.EventEnvelope();
		previous.eventType = "diary";
		previous.player = new ZweetnekkenModels.PlayerIdentity();
		previous.player.accountHash = "123";
		previous.details.put("pvmDiary", Map.of("activityId", "doom", "value", 2.0));
		assertTrue(PvmDiaryResult.hasEqualOrBetterResult(previous, previous, "doom", 1L, true));
		assertTrue(PvmDiaryResult.hasEqualOrBetterResult(previous, previous, "doom", 2L, true));
		assertFalse(PvmDiaryResult.hasEqualOrBetterResult(previous, previous, "doom", 3L, true));
	}

	@Test
	void comparesLocalEvidenceWithinTheSameAccountAndActivity()
	{
		ZweetnekkenModels.EventEnvelope run = new ZweetnekkenModels.EventEnvelope();
		run.player = new ZweetnekkenModels.PlayerIdentity();
		run.player.accountHash = "123";
		ZweetnekkenModels.EventEnvelope previous = new ZweetnekkenModels.EventEnvelope();
		previous.eventType = "diary";
		previous.player = new ZweetnekkenModels.PlayerIdentity();
		previous.player.accountHash = "123";
		previous.details.put("pvmDiary", Map.of("activityId", "cox-solo", "value", 1_110_000.0));

		assertTrue(PvmDiaryResult.hasEqualOrBetterResult(run, previous, "cox-solo", 1_110_000L, false));
		assertTrue(PvmDiaryResult.hasEqualOrBetterResult(run, previous, "cox-solo", 1_110_001L, false));
		assertFalse(PvmDiaryResult.hasEqualOrBetterResult(run, previous, "cox-solo", 1_109_999L, false));
		assertFalse(PvmDiaryResult.hasEqualOrBetterResult(run, previous, "cox-trios", 1_110_001L, false));
		previous.player.accountHash = "456";
		assertFalse(PvmDiaryResult.hasEqualOrBetterResult(run, previous, "cox-solo", 1_110_001L, false));
	}
}
