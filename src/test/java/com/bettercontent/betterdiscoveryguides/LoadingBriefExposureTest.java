package com.bettercontent.betterdiscoveryguides;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

final class LoadingBriefExposureTest {
    private final LoadingBrief first = LoadingBriefs.FALLBACK;
    private final LoadingBrief second = new LoadingBrief("hud", "learning.hud", first.owner(), "", "",
        first.category(), first.headline(), first.body(), first.action(), first.art());
    private final List<LoadingBrief> lessons = List.of(first, second);
    private final LoadingBriefRotation.State empty = new LoadingBriefRotation.State(Set.of(), "");

    @Test void singleRenderedFrameAdvancesNextLoadWithoutWaitingForJoin() {
        var session = new LoadingBriefSession(lessons, empty);
        assertEquals(first, session.current());
        assertTrue(session.markDisplayed());
        var saved = LoadingBriefRotation.commit(empty, List.of(session.current().id()), lessons);
        assertEquals(Set.of(first.id()), saved.seen());
        assertEquals(second, new LoadingBriefSession(lessons, saved).current());
    }

    @Test void sustainedDisplayAndRevisitingOnlyRecordEachLessonOnce() {
        var session = new LoadingBriefSession(lessons, empty);
        assertTrue(session.markDisplayed());
        for (int frame = 0; frame < 300; frame++) assertFalse(session.markDisplayed());
        session.move(1);
        assertTrue(session.markDisplayed());
        session.move(-1);
        assertFalse(session.markDisplayed());
    }

    @Test void selectingOrSkippingAPageWithoutDrawingDoesNotMarkIt() {
        var session = new LoadingBriefSession(lessons, empty);
        session.move(1);
        session.move(-1);
        assertTrue(session.markDisplayed());
        session.move(1);
        assertTrue(session.markDisplayed());
    }
}
