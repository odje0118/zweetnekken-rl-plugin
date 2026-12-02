package com.zweetnekken.evidence;

import com.zweetnekken.model.ZweetnekkenModels;
import java.util.Map;

final class PvmDiaryResult
{
	private PvmDiaryResult() {}

	static boolean improvesPublishedResult(String activityId, long result, boolean wave, ZweetnekkenModels.PvmDiaryStatus status)
	{
		if (status != null && status.activities != null)
		{
			for (ZweetnekkenModels.PvmDiaryActivity activity : status.activities)
			{
				if (activity == null || !activityId.equals(activity.id)) continue;
				ZweetnekkenModels.PvmDiaryBestResult best =
					status.includesObservedTimes ? activity.approvedBestResult : activity.bestResult;
				if (best != null && best.value != null && best.value > 0 && !improves(result, best.value, wave))
					return false;
			}
		}
		return true;
	}

	static boolean hasEqualOrBetterResult(ZweetnekkenModels.EventEnvelope event,
		ZweetnekkenModels.EventEnvelope previous, String activityId, long result, boolean wave)
	{
		if (previous == null || previous.player == null || !"diary".equals(previous.eventType)
			|| !event.player.accountHash.equals(previous.player.accountHash)) return false;
		Map<?, ?> diary = diaryDetails(previous);
		Object value = diary.get("value");
		return activityId.equals(diary.get("activityId")) && value instanceof Number
			&& ((Number) value).longValue() > 0 && !improves(result, ((Number) value).longValue(), wave);
	}

	private static boolean improves(long result, long previous, boolean wave)
	{
		return wave ? result > previous : result < previous;
	}

	static Map<?, ?> diaryDetails(ZweetnekkenModels.EventEnvelope event)
	{
		Object diary = event.details == null ? null : event.details.get("pvmDiary");
		return diary instanceof Map ? (Map<?, ?>) diary : Map.of();
	}
}
