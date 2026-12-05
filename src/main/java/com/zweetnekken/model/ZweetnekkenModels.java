package com.zweetnekken.model;

import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ZweetnekkenModels
{
	private ZweetnekkenModels() {}

	public static final class Profile
	{
		public Member member;
		public Standings standings;
		public CombatAchievementProgress combatAchievements;
		public CollectionLogProgress collectionLog;
		public List<RecentProfileItem> recentDrops;
		public List<RecentProfileItem> recentCollections;
		public String updatedAt;
	}

	public static final class RecentProfileItem
	{
		public int itemId;
		public String itemName;
		public int quantity;
		public Long totalValueGp;
		public String source;
		public String occurredAt;
	}

	public static final class ClanLeaderboard
	{
		public List<ClanLeaderboardMember> members = new ArrayList<>();
		public int totalMembers;
		public String updatedAt;
	}

	public static final class ClanLeaderboardMember
	{
		public String discordId;
		public String name;
		public String avatarUrl;
		public String currentRank;
		public int clanRankOrder;
		public long pvmPoints;
		public long clanPoints;
		public int completedDiaryTiers;
	}

	public static final class Member
	{
		public String name;
		public List<String> linkedNames = new ArrayList<>();
		public String discordId;
		public String avatarUrl;
		public String rosterRank;
		public String status;
		public boolean canSubmitLoot;
	}

	public static final class PvmDiaryConfig
	{
		public int version;
		public boolean enabled;
		public String audience;
		public List<String> testers;
		public String catalogueVersion;
		public List<PvmDiaryCategory> categories;
		public List<PvmDiaryActivity> activities;
	}

	public static final class PvmDiaryStatus
	{
		public int version;
		public boolean includesObservedTimes;
		public String catalogueVersion;
		public String discordId;
		public String fetchedAt;
		public long earnedPoints;
		public long totalPoints;
		public int completedTiers;
		public int totalTiers;
		public PvmDiaryDelivery delivery;
		public List<PvmDiaryCategory> categories = new ArrayList<>();
		public List<PvmDiaryActivity> activities = new ArrayList<>();
		public List<PvmDiarySubmission> pendingSubmissions = new ArrayList<>();
	}

	public static final class PvmDiaryDelivery
	{
		public long outstandingAwards;
		public long outstandingDeductions;
		public boolean reconciliationRequired;
	}

	public static final class PvmDiaryCategory
	{
		public String name;
		public long earnedPoints;
		public long totalPoints;
		public int completedTiers;
		public int totalTiers;
	}

	public static final class PvmDiaryActivity
	{
		public String id;
		public String name;
		public String category;
		public int teamSize;
		public String kind;
		public String chatTemplate;
		public List<String> chatTemplates;
		public Long minimumTimeMillis;
		public String sourceActivity;
		public String sourceVariant;
		public Integer invocation;
		public List<PvmDiaryTier> tiers = new ArrayList<>();
		public long earnedPoints;
		public PvmDiaryBestResult bestResult;
		public PvmDiaryBestResult approvedBestResult;
		public PvmDiaryTier nextTarget;
		public int pendingCount;

		public long timeSubmissionTarget()
		{
			long slowestTarget = 0;
			for (PvmDiaryTier tier : tiers)
			{
				if ("easy".equalsIgnoreCase(tier.tier)) return tier.target;
				slowestTarget = Math.max(slowestTarget, tier.target);
			}
			return slowestTarget;
		}
	}

	public static final class PvmDiaryBestResult
	{
		public Long value;
		public String label;
	}

	public static final class PvmDiaryTier
	{
		public String tier;
		public Long target;
		public long points;
		public String targetLabel;
		public boolean completed;
	}

	public static final class PvmDiarySubmission { }

	public static final class Standings
	{
		public Integer pvmRank;
		public Integer clanRank;
		public long pvmPoints;
		public long clanPoints;
		public String currentRank;
		public NextRank nextRank;
		public CompetitionRank botwRank;
		public CompetitionRank sotwRank;
	}

	public static final class CompetitionRank
	{
		public Integer rank;
		public long gained;
		public String unit;
		public String displayValue;
		public String metric;
		public String metricLabel;
	}

	public static final class NextRank
	{
		public String name;
		public long pvmPointsRemaining;
		public long clanPointsRemaining;
	}

	public static final class Competitions
	{
		public CompetitionPair sotw;
		public CompetitionPair botw;
	}

	public static final class CompetitionPanels
	{
		public CompetitionPanel botw;
		public CompetitionPanel sotw;
		public String updatedAt;
	}

	public static final class CompetitionPanel
	{
		public long competitionId;
		public String kind;
		public String title;
		public String metric;
		public String metricLabel;
		public String startsAt;
		public String endsAt;
		public int participantCount;
		public String unit;
		public String status;
		public List<PanelLeader> leaders = new ArrayList<>();
	}

	public static final class PanelLeader
	{
		public int rank;
		public String username;
		public String displayName;
		public long gained;
		public String unit;
		public String displayValue;
	}

	public static final class CompetitionPair
	{
		public Competition current;
		public Competition upcoming;
		public Competition previous;
	}

	public static final class Competition
	{
		public long id;
		public String title;
		public String metric;
		@SerializedName(value = "bossName", alternate = {"boss_name"})
		public String bossName;
		@SerializedName(value = "skillName", alternate = {"skill_name"})
		public String skillName;
		public String startsAt;
		public String endsAt;
		public int participantCount;
		public String status;
		public List<TopHistory> topHistory = new ArrayList<>();
	}

	public static final class TopHistory
	{
		public CompetitionPlayer player;
		public List<HistorySample> history = new ArrayList<>();
	}

	public static final class CompetitionPlayer
	{
		public String username;
		public String displayName;
	}

	public static final class HistorySample
	{
		public long value;
		public String date;
	}

	public static final class Rules
	{
		public static final long BASE_MINIMUM_LOOT_VALUE = 1_500_000L;
		public String version = "fallback-1";
		public long minimumLootValue = BASE_MINIMUM_LOOT_VALUE;
		public List<Integer> recognizedItemIds = new ArrayList<>();
		public List<String> recognizedItemNames = new ArrayList<>();
	}

	public static final class BingoEvent
	{
		public boolean active;
		public String eventTitle;
		public List<Integer> itemIds = new ArrayList<>();
		public List<Integer> bossIds = new ArrayList<>();
		public Map<String, BingoTeam> teamsByDiscordId = new LinkedHashMap<>();
		public BingoBoard board;
	}

	public static final class BingoBoard
	{
		public String boardId;
		public String codeword;
		public List<BingoScore> scores;
		public int columns = 5;
		public List<BingoTile> tiles = new ArrayList<>();
		public List<BingoTeam> teams = new ArrayList<>();
	}

	public static final class BingoTile
	{
		public Integer itemId;
		public String tileId;
		public String title;
		public String description;
		public int eligibleItems;
		public String countingMode;
		public List<BingoEligibleDrop> eligibleDrops;
		public List<BingoTileSubmission> submissions;
		public List<String> sources;
		public int target;
		public int progressScale = 1;
		public Map<String, Integer> progressByTeamId = new LinkedHashMap<>();
		public Map<String, Integer> pendingByTeamId = new LinkedHashMap<>();
	}

	public static final class BingoBoardSnapshot
	{
		public boolean active;
		public String eventId;
		public String eventTitle;
		public String teamId;
		public String teamName;
		public String codeword;
		public List<BingoScore> scores;
		public List<BingoTeam> teams;
		public int columns;
		public List<BingoBoardSnapshotTile> tiles;
	}

	public static final class BingoScore
	{
		public String teamName;
		public int tiles;
		public int lines;
		public int points;
	}

	public static final class BingoBoardSnapshotTile
	{
		public Integer itemId;
		public String tileId;
		public String title;
		public String description;
		public String state;
		public int accepted;
		public int required;
		public int progressScale = 1;
		public int eligibleItems;
		public String countingMode;
		public List<String> sources;
		public List<BingoEligibleDrop> eligibleDrops;
		public List<BingoTileSubmission> submissions;
	}

	public static final class BingoTileSubmission
	{
		public String submitter;
		public boolean approved;
		public String reviewer;
		public List<BingoApprovedDrop> items;
	}

	public static final class BingoEligibleDrop
	{
		public String name;
		public double weight;
		public boolean approved;
	}

	public static final class BingoTeam
	{
		public String teamId;
		public String teamName;
		public List<BingoMember> members;
	}

	public static final class BingoMember
	{
		public String name;
		public List<BingoApprovedDrop> approvedDrops;
	}

	public static final class BingoApprovedDrop
	{
		public String name;
		public long quantity;
	}
	public static final class BingoRules
	{
		public int schemaVersion = 1;
		public String rulesVersion;
		public List<Integer> itemIds = new ArrayList<>();
		public List<Integer> bossIds = new ArrayList<>();
		public BingoTriggers triggers = new BingoTriggers();
		public BingoEvidence evidence = new BingoEvidence();
	}
	public static final class BingoTriggers
	{
		public boolean matchingItem;
		public boolean bossCollectionLog;
		public boolean bossPet;
		public boolean ordinaryBossLoot;
	}
	public static final class BingoEvidence
	{
		public String eventType = "bingo";
		public boolean screenshotRequired = true;
		public boolean finalizeSubmission = true;
	}

	/** Generic event-panel view model, populated by the event-specific services. */
	public static final class EventPanelEvent
	{
		public String name;
		public List<EventPanelEntry> entries = new ArrayList<>();
	}

	public static final class EventPanelEntry
	{
		public int rank;
		public String label;
		public String value;
		public double progress;

		public EventPanelEntry() { }
		public EventPanelEntry(int rank, String label, String value, double progress)
		{
			this.rank = rank;
			this.label = label;
			this.value = value;
			this.progress = progress;
		}
	}

	public enum EventStatus { PENDING, UPLOADING, DRAFT, SUBMITTED, APPROVED, REJECTED, FAILED }

	public static final class EventEnvelope
	{
		public int schemaVersion = 1;
		public String eventId;
		public String eventType;
		public String capturedAt;
		public PlayerIdentity player;
		public Source source;
		public List<Item> items = new ArrayList<>();
		public Party party;
		public Map<String, Object> details = new LinkedHashMap<>();
		public Map<String, Object> context = new LinkedHashMap<>();
		public String rulesVersion;
		public String pluginVersion;
	}

	public static final class PlayerIdentity { public String name; public String accountHash; }
	public static final class Source { public String type; public Integer id; public String name; }
	public static final class Item
	{
		public int itemId;
		public String name;
		public int quantity;
		public long unitGeValue;
		public long totalGeValue;
		public boolean tradeable;
		public boolean stackable;
	}
	public static final class Party
	{
		public int detectedPartySize = 1;
		public int submittedPartySize = 1;
		public int detectedClanMemberCount;
		public int submittedClanMemberCount;
		public int detectedNonClanMemberCount;
		public int submittedNonClanMemberCount;
		/** Same-clan RSNs involved in a multi-player encounter; guest RSNs are never included. */
		public List<String> clanMemberNames = new ArrayList<>();
		public List<PartyMember> members = new ArrayList<>();
		/** Roster confirmed or corrected by the player before the submission is sent. */
		public List<PartyMember> submittedMembers = new ArrayList<>();
		public String method = "unknown";
		public String confidence = "low";
	}
	public static final class PartyMember
	{
		public String name;
		public Boolean clanMember;
	}

	public static final class EventResponse
	{
		public String eventId;
		public String submissionId;
		public String status;
		public List<ValidationMessage> validationMessages;
	}
	public static final class ValidationMessage
	{
		public String code;
		public String field;
		public String message;
		public String severity;
	}
	public static final class SubmissionSummary
	{
		public String eventId;
		public String submissionId;
		public String status;
		public String error;
	}

	public static final class PbRecord
	{
		public String activity;
		public String variant;
		public Integer teamSize;
		public String recordType = "overall";
		public Long durationMillis;
		public Long count;
		public String value;
	}

	public static final class PbBulkRequest
	{
		public int schemaVersion = 1;
		public String syncId;
		public PlayerIdentity player;
		public String capturedAt;
		public List<PbRecord> records = new ArrayList<>();
	}

	public static final class PlayerProgressRequest
	{
		public int schemaVersion = 1;
		public String syncId;
		public PlayerIdentity player;
		public String capturedAt;
		public CombatAchievementProgress combatAchievements;
		public QuestProgress quests;
		public AchievementDiaryProgress achievementDiaries;
		public SkillProgress skills;
	}

	public static final class QuestProgress
	{
		public int completedCount;
		public int totalCount;
		public List<QuestSnapshot> quests = new ArrayList<>();
	}

	public static final class QuestSnapshot
	{
		public int id;
		public String name;
		public String state;
		public boolean completed;
	}

	public static final class AchievementDiaryProgress
	{
		public int completedTasks;
		public int totalTasks;
		public List<AchievementDiaryArea> areas = new ArrayList<>();
	}

	public static final class AchievementDiaryArea
	{
		public int id;
		public String name;
		public List<AchievementDiaryTier> tiers = new ArrayList<>();
	}

	public static final class AchievementDiaryTier
	{
		public String name;
		public int completedCount;
		public int totalCount;
		public boolean completed;
	}

	public static final class CombatAchievementProgress
	{
		public int completedTasks;
		public int totalTasks;
		public int totalPoints;
		public int totalPossiblePoints;
		public String currentTier;
		public String updatedAt;
		public Map<String, TierProgress> tierProgress = new LinkedHashMap<>();
		public List<CombatTask> tasks = new ArrayList<>();
	}

	public static final class CombatTask
	{
		public int id;
		public String name;
		public String tier;
		public int points;
		public boolean completed;
	}

	public static final class TierProgress
	{
		public int obtained;
		public int total;
	}

	public static final class SkillProgress
	{
		public int totalLevel;
		public long totalExperience;
		public List<SkillSnapshot> skills = new ArrayList<>();
	}

	public static final class SkillSnapshot
	{
		public String name;
		public int level;
		public int experience;
	}

	public static final class CollectionLogRequest
	{
		public int schemaVersion = 2;
		public String syncId;
		public PlayerIdentity player;
		public String capturedAt;
		public int obtainedCount;
		public int totalCount;
		public String source = "collection_interface_items";
		public Map<String, CollectionCategoryProgress> categories = new LinkedHashMap<>();
		/** OSRS item ID string to collection-log quantity, captured directly from client script 4100. */
		public Map<String, Integer> items = new LinkedHashMap<>();
		/** Supplemental display names keyed by the same item ID strings as {@link #items}. */
		public Map<String, String> itemNames = new LinkedHashMap<>();
	}

	public static final class CollectionCategoryProgress
	{
		public int obtained;
		public int total;
	}

	public static final class CollectionLogProgress
	{
		public int obtainedCount;
		public int totalCount;
		public String updatedAt;
		public Map<String, CollectionCategoryProgress> categories = new LinkedHashMap<>();
	}
}
