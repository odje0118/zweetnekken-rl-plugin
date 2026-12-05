package com.zweetnekken.service;

import com.google.gson.Gson;
import com.zweetnekken.ZweetnekkenConfig;
import com.zweetnekken.api.ZweetnekkenApiClient;
import com.zweetnekken.model.ZweetnekkenModels;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.client.account.SessionManager;
import net.runelite.client.config.ConfigClient;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ProfileManager;
import net.runelite.client.eventbus.EventBus;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ZweetnekkenDataServiceTest
{
    @Test
    void throttlesDiaryDenialsWithoutSkippingProfileChecks() throws ReflectiveOperationException
    {
        ZweetnekkenConfig config = new ZweetnekkenConfig()
        {
            @Override public String authenticationCode() { return "test-code"; }
        };
        ZweetnekkenDataService service = new ZweetnekkenDataService()
        {
            @Override public void loadProfileAvatar(String player, String path, Consumer<BufferedImage> callback) { }
        };
        int[] profileCalls = {0};
        int[] diaryCalls = {0};
        int[] responseCode = {403};
        ZweetnekkenApiClient api = new ZweetnekkenApiClient(new OkHttpClient(), null, config, null)
        {
            @Override public void getProfile(String name, ResultCallback<ZweetnekkenModels.Profile> callback)
            {
                profileCalls[0]++;
                ZweetnekkenModels.Profile profile = new ZweetnekkenModels.Profile();
                profile.member = new ZweetnekkenModels.Member();
                callback.complete(ApiResult.ok(200, profile));
            }

            @Override public void getPvmDiaryConfig(String name, ResultCallback<ZweetnekkenModels.PvmDiaryConfig> callback)
            {
                diaryCalls[0]++;
                callback.complete(ApiResult.error(responseCode[0], "test"));
            }
        };
        setField(service, "config", config);
        setField(service, "api", api);
        setField(service, "configManager", configManagerWithoutPlayerProfile());

        service.refreshProfile("First");
        service.refreshProfile("First");
        assertEquals(2, profileCalls[0]);
        assertEquals(1, diaryCalls[0]);

        service.refreshPvmDiary("First");
        assertEquals(2, diaryCalls[0]);
        setField(service, "diaryAccessDeniedAt", System.nanoTime() - TimeUnit.MINUTES.toNanos(5));
        service.refreshProfile("First");
        assertEquals(3, diaryCalls[0]);

        responseCode[0] = 503;
        service.refreshProfile("Second");
        service.refreshProfile("Second");
        assertEquals(5, diaryCalls[0]);
    }

    private static ConfigManager configManagerWithoutPlayerProfile() throws ReflectiveOperationException
    {
        Constructor<ConfigManager> constructor = ConfigManager.class.getDeclaredConstructor(
            String.class, ScheduledExecutorService.class, EventBus.class, Client.class, Gson.class,
            ConfigClient.class, ProfileManager.class, SessionManager.class);
        constructor.setAccessible(true);
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try
        {
            return constructor.newInstance("test", scheduler, null, null, new Gson(), null, null, null);
        }
        finally
        {
            scheduler.shutdownNow();
        }
    }

    private static void setField(ZweetnekkenDataService service, String name, Object value) throws ReflectiveOperationException
    {
        Field field = ZweetnekkenDataService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(service, value);
    }

    @Test
    void resolvesRelativeAvatarPathAgainstApiOrigin()
    {
        assertEquals(
            ZweetnekkenDataService.ZWEETNEKKEN_API_ORIGIN + "/api/clan/member-avatar?discordId=123456789012345",
            ZweetnekkenDataService.resolveProfileImageUrl("/api/clan/member-avatar?discordId=123456789012345")
        );
    }

    @Test
    void rejectsAbsoluteAndProtocolRelativeAvatarUrls()
    {
        assertNull(ZweetnekkenDataService.resolveProfileImageUrl("https://cdn.discordapp.com/avatars/123/avatar.png"));
        assertNull(ZweetnekkenDataService.resolveProfileImageUrl("//cdn.discordapp.com/avatars/123/avatar.png"));
    }

    @Test
    void createsRelativeFallbackPortraitPath()
    {
        assertEquals(
            "/api/profile-portrait?name=Test%20Player",
            ZweetnekkenDataService.profileImagePath("Test Player")
        );
    }
}
