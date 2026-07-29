package com.cs246.convoy;

import com.cs246.convoy.demo.DemoFactoryBridge;
import com.cs246.convoy.demo.DemoMapCatalog;
import com.cs246.convoy.demo.DemoMapCatalog.DemoMap;
import com.cs246.convoy.scenario.EnvironmentFactory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemoFactoryBridgeTest {

    @Test
    void demoFactoryMapsAreUiSizedAndConnected() {
        for (DemoMap map : DemoFactoryBridge.demoFactoryMaps()) {
            assertTrue(map.stations().size() <= DemoFactoryBridge.DEMO_MAX_NODES, map.id());
            assertFalse(map.edges().isEmpty(), map.id());
            assertTrue(map.stations().stream().anyMatch(s -> s.sells()), map.id());
        }
    }

    @Test
    void catalogLoadsJsonResearchAndFactoryMapsTogether() {
        DemoMapCatalog cat = DemoMapCatalog.load();
        assertTrue(cat.all().size() >= 10, "expected JSON + research + factory maps");
        assertTrue(cat.all().stream().anyMatch(m -> m.id().startsWith("factory-")),
                "factory maps should be registered");
        assertTrue(cat.all().stream().anyMatch(m -> m.id().equals("grid") || m.id().equals("hub")),
                "JSON demo maps should still be present");
    }

    @Test
    void liveRandomFactoryMapRegistersAndRespectsCap() {
        DemoMap map = DemoFactoryBridge.randomDemoMap(99L, 200, "GRID");
        assertEquals(DemoFactoryBridge.DEMO_MAX_NODES, map.stations().size());
        assertFalse(map.edges().isEmpty());
    }

    @Test
    void largeResearchSuiteStillAvailableBesideUi() {
        assertTrue(EnvironmentFactory.largeSuite().size() >= 5);
        assertTrue(EnvironmentFactory.largeSuite().stream()
                .allMatch(e -> e.network().stations().size() >= 1000));
    }
}
