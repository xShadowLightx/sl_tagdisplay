package io.github.shadowlight.tagdisplay.menu;

import io.github.shadowlight.tagdisplay.SLTagDisplayPlugin;
import io.github.shadowlight.tagdisplay.model.TagType;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class TagAdminMenu implements Listener {
    private static final int PAGE_SIZE = 45;
    private static final Pattern VALID_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private final SLTagDisplayPlugin plugin;
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();

    public TagAdminMenu(SLTagDisplayPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        if (!plugin.isAdminMenuEnabled()) {
            player.sendMessage(Component.text("The tag admin menu is disabled in the plugin config."));
            return;
        }
        InventoryHolder holder = new Holder(Screen.ROOT, null, null, 0);
        Inventory inventory = inventory(holder, 27, "Tag Display Admin");
        inventory.setItem(11, item(Material.NAME_TAG, Component.text("Manage headtags"),
                List.of(Component.text("Create, edit, or delete headtags."))));
        inventory.setItem(15, item(Material.IRON_NUGGET, Component.text("Manage gangtags"),
                List.of(Component.text("Create, edit, or delete gangtags."))));
        player.openInventory(inventory);
    }

    private void openList(Player player, TagType type, int requestedPage) {
        List<String> ids = tagIds(type);
        int pageCount = Math.max(1, (ids.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pageCount - 1));
        Holder holder = new Holder(Screen.LIST, type, null, page);
        Inventory inventory = inventory(holder, 54, "Manage " + type.displayName() + "s");
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, ids.size());
        for (int index = start; index < end; index++) {
            String id = ids.get(index);
            String path = type.configKey() + "." + id;
            String displayText = plugin.getConfig().getString(path + ".display", id);
            Component display;
            try {
                display = MINI_MESSAGE.deserialize(displayText);
            } catch (RuntimeException ignored) {
                display = Component.text(displayText);
            }
            Material icon = Material.matchMaterial(plugin.getConfig().getString(path + ".icon", "NAME_TAG"));
            if (icon == null || !icon.isItem()) icon = Material.NAME_TAG;
            inventory.setItem(index - start, item(icon, display,
                    List.of(Component.text("ID: " + id), Component.text("Click to edit."))));
            holder.addTag(index - start, id);
        }
        if (page > 0) inventory.setItem(45, item(Material.ARROW, Component.text("Previous page"), List.of()));
        inventory.setItem(48, item(Material.PAPER, Component.text("Page " + (page + 1) + " of " + pageCount),
                List.of(Component.text(ids.size() + " configured tag(s)"))));
        inventory.setItem(49, item(Material.EMERALD, Component.text("Create a tag"),
                List.of(Component.text("Start a new " + type.displayName().toLowerCase(Locale.ROOT) + "."))));
        inventory.setItem(50, item(Material.BARRIER, Component.text("Back to tag types"), List.of()));
        if (page + 1 < pageCount) inventory.setItem(53, item(Material.ARROW, Component.text("Next page"), List.of()));
        if (ids.isEmpty()) {
            inventory.setItem(22, item(Material.BOOK, Component.text("No tags configured"),
                    List.of(Component.text("Use Create a tag to add one."))));
        }
        player.openInventory(inventory);
    }

    private void openDetails(Player player, TagType type, String id, int page) {
        String path = type.configKey() + "." + id;
        if (plugin.getConfig().getConfigurationSection(path) == null) {
            player.sendMessage(Component.text("That tag no longer exists."));
            openList(player, type, page);
            return;
        }
        Holder holder = new Holder(Screen.DETAILS, type, id, page);
        Inventory inventory = inventory(holder, 27, "Edit " + type.displayName() + ": " + id);
        inventory.setItem(10, item(Material.WRITABLE_BOOK, Component.text("Edit display text"),
                List.of(Component.text(plugin.getConfig().getString(path + ".display", "")),
                        Component.text("Supports MiniMessage formatting."))));
        inventory.setItem(12, item(Material.NAME_TAG, Component.text("Edit permission node"),
                List.of(Component.text(valueOrNone(plugin.getConfig().getString(path + ".permission", ""))),
                        Component.text("A configured node always grants access."))));
        List<String> roles = plugin.getConfig().getStringList(path + ".discord-roles");
        inventory.setItem(14, item(Material.ENDER_EYE, Component.text("Edit Discord role IDs"),
                List.of(Component.text(roles.isEmpty() ? "None configured" : String.join(", ", roles)),
                        Component.text("Enter comma-separated role IDs, or none."))));
        inventory.setItem(16, item(Material.ITEM_FRAME, Component.text("Change menu icon"),
                List.of(Component.text(plugin.getConfig().getString(path + ".icon", "NAME_TAG")),
                        Component.text("Enter a Bukkit material name."))));
        inventory.setItem(22, item(Material.TNT, Component.text("Delete tag"),
                List.of(Component.text("This also clears this tag from player selections."))));
        inventory.setItem(26, item(Material.ARROW, Component.text("Back to tag list"), List.of()));
        player.openInventory(inventory);
    }

    private void openDeleteConfirmation(Player player, TagType type, String id, int page) {
        Holder holder = new Holder(Screen.DELETE, type, id, page);
        Inventory inventory = inventory(holder, 27, "Delete tag: " + id + "?");
        inventory.setItem(11, item(Material.RED_CONCRETE, Component.text("Delete permanently"),
                List.of(Component.text("Remove the tag from config.yml."))));
        inventory.setItem(15, item(Material.LIME_CONCRETE, Component.text("Keep this tag"), List.of()));
        player.openInventory(inventory);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!player.hasPermission("sltagdisplay.admin")) {
            prompts.remove(player.getUniqueId());
            player.closeInventory();
            player.sendMessage(Component.text("You do not have permission to manage tags."));
            return;
        }
        if (!plugin.isAdminMenuEnabled()) {
            prompts.remove(player.getUniqueId());
            player.closeInventory();
            player.sendMessage(Component.text("The tag admin menu is disabled in the plugin config."));
            return;
        }

        int slot = event.getRawSlot();
        switch (holder.screen()) {
            case ROOT -> {
                if (slot == 11) openList(player, TagType.HEADTAG, 0);
                else if (slot == 15) openList(player, TagType.GANGTAG, 0);
            }
            case LIST -> {
                if (slot == 45) openList(player, holder.type(), holder.page() - 1);
                else if (slot == 50) open(player);
                else if (slot == 53) openList(player, holder.type(), holder.page() + 1);
                else if (slot == 49) startPrompt(player, new Prompt(holder.type(), null, Field.CREATE_ID, holder.page()),
                        "Type a tag ID using lowercase letters, numbers, _ or -. Type cancel to stop.");
                else {
                    String id = holder.tags().get(slot);
                    if (id != null) openDetails(player, holder.type(), id, holder.page());
                }
            }
            case DETAILS -> {
                if (slot == 10) startPrompt(player, new Prompt(holder.type(), holder.id(), Field.DISPLAY, holder.page()),
                        "Enter MiniMessage display text for " + holder.id() + ", or type cancel.");
                else if (slot == 12) startPrompt(player, new Prompt(holder.type(), holder.id(), Field.PERMISSION, holder.page()),
                        "Enter a permission node for " + holder.id() + ", or none to clear it.");
                else if (slot == 14) startPrompt(player, new Prompt(holder.type(), holder.id(), Field.ROLES, holder.page()),
                        "Enter comma-separated Discord role IDs for " + holder.id() + ", or none to clear them.");
                else if (slot == 16) startPrompt(player, new Prompt(holder.type(), holder.id(), Field.ICON, holder.page()),
                        "Enter a Bukkit item material name for " + holder.id() + ".");
                else if (slot == 22) openDeleteConfirmation(player, holder.type(), holder.id(), holder.page());
                else if (slot == 26) openList(player, holder.type(), holder.page());
            }
            case DELETE -> {
                if (slot == 11) {
                    plugin.getConfig().set(holder.type().configKey() + "." + holder.id(), null);
                    plugin.saveAndReloadPluginConfiguration();
                    player.sendMessage(Component.text("Deleted " + holder.type().displayName().toLowerCase(Locale.ROOT)
                            + " '" + holder.id() + "'."));
                    openList(player, holder.type(), holder.page());
                } else if (slot == 15) {
                    openDetails(player, holder.type(), holder.id(), holder.page());
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onChat(AsyncChatEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        if (!prompts.containsKey(playerId)) return;
        event.setCancelled(true);
        String input = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> processInput(playerId, input));
    }

    private void processInput(UUID playerId, String input) {
        Prompt prompt = prompts.remove(playerId);
        Player player = Bukkit.getPlayer(playerId);
        if (prompt == null || player == null) return;
        if (!player.hasPermission("sltagdisplay.admin")) {
            player.sendMessage(Component.text("You do not have permission to manage tags."));
            return;
        }
        if (!plugin.isAdminMenuEnabled()) {
            player.sendMessage(Component.text("The tag admin menu is disabled in the plugin config."));
            return;
        }
        if (input.equalsIgnoreCase("cancel")) {
            player.sendMessage(Component.text("Tag editing cancelled."));
            return;
        }

        if (prompt.field() == Field.CREATE_ID) {
            createTag(player, prompt.type(), input);
            return;
        }

        String path = prompt.type().configKey() + "." + prompt.id() + ".";
        try {
            switch (prompt.field()) {
                case DISPLAY -> {
                    if (input.isBlank() || MINI_MESSAGE.deserialize(input).equals(Component.empty())) {
                        player.sendMessage(Component.text("Display text cannot be empty."));
                        openDetails(player, prompt.type(), prompt.id(), prompt.page());
                        return;
                    }
                    plugin.getConfig().set(path + "display", input);
                }
                case PERMISSION -> plugin.getConfig().set(path + "permission",
                        input.equalsIgnoreCase("none") ? "" : input);
                case ROLES -> {
                    List<String> ids = new ArrayList<>();
                    if (!input.equalsIgnoreCase("none") && !input.isBlank()) {
                        for (String rawId : input.split(",")) {
                            String roleId = rawId.trim();
                            if (!roleId.matches("[0-9]{17,20}")) {
                                player.sendMessage(Component.text("Invalid Discord role ID: " + roleId));
                                openDetails(player, prompt.type(), prompt.id(), prompt.page());
                                return;
                            }
                            if (!ids.contains(roleId)) ids.add(roleId);
                        }
                    }
                    plugin.getConfig().set(path + "discord-roles", ids);
                }
                case ICON -> {
                    Material material = Material.matchMaterial(input);
                    if (material == null || !material.isItem()) {
                        player.sendMessage(Component.text("Unknown item material: " + input));
                        openDetails(player, prompt.type(), prompt.id(), prompt.page());
                        return;
                    }
                    plugin.getConfig().set(path + "icon", material.name());
                }
                case CREATE_ID -> { return; }
            }
            plugin.saveAndReloadPluginConfiguration();
            player.sendMessage(Component.text("Updated " + prompt.type().displayName().toLowerCase(Locale.ROOT)
                    + " '" + prompt.id() + "'."));
            openDetails(player, prompt.type(), prompt.id(), prompt.page());
        } catch (RuntimeException exception) {
            player.sendMessage(Component.text("Could not save that value: " + exception.getMessage()));
            openDetails(player, prompt.type(), prompt.id(), prompt.page());
        }
    }

    private void createTag(Player player, TagType type, String rawId) {
        String id = rawId.toLowerCase(Locale.ROOT);
        if (!VALID_ID.matcher(id).matches()) {
            player.sendMessage(Component.text("Invalid tag ID. Use 1–32 lowercase letters, numbers, _ or -."));
            openList(player, type, 0);
            return;
        }
        if (plugin.getConfig().getConfigurationSection(type.configKey() + "." + id) != null) {
            player.sendMessage(Component.text("A tag with ID '" + id + "' already exists."));
            openList(player, type, 0);
            return;
        }
        String path = type.configKey() + "." + id;
        plugin.getConfig().set(path + ".display", "<gray>New " + type.displayName().toLowerCase(Locale.ROOT));
        plugin.getConfig().set(path + ".permission", "sltagdisplay." + type.selectionKey() + "." + id);
        plugin.getConfig().set(path + ".discord-roles", List.of());
        plugin.getConfig().set(path + ".icon", type == TagType.HEADTAG ? "NAME_TAG" : "IRON_NUGGET");
        plugin.saveAndReloadPluginConfiguration();
        player.sendMessage(Component.text("Created " + type.displayName().toLowerCase(Locale.ROOT) + " '" + id
                + "'. Edit its text and access settings below."));
        openDetails(player, type, id, 0);
    }

    private void startPrompt(Player player, Prompt prompt, String message) {
        prompts.put(player.getUniqueId(), prompt);
        player.closeInventory();
        player.sendMessage(Component.text(message));
        player.sendMessage(Component.text("Use /tagdisplay cancel to leave this prompt."));
    }

    public void cancelPrompt(Player player) {
        if (prompts.remove(player.getUniqueId()) != null) {
            player.sendMessage(Component.text("Tag editing cancelled."));
        } else {
            player.sendMessage(Component.text("You do not have an active tag edit prompt."));
        }
    }

    private List<String> tagIds(TagType type) {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection(type.configKey());
        if (section == null) return List.of();
        return section.getKeys(false).stream().sorted(Comparator.naturalOrder()).toList();
    }

    private Inventory inventory(InventoryHolder holder, int size, String title) {
        Inventory inventory = Bukkit.createInventory(holder, size, Component.text(title));
        ((Holder) holder).setInventory(inventory);
        return inventory;
    }

    private ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(name);
            if (!lore.isEmpty()) meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private String valueOrNone(String value) {
        return value == null || value.isBlank() ? "None configured" : value;
    }

    private enum Screen { ROOT, LIST, DETAILS, DELETE }
    private enum Field { CREATE_ID, DISPLAY, PERMISSION, ROLES, ICON }
    private record Prompt(TagType type, String id, Field field, int page) { }

    private static final class Holder implements InventoryHolder {
        private final Screen screen;
        private final TagType type;
        private final String id;
        private final int page;
        private final Map<Integer, String> tags = new HashMap<>();
        private Inventory inventory;

        private Holder(Screen screen, TagType type, String id, int page) {
            this.screen = screen;
            this.type = type;
            this.id = id;
            this.page = page;
        }

        @Override
        public Inventory getInventory() { return inventory; }

        private void setInventory(Inventory inventory) { this.inventory = inventory; }
        private void addTag(int slot, String tagId) { tags.put(slot, tagId); }
        private Screen screen() { return screen; }
        private TagType type() { return type; }
        private String id() { return id; }
        private int page() { return page; }
        private Map<Integer, String> tags() { return tags; }
    }
}
