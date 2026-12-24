package com.joshuaberry.palettegadgets.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.joshuaberry.palettegadgets.area.FadeDirection;
import com.joshuaberry.palettegadgets.palette.Clumping;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class RingSettingsTest {
    @Test
    void diameterIsAlwaysOddAndInRange() {
        for (int diameter = -5; diameter <= 100; diameter++) {
            int actual = new RingSettings(diameter, 1, 1, false).diameter();
            assertEquals(1, actual % 2, "For " + diameter);
            assertTrue(actual >= RingSettings.MIN_DIAMETER && actual <= RingSettings.MAX_DIAMETER, "For " + diameter);
        }
        assertEquals(9, new RingSettings(9, 1, 1, false).diameter());
        assertEquals(9, new RingSettings(10, 1, 1, false).diameter());
    }

    @Test
    void thicknessGoesUpToASolidDisc() {
        assertEquals(5, new RingSettings(9, 100, 1, false).thickness());
        assertEquals(1, new RingSettings(9, 0, 1, false).thickness());
        assertTrue(new RingSettings(9, 5, 1, false).isSolid());
        assertFalse(new RingSettings(9, 4, 1, false).isSolid());
        // Making a disc smaller has to bring its thickness along.
        assertEquals(new RingSettings(5, 3, 1, false), new RingSettings(9, 5, 1, false).withDiameter(5));
    }

    @Test
    void heightIsInRange() {
        assertEquals(1, new RingSettings(9, 1, 0, false).height());
        assertEquals(RingSettings.MAX_HEIGHT, new RingSettings(9, 1, 1000, false).height());
    }

    /** Written by hand, so the reading and writing order could drift apart. */
    @Test
    void allToolSettingsSurviveTheNetwork() {
        GadgetSettings settings = new GadgetSettings(9, true, false, false, true, Clumping.HIGH, true, new RingSettings(31, 4, 12, true),
                new GradientSettings(FadeDirection.VERTICAL, 40, false, true, "Walls", "Moss"), new ArraySettings(8, 45, false, 12, true, true));
        for (GadgetSettings sent : List.of(settings, settings.withFuzzy(false), settings.withConnected(true), settings.withLocked(true),
                settings.withRandom(false), settings.withFluids(false), settings.withRing(RingSettings.DEFAULT),
                settings.withGradient(GradientSettings.DEFAULT), settings.withArray(ArraySettings.DEFAULT))) {
            ByteBuf buffer = Unpooled.buffer();
            GadgetSettings.STREAM_CODEC.encode(buffer, sent);
            assertEquals(sent, GadgetSettings.STREAM_CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        }
    }
}
