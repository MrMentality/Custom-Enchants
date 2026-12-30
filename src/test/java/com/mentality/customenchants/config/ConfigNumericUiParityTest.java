package com.mentality.customenchants.config;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ensure the user-visible range/default agrees with the actual JSON normalization policy. */
class ConfigNumericUiParityTest {
    private record Entry(Field field, double defaultValue, double min, double max) {
        void set(ModConfig cfg, double value) throws IllegalAccessException {
            if (field.getType() == int.class) field.setInt(cfg, (int) value);
            else field.setFloat(cfg, (float) value);
        }

        double read(ModConfig cfg) throws IllegalAccessException {
            return ((Number) field.get(cfg)).doubleValue();
        }
    }

    @Test
    void allNumericControlsMatchBackendDefaultsAndBounds() throws Exception {
        Path root = Path.of(System.getProperty("projectDir", "."));
        String source = Files.readString(root.resolve(
                "src/client/java/com/mentality/customenchants/config/ModConfigScreen.java"));
        var matcher = Pattern.compile(
                "start(?:Int|Float)Field\\(.*?config\\.(\\w+)\\)\\s*"
                        + "\\.setDefaultValue\\(([^)]+)\\)\\s*\\.setMin\\(([^)]+)\\)\\.setMax\\(([^)]+)\\)",
                Pattern.DOTALL).matcher(source);
        List<Entry> entries = new ArrayList<>();
        var found = new HashSet<String>();
        while (matcher.find()) {
            String name = matcher.group(1);
            assertTrue(found.add(name), "duplicate control: " + name);
            entries.add(new Entry(ModConfig.class.getField(name),
                    Double.parseDouble(matcher.group(2)), Double.parseDouble(matcher.group(3)),
                    Double.parseDouble(matcher.group(4))));
        }
        var expected = new HashSet<String>();
        for (Field field : ModConfig.class.getFields()) {
            if (!field.getName().equals("configVersion") && !java.lang.reflect.Modifier.isStatic(field.getModifiers())
                    && (field.getType() == int.class || field.getType() == float.class)) {
                expected.add(field.getName());
            }
        }
        assertEquals(38, entries.size());
        assertEquals(expected, found);
        ModConfig defaults = new ModConfig();
        assertFalse(ModConfig.ConfigValidator.normalize(defaults));
        for (Entry entry : entries) {
            assertEquals(entry.defaultValue(), entry.read(defaults), 0.00001, entry.field().getName());
            assertTrue(entry.min() <= entry.defaultValue() && entry.defaultValue() <= entry.max());
        }
        for (boolean lower : new boolean[]{true, false}) {
            ModConfig tested = new ModConfig();
            for (Entry entry : entries) entry.set(tested, lower ? -1_000_000 : 1_000_000);
            assertTrue(ModConfig.ConfigValidator.normalize(tested));
            for (Entry entry : entries) {
                assertEquals(lower ? entry.min() : entry.max(), entry.read(tested),
                        0.00001, entry.field().getName());
            }
        }
    }
}
