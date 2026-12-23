package com.logixprime.sim;

import com.logixprime.sim.bot.RandomCommandBot;
import com.logixprime.sim.cli.SimCliRunner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchitectureGuardTest {

    @Test
    @DisplayName("sim/src/main/java has no Android, libGDX, or system-clock dependencies")
    void simHasNoForbiddenDependencies() throws IOException {
        Path mainSrc = Path.of("src/main/java");
        assertTrue(Files.isDirectory(mainSrc), "Expected sim/src/main/java directory");

        List<String> violations = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(mainSrc)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(path);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    if (line.startsWith("import android.")
                            || line.startsWith("import androidx.")
                            || line.startsWith("import com.badlogic.gdx.")
                            || line.contains("System.currentTimeMillis(")
                            || line.contains("System.nanoTime(")
                            || line.contains("Instant.now(")
                            || line.contains("LocalDate.now(")
                            || line.contains("LocalDateTime.now(")) {
                        violations.add(path + ":" + (i + 1) + ": " + line);
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Forbidden dependencies in sim/: " + violations);
    }

    @Test
    @DisplayName("Replay from seed and command log reproduces identical final stateHash")
    void replayReproducesIdenticalStateHash() {
        long seed = 4242L;
        int days = 120;
        int totalTicks = days * Clock.TICKS_PER_DAY;
        SimConfig config = SimConfig.defaultConfig();

        SimEngine original = new SimEngine(seed, config, true);
        RandomCommandBot bot = new RandomCommandBot(seed + 13L, original);
        for (int t = 0; t < totalTicks; t++) {
            bot.act(original);
            original.tick();
        }

        long replayHash = SimCliRunner.replay(seed, config, totalTicks, original.getCommandLog());
        assertEquals(original.stateHash(), replayHash);
    }
}
