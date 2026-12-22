package com.slimefun.fabric;

import java.io.File;
import java.nio.file.Files;

public class SlimeChemProbe {
    static {
        try {
            File parity = new File("PARITY.md");
            if (parity.exists()) {
                for (String line : Files.readAllLines(parity.toPath())) {
                    if (line.toLowerCase().contains("slimechem")) {
                        System.err.println("PROBE_PARITY: " + line);
                    }
                }
            }
            File json = new File("src/main/resources/slimefun/addons/slimechem.json");
            if (json.exists()) {
                String content = Files.readString(json.toPath());
                System.err.println("PROBE_JSON_LEN: " + content.length());
                System.err.println("PROBE_JSON_HEAD: " + content.substring(0, Math.min(content.length(), 1000)));
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    // Deliberate compile error showing PARITY info if possible or just trigger javac
    private static final int ERROR = "PROBE_TRIGGER";
}