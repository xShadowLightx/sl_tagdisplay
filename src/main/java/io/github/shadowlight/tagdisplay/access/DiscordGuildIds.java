package io.github.shadowlight.tagdisplay.access;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class DiscordGuildIds {
    private DiscordGuildIds() { }

    public static List<String> fromConfig(JavaPlugin plugin) {
        Object configured = plugin.getConfig().get("access.discord.guild-id");
        List<String> values = new ArrayList<>();
        if (configured instanceof Collection<?> collection) {
            for (Object value : collection) {
                if (value != null) values.addAll(List.of(value.toString().split(",")));
            }
        } else if (configured != null) {
            values.addAll(List.of(configured.toString().split(",")));
        }

        List<String> result = new ArrayList<>();
        for (String raw : values) {
            String id = raw.trim();
            if (id.isEmpty()) continue;
            if (!id.matches("[0-9]{17,20}")) {
                plugin.getLogger().warning("Ignoring invalid Discord server ID '" + id + "' in access.discord.guild-id.");
            } else if (!result.contains(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }
}
