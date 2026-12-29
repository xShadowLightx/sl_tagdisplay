package io.github.shadowlight.tagdisplay;

import io.github.shadowlight.tagdisplay.access.AccessMode;
import io.github.shadowlight.tagdisplay.access.DiscordSrvRoleProvider;
import io.github.shadowlight.tagdisplay.access.TagAccessService;
import io.github.shadowlight.tagdisplay.config.TagCatalog;
import io.github.shadowlight.tagdisplay.discord.BuiltInDiscordBot;
import io.github.shadowlight.tagdisplay.discord.DiscordLinkStore;
import io.github.shadowlight.tagdisplay.discord.LinkCodeManager;
import io.github.shadowlight.tagdisplay.display.PlayerTagListener;
import io.github.shadowlight.tagdisplay.display.TagDisplayModule;
import io.github.shadowlight.tagdisplay.menu.TagMenu;
import io.github.shadowlight.tagdisplay.menu.TagAdminMenu;
import io.github.shadowlight.tagdisplay.model.TagDefinition;
import io.github.shadowlight.tagdisplay.model.TagType;
import io.github.shadowlight.tagdisplay.storage.PlayerSelectionStore;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SLTagDisplayPlugin extends JavaPlugin implements Listener {
    private final Map<TagType, TagCatalog> catalogs = new EnumMap<>(TagType.class);
    private final Map<TagType, TagDisplayModule> displayModules = new EnumMap<>(TagType.class);

    private PlayerSelectionStore selections;
    private DiscordLinkStore discordLinks;
    private LinkCodeManager linkCodes;
    private BuiltInDiscordBot builtInDiscord;
    private TagAccessService access;
    private TagMenu tagMenu;
    private TagAdminMenu tagAdminMenu;
    private boolean placeholdersRegistered;
    private GitHubUpdateChecker updateChecker;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migrateMissingConfigOptions();
        saveResource("README.txt", false);
        saveResource("player-selections.yml", false);
        saveResource("discord-links.yml", false);
        getServer().getPluginManager().registerEvents(this, this);

        selections = new PlayerSelectionStore(this);
        discordLinks = new DiscordLinkStore(this);
        try {
            selections.load();
            discordLinks.load();
        } catch (Exception exception) {
            getLogger().severe("Could not load player data: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        long codeLifetime = getConfig().getLong("access.discord.link-code-lifetime-seconds", 300L);
        linkCodes = new LinkCodeManager(codeLifetime);
        DiscordSrvRoleProvider discordSrv = new DiscordSrvRoleProvider(this);
        builtInDiscord = new BuiltInDiscordBot(this, discordLinks, linkCodes);
        access = new TagAccessService(this, discordSrv, builtInDiscord);
        access.setRefreshCallback(this::schedulePlayerRefresh);

        for (TagType type : TagType.values()) {
            TagCatalog catalog = new TagCatalog(this, type);
            try {
                catalog.reload(getConfig());
            } catch (RuntimeException exception) {
                getLogger().severe("Could not load " + type.displayName().toLowerCase() + " definitions: " + exception.getMessage());
            }
            catalogs.put(type, catalog);
            displayModules.put(type, new TagDisplayModule(this, type, catalog, selections, access));
        }

        tagMenu = new TagMenu(this, catalogs, displayModules, selections, access);
        tagAdminMenu = new TagAdminMenu(this);
        getServer().getPluginManager().registerEvents(tagMenu, this);
        getServer().getPluginManager().registerEvents(tagAdminMenu, this);
        getServer().getPluginManager().registerEvents(new PlayerTagListener(List.copyOf(displayModules.values())), this);
        registerCommands();
        if (!isEnabled()) {
            return;
        }

        access.start();
        for (TagDisplayModule module : displayModules.values()) {
            try {
                module.start();
            } catch (RuntimeException exception) {
                getLogger().severe("Could not start a tag display module: " + exception.getMessage());
            }
        }

        registerPlaceholderExpansionIfAvailable();
        logStartupBanner();
        warnAboutDisabledModules();
        updateChecker = new GitHubUpdateChecker(this);
        updateChecker.checkAsync();
    }

    @Override
    public void onDisable() {
        for (TagDisplayModule module : displayModules.values()) {
            try {
                module.stop();
            } catch (RuntimeException exception) {
                getLogger().warning("A tag display module did not stop cleanly: " + exception.getMessage());
            }
        }
        if (access != null) {
            access.stop();
        }
        if (updateChecker != null) {
            updateChecker.stop();
        }
    }

    public boolean reloadPluginConfiguration() {
        try {
            reloadConfig();
            migrateMissingConfigOptions();
        } catch (RuntimeException exception) {
            getLogger().severe("Configuration reload failed: " + exception.getMessage());
            return false;
        }

        if (updateChecker != null) {
            updateChecker.checkAsync();
        }

        long codeLifetime = getConfig().getLong("access.discord.link-code-lifetime-seconds", 300L);
        if (linkCodes != null) {
            linkCodes.setLifetimeSeconds(codeLifetime);
        }
        access.reloadMode(true);
        boolean loadedAny = false;
        for (Map.Entry<TagType, TagCatalog> entry : catalogs.entrySet()) {
            try {
                entry.getValue().reload(getConfig());
                loadedAny = true;
            } catch (RuntimeException exception) {
                getLogger().severe("Could not reload " + entry.getKey().displayName().toLowerCase()
                        + " definitions: " + exception.getMessage());
            }
        }
        for (TagDisplayModule module : displayModules.values()) {
            module.reload();
        }
        warnAboutDisabledModules();
        return loadedAny;
    }

    public boolean saveAndReloadPluginConfiguration() {
        try {
            saveConfig();
        } catch (RuntimeException exception) {
            getLogger().severe("Could not save configuration: " + exception.getMessage());
            return false;
        }
        return reloadPluginConfiguration();
    }

    private void migrateMissingConfigOptions() {
        Configuration defaults = getConfig().getDefaults();
        if (defaults == null) return;

        int added = copyMissingOptions(getConfig(), defaults, true);
        if (added == 0) return;
        try {
            saveConfig();
            getLogger().info("Updated config.yml with " + added
                    + " missing default option(s). Existing values and tag definitions were preserved.");
        } catch (RuntimeException exception) {
            getLogger().warning("Could not save migrated config.yml options: " + exception.getMessage());
        }
    }

    private int copyMissingOptions(ConfigurationSection target, ConfigurationSection defaults, boolean root) {
        int added = 0;
        for (String key : defaults.getKeys(false)) {
            if (root && (key.equals("headtags") || key.equals("gangtags"))) {
                continue;
            }

            ConfigurationSection defaultChild = defaults.getConfigurationSection(key);
            if (defaultChild != null) {
                ConfigurationSection targetChild = target.getConfigurationSection(key);
                if (!target.isSet(key)) {
                    targetChild = target.createSection(key);
                    copyComments(target, defaults, key);
                    added++;
                } else if (targetChild == null) {
                    getLogger().warning("Keeping existing config.yml value at '" + key
                            + "'; it is not a section, so defaults beneath it were not migrated.");
                    continue;
                }
                added += copyMissingOptions(targetChild, defaultChild, false);
            } else if (!target.isSet(key)) {
                target.set(key, defaults.get(key));
                copyComments(target, defaults, key);
                added++;
            }
        }
        return added;
    }

    private void copyComments(ConfigurationSection target, ConfigurationSection source, String key) {
        target.setComments(key, source.getComments(key));
        target.setInlineComments(key, source.getInlineComments(key));
    }

    public void openMenu(Player player, TagType type) {
        openMenu(player, type, 0);
    }

    public void openMenu(Player player, TagType type, int page) {
        if (!isModuleEnabled(type)) {
            player.sendMessage(moduleDisabledMessage(player, type));
            return;
        }
        tagMenu.open(player, type, page);
    }

    public void openAdminMenu(Player player) {
        if (!isAdminMenuEnabled()) {
            player.sendMessage(Component.text("The tag admin menu is disabled in the plugin config."));
            return;
        }
        if (tagAdminMenu != null) tagAdminMenu.open(player);
    }

    public boolean isModuleEnabled(TagType type) {
        return getConfig().getBoolean("modules." + type.configKey() + ".enabled", true);
    }

    public Component moduleDisabledMessage(Player player, TagType type) {
        if (!player.hasPermission("sltagdisplay.admin")) {
            return Component.text("That option is disabled.");
        }
        return Component.text(type.displayName() + "s are disabled. Enable modules."
                + type.configKey() + ".enabled in config.yml and run /tagdisplay reload. "
                + "Required permission: sltagdisplay.admin.");
    }

    public boolean isAdminMenuEnabled() {
        return getConfig().getBoolean("admin-menu.enabled", true);
    }

    public void cancelAdminPrompt(Player player) {
        if (tagAdminMenu != null) tagAdminMenu.cancelPrompt(player);
    }

    public void beginDiscordLink(Player player) {
        if (access.mode() == AccessMode.DISCORDSRV) {
            player.sendMessage(Component.text("Link your accounts through DiscordSRV with /discord link."));
            return;
        }
        if (access.mode() != AccessMode.BUILTIN_DISCORD) {
            player.sendMessage(Component.text("Built-in Discord linking is disabled. Ask an admin to change access.mode."));
            return;
        }
        if (builtInDiscord == null || !builtInDiscord.isAvailable()) {
            player.sendMessage(Component.text("The built-in Discord bot is not connected right now."));
            return;
        }
        String code = linkCodes.issue(player.getUniqueId());
        if (code == null) {
            player.sendMessage(Component.text("Please wait 30 seconds before requesting another link code."));
            return;
        }
        player.sendMessage(Component.text("Your one-time Discord link code is: " + code));
        player.sendMessage(Component.text("In the configured Discord server, run /sltagdisplay link and enter this code. It expires in "
                + getConfig().getLong("access.discord.link-code-lifetime-seconds", 300L) + " seconds. Keep it private."));
    }

    public void unlinkDiscordAccount(Player player) {
        if (access.mode() == AccessMode.DISCORDSRV) {
            player.sendMessage(Component.text("Unlink this account through DiscordSRV with /discord unlink."));
            return;
        }
        if (access.mode() != AccessMode.BUILTIN_DISCORD) {
            player.sendMessage(Component.text("Built-in Discord linking is disabled."));
            return;
        }
        linkCodes.remove(player.getUniqueId());
        String oldDiscordId = discordLinks.unlink(player.getUniqueId());
        if (oldDiscordId == null) {
            player.sendMessage(Component.text("Your Minecraft account is not linked to Discord."));
        } else {
            player.sendMessage(Component.text("Your built-in Discord link was removed."));
            for (TagDisplayModule module : displayModules.values()) {
                module.refresh(player);
            }
        }
    }

    public void refreshPlayer(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) {
            return;
        }
        for (TagDisplayModule module : displayModules.values()) {
            module.refresh(player);
        }
    }

    private void schedulePlayerRefresh(UUID playerId) {
        if (isEnabled()) {
            Bukkit.getScheduler().runTask(this, () -> refreshPlayer(playerId));
        }
    }

    private void registerCommands() {
        PluginCommand headtag = getCommand("headtag");
        PluginCommand gangtag = getCommand("gangtag");
        PluginCommand tagdisplay = getCommand("tagdisplay");
        if (headtag == null || gangtag == null || tagdisplay == null) {
            getLogger().severe("A required command is missing from plugin.yml; disabling SL Tag Display.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        headtag.setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("This command can only be used in game.");
                return true;
            }
            openMenu(player, TagType.HEADTAG);
            return true;
        });
        gangtag.setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("This command can only be used in game.");
                return true;
            }
            openMenu(player, TagType.GANGTAG);
            return true;
        });
        tagdisplay.setExecutor(new TagDisplayCommand(this));
    }

    private void registerPlaceholderExpansionIfAvailable() {
        if (!getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return;
        }
        try {
            Class<?> expansionClass = Class.forName(
                    "io.github.shadowlight.tagdisplay.placeholder.HeadtagPlaceholderExpansion", true, getClassLoader());
            Object expansion = expansionClass.getConstructor(SLTagDisplayPlugin.class).newInstance(this);
            placeholdersRegistered = (boolean) expansionClass.getMethod("register").invoke(expansion);
            if (placeholdersRegistered) {
                getLogger().info("Registered PlaceholderAPI placeholder %sltagdisplay_headtag%.");
            }
        } catch (ReflectiveOperationException | LinkageError exception) {
            getLogger().warning("PlaceholderAPI is installed but the headtag placeholder could not be registered: "
                    + exception.getMessage());
        }
    }

    public TagCatalog catalog(TagType type) {
        return catalogs.get(type);
    }

    public PlayerSelectionStore selections() {
        return selections;
    }

    public TagAccessService access() {
        return access;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (updateChecker != null) {
            updateChecker.notifyIfAvailable(event.getPlayer());
        }
        warnPlayerAboutDisabledModules(event.getPlayer());
    }

    private void warnAboutDisabledModules() {
        for (TagType type : TagType.values()) {
            if (!isModuleEnabled(type)) {
                String warning = type.displayName() + " module is disabled by modules." + type.configKey()
                        + ".enabled=false. Enable it in config.yml and run /tagdisplay reload; "
                        + "sltagdisplay.admin is required to reload the configuration.";
                getLogger().warning(warning);
            }
        }
        for (Player player : getServer().getOnlinePlayers()) {
            warnPlayerAboutDisabledModules(player);
        }
    }

    private void warnPlayerAboutDisabledModules(Player player) {
        if (!player.hasPermission("sltagdisplay.admin")) return;
        for (TagType type : TagType.values()) {
            if (!isModuleEnabled(type)) {
                player.sendMessage(Component.text("[SL Tag Display] Warning: " + type.displayName()
                        + " module is disabled (modules." + type.configKey() + ".enabled=false). "
                        + "Enable it in config.yml and run /tagdisplay reload. Required permission: sltagdisplay.admin."));
            }
        }
    }

    private void logStartupBanner() {
        var console = getServer().getConsoleSender();
        try (var banner = getResource("startup-banner.txt")) {
            if (banner != null) {
                new String(banner.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines()
                        .map(line -> line.equals("----------------------------------------") ? "§8" + line : line)
                        .forEach(console::sendMessage);
            }
        } catch (java.io.IOException exception) {
            getLogger().warning("Could not read startup banner: " + exception.getMessage());
        }
        console.sendMessage(" §b◆ SL Tag Display");
        console.sendMessage(" §7Player-selected headtags and gangtags");
        console.sendMessage(" §7Version: " + getDescription().getVersion());
        console.sendMessage(" §7Access: " + access.mode().configValue());
        console.sendMessage(" §7Integrations: " + integrationSummary());
        console.sendMessage("§8----------------------------------------");
        console.sendMessage("§b  ✔ SL Tag Display is ready");
        console.sendMessage("§7  Headtags: " + moduleStatus(TagType.HEADTAG)
                + " | Gangtags: " + moduleStatus(TagType.GANGTAG));
        console.sendMessage("§7  Commands: /headtag, /gangtag, /tagdisplay");
        console.sendMessage("§8----------------------------------------");

        if (getConfig().getBoolean("debug.list-active-tags-on-startup", true)) {
            logActiveTags(TagType.HEADTAG);
            logActiveTags(TagType.GANGTAG);
        }
    }

    private void logActiveTags(TagType type) {
        if (!isModuleEnabled(type)) {
            getLogger().info(type.displayName() + " module is disabled; no active tags.");
            return;
        }
        List<TagDefinition> tags = List.copyOf(catalogs.get(type).all());
        if (tags.isEmpty()) {
            getLogger().info("Active " + type.displayName().toLowerCase() + "s: none");
            return;
        }
        getLogger().info("Active " + type.displayName().toLowerCase() + "s:");
        for (TagDefinition tag : tags) {
            String permission = tag.permission() == null || tag.permission().isBlank()
                    ? "none (Discord role access)" : tag.permission();
            getLogger().info("  " + tag.id() + " -> permission: " + permission);
        }
    }

    private String moduleStatus(TagType type) {
        return isModuleEnabled(type) ? catalogs.get(type).all().size() + " active" : "disabled";
    }

    private String integrationSummary() {
        java.util.ArrayList<String> integrations = new java.util.ArrayList<>();
        for (String name : List.of("LuckPerms", "PlaceholderAPI", "DiscordSRV")) {
            var installed = getServer().getPluginManager().getPlugin(name);
            if (installed != null && installed.isEnabled()) integrations.add(name);
        }
        if (access.mode() == AccessMode.BUILTIN_DISCORD) integrations.add("Built-in Discord");
        return integrations.isEmpty() ? "None" : String.join(", ", integrations);
    }
}
