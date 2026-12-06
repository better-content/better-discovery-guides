package com.bettercontent.betterdiscoveryguides;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

final class EarlyTeachingTest {
    @Test void timerPausesAndAwardsExactlyOnce() {
        var timer = new OnboardingTimer(600);
        for (int i=0;i<600;i++) assertFalse(timer.tick(true));
        assertEquals(600,timer.remaining());
        for (int i=0;i<599;i++) assertFalse(timer.tick(false));
        assertEquals(1,timer.remaining());
        assertFalse(timer.tick(true));
        assertTrue(timer.tick(false));
        assertFalse(timer.tick(false));
    }
    @Test void persistedRemainderAndSpectatorTransitionsResumeWithoutReset() {
        var timer = new OnboardingTimer(17);
        assertFalse(timer.tick(false));
        assertFalse(timer.tick(true));
        var reconnected = new OnboardingTimer(timer.remaining());
        for(int i=0;i<15;i++) assertFalse(reconnected.tick(false));
        assertTrue(reconnected.tick(false));
        var zero = new OnboardingTimer(0);
        assertFalse(zero.tick(true)); assertTrue(zero.tick(false)); assertFalse(zero.tick(false));
    }
    @Test void backpackMatchesOnlyCraftedTableAndRouteIsConsistent() {
        var route = ThreadArt.BY_ID.get("make_backpack").discoveryRoutes().get(0);
        assertEquals("crafting_table_crafted",route.type()); assertEquals("first",route.value());
    }
    @Test void blockBreakChecksHeldTinkersToolWithoutPollingOrCountingTools() throws Exception {
        var source = Files.readString(Path.of("src/main/java/com/bettercontent/betterdiscoveryguides/FirstUseCues.java"));
        var handler = source.substring(source.indexOf("@SubscribeEvent(priority = EventPriority.LOWEST)\n    public static void brokeBlock"),
            source.indexOf("@SubscribeEvent public static void pickedUp"));
        assertTrue(handler.contains("BlockEvent.BreakEvent event"));
        assertTrue(handler.contains("event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player)"));
        assertTrue(handler.contains("ItemStack held = player.getMainHandItem()"));
        assertTrue(handler.contains("key.getNamespace().equals(\"tconstruct\")"));
        assertTrue(handler.contains("inspectItem(player, held)"));
        assertTrue(source.contains("stack.getDamageValue() * 5 >= stack.getMaxDamage() * 4"));
        assertTrue(source.contains("once(player, \"maintain_tinkers_tool\", \"tinkers_tool_low\", \"first\")"));
    }
    @Test void authoredAndPackagedIdsMatchAndCutsHaveNoRoutes() throws Exception {
        var authored=JsonParser.parseString(Files.readString(Path.of("authoring/discoveries.json")))
            .getAsJsonObject().getAsJsonArray("cards");
        var ids = new java.util.HashSet<String>();
        authored.forEach(row -> ids.add(row.getAsJsonObject().get("id").getAsString()));
        assertEquals(Set.copyOf(ThreadArt.IDS),ids); assertEquals(7,ids.size());
        assertTrue(java.util.Collections.disjoint(ids,Set.of("spirits_are_materials","underground_pressure_builds","returned_traces","deaths_door")));
        var types=ThreadArt.BY_ID.values().stream().flatMap(d->d.discoveryRoutes().stream()).map(ThreadDefinition.Route::type).collect(Collectors.toSet());
        assertTrue(java.util.Collections.disjoint(types,Set.of("spirit_acquired","depth_pressure","trace_return","deaths_door","straw_acquired","depth_warning","spirit_market_contact")));
        assertFalse(ThreadArt.BY_ID.containsKey("font_trip_time_budget"));
    }
    @Test void onlyTheSevenSelectedCardsAreActive() {
        var catalogue = ThreadDefinitions.INSTANCE;
        assertEquals(java.util.List.of("choose_return_point", "first_hand_axe", "start_tinkers_tools",
            "make_backpack", "transplanted_cultivar", "maintain_tinkers_tool", "find_dimensional_font"),
            catalogue.all().stream().map(ThreadDefinition::id).toList());
        var state = new ThreadPlayerState();
        for (var id : ThreadArt.IDS) {
            boolean active = catalogue.all().stream().anyMatch(d -> d.id().equals(id));
            assertEquals(active, catalogue.contains(id), id);
            assertEquals(active, state.discover(id, "native", "test:1", "", 0), id);
        }
    }
    @Test void reloadDropsRetiredHistoryButPreservesRemainingCards() {
        var state = new ThreadPlayerState();
        state.known.addAll(Set.of("deaths_door", "manual_work"));
        state.discovered.add("manual_work");
        state.unread.add("manual_work");
        state.pendingNotices.add("manual_work");
        state.generationCounts.put("manual_work", 2);
        state.discover("first_hand_axe", "native", "keep:1", "", 0);
        state.markRead("first_hand_axe");
        var restored = ThreadPlayerState.fromTag(state.toTag());
        assertEquals(Set.of("first_hand_axe"), restored.known);
        assertTrue(restored.unread.isEmpty());
        assertEquals(Set.of("first_hand_axe"), restored.discovered);
        assertEquals(Set.of("first_hand_axe"), restored.pendingNotices);
        assertEquals(Set.of("first_hand_axe"), restored.generationCounts.keySet());
        assertFalse(restored.discover("manual_work", "native", "cut:1", "", 0));
        assertEquals(java.util.List.of("first_hand_axe"), ThreadDefinitions.INSTANCE.known(restored).stream().map(ThreadDefinition::id).toList());
    }
}
