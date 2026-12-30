package com.mentality.customenchants.contract;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the generated target resource, in addition to the unchanged base resource contract. */
class TargetMetadataContractTest {
    @Test
    void generatedTargetMetadataMatchesExactProfile() throws Exception {
        String profilePath = System.getProperty("ceTargetProperties");
        String manifestPath = System.getProperty("ceResolvedManifest");
        assertNotNull(profilePath, "prepareTargetMetadata must provide effective properties");
        assertNotNull(manifestPath, "prepareTargetMetadata must provide resolved manifest");
        Properties profile = new Properties();
        try (var reader = Files.newBufferedReader(Path.of(profilePath))) { profile.load(reader); }
        JsonObject metadata = JsonParser.parseString(Files.readString(Path.of(manifestPath))).getAsJsonObject();
        String target = profile.getProperty("minecraft_version");
        assertTrue(Set.of("1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11").contains(target));
        assertEquals("custom-enchants", metadata.get("id").getAsString());
        assertEquals(profile.getProperty("mod_version"), metadata.get("version").getAsString());
        assertEquals("MrMentality", metadata.getAsJsonArray("authors").get(0).getAsString());
        assertEquals("GPL-3.0-only", metadata.get("license").getAsString());
        JsonObject depends = metadata.getAsJsonObject("depends");
        assertEquals(target, depends.get("minecraft").getAsString());
        assertEquals("21", profile.getProperty("java_version"));
        assertEquals(">=" + profile.getProperty("java_version"), depends.get("java").getAsString());
        assertEquals(">=" + profile.getProperty("loader_version"), depends.get("fabricloader").getAsString());
        assertEquals(">=" + profile.getProperty("fabric_api_version"), depends.get("fabric-api").getAsString());
        assertEquals(">=" + profile.getProperty("cloth_config_version"), depends.get("cloth-config").getAsString());
        assertEquals(">=" + profile.getProperty("modmenu_version"), metadata.getAsJsonObject("suggests").get("modmenu").getAsString());
        assertEquals(2, metadata.getAsJsonArray("mixins").size());
        assertEquals("client", metadata.getAsJsonArray("mixins").get(1).getAsJsonObject().get("environment").getAsString());
    }
}
