package com.bettercontent.betterdiscoveryguides.gametest;

import com.bettercontent.betterbumblezonecrops.api.event.CultivarHarvestEvent;
import com.bettercontent.betterbumblezonecrops.api.event.WildVegetableDropEvent;
import com.bettercontent.bettercaveencounters.api.event.CavePressureStartedEvent;
import com.bettercontent.bettercaveencounters.api.event.CaveWarningEvent;
import com.bettercontent.betterdimensionfonts.api.event.FontEnterEvent;
import com.bettercontent.spiritcommerce.api.event.SpiritAcquiredEvent;
import com.bettercontent.betterindustrialheat.api.event.FoodThermalEpisodeEvent;
import com.bettercontent.betterdiscoveryguides.ThreadPlayerState;
import com.bettercontent.bettersurvivalphysiology.api.event.MetabolicDiscoveryEvent;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Real provider events traverse the Forge bus into the registered adapters. */
@GameTestHolder("better_discovery_guides")
@PrefixGameTestTemplate(false)
public final class ProviderRouteGameTests {
    @GameTest(template = "empty") public static void depth_pressure_and_warning_routes(GameTestHelper h) {
        withPlayer(h, p -> {
            MinecraftForge.EVENT_BUS.post(new CavePressureStartedEvent(p, 21));
            MinecraftForge.EVENT_BUS.post(new CaveWarningEvent(p, UUID.randomUUID(), BlockPos.ZERO));
            notAwarded(h, p, "underground_pressure_builds", "cave_warning");
        });
    }

    @GameTest(template = "empty") public static void wild_cultivar_and_owned_harvest_routes(GameTestHelper h) {
        withPlayer(h, p -> {
            MinecraftForge.EVENT_BUS.post(new WildVegetableDropEvent(p, BlockPos.ZERO));
            MinecraftForge.EVENT_BUS.post(new CultivarHarvestEvent(p.serverLevel(), p.getUUID(), BlockPos.ZERO,
                "test_cultivar", UUID.randomUUID()));
            notAwarded(h, p, "bring_planting_stock_home");
            known(h, p, "transplanted_cultivar");
        });
    }

    @GameTest(template = "empty") public static void thermal_food_route(GameTestHelper h) {
        withPlayer(h, p -> {
            MinecraftForge.EVENT_BUS.post(new FoodThermalEpisodeEvent(p,
                new ResourceLocation("minecraft", "apple"), "gametest:frozen", FoodThermalEpisodeEvent.Stage.FROZEN_USE_REJECTED));
            notAwarded(h, p, "frozen_food");
        });
    }

    @GameTest(template = "empty") public static void metabolic_episode_route(GameTestHelper h) {
        withPlayer(h, p -> {
            MinecraftForge.EVENT_BUS.post(new MetabolicDiscoveryEvent(p,
                MetabolicDiscoveryEvent.Kind.SUGAR_CRASH, "Confirmed tempo crash"));
            notAwarded(h, p, "sugar_crash");
        });
    }

    @GameTest(template = "empty") public static void spirit_acquisition_route(GameTestHelper h) {
        withPlayer(h, p -> {
            MinecraftForge.EVENT_BUS.post(new SpiritAcquiredEvent(p,
                new ResourceLocation("malum", "arcane_spirit"), 1, UUID.randomUUID()));
            notAwarded(h, p, "spirits_are_materials");
        });
    }

    @GameTest(template = "empty") public static void font_transit_route(GameTestHelper h) {
        withPlayer(h, p -> {
            MinecraftForge.EVENT_BUS.post(new FontEnterEvent(p, UUID.randomUUID(),
                new ResourceLocation("better_dimension_fonts", "test_font"), p.serverLevel().dimension(),
                new ResourceLocation("better_dimension_fonts", "test_aggregate")));
            notAwarded(h, p, "font_travel");
        });
    }

    private static void known(GameTestHelper h, ServerPlayer p, String... ids) {
        for (String id : ids) h.assertTrue(ThreadPlayerState.get(p).known.contains(id), "Expected provider route " + id);
    }

    private static void notAwarded(GameTestHelper h, ServerPlayer p, String... ids) {
        var state = ThreadPlayerState.get(p);
        for (String id : ids) {
            h.assertFalse(state.known.contains(id), "Retired provider card must not be awarded: " + id);
            h.assertFalse(state.pendingNotices.contains(id), "Retired provider card must not queue a notice: " + id);
        }
    }

    private static void withPlayer(GameTestHelper h, Consumer<ServerPlayer> scenario) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "route-test"));
        try { scenario.accept(player); h.succeed(); }
        finally { ThreadPlayerState.forget(player); }
    }
}
