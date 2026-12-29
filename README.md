<img src="assets/sl-tagdisplay-banner.svg" alt="SL Tag Display banner" width="100%">

[![Latest release](https://img.shields.io/github/v/release/xShadowLightx/sl_tagdisplay?display_name=tag&label=release)](https://github.com/xShadowLightx/sl_tagdisplay/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/xShadowLightx/sl_tagdisplay/total?label=downloads)](https://github.com/xShadowLightx/sl_tagdisplay/releases)
![Paper versions](https://img.shields.io/badge/Paper-1.21.11%20%7C%2026.3%2B-27a9e1)

# SL Tag Display

SL Tag Display is a Minecraft Java plugin for Paper servers. Players choose a headtag and a gangtag from tags they are allowed to use, and the plugin displays each in its own place around their name.

The project is in early development. The current build includes tag displays, selection menus and saved choices, permission and Discord role access, Discord account linking, and a PlaceholderAPI headtag placeholder. We’ll keep this page up to date as the plugin grows.

## What the plugin will do

### Headtags

- Show the player's selected headtag above their name in the world.
- Provide an appended PlaceholderAPI placeholder for server owners to use in chat formats.
- Leave the server's existing chat format and tab list alone. In particular, the plugin will not replace or reorder LuckPerms prefixes or TAB formatting. The headtag appears in chat only when a server owner adds its placeholder to their chat format.

### Gangtags

- Show the player's selected gangtag below their name in the world.
- Keep the gangtag out of chat and tab list formatting by default.
- Any later gangtag placeholder will be opt-in: it will have no effect unless a server owner explicitly adds it to a format.

### Player choices and permissions

- Players choose their own active headtag and gangtag from in-game menus.
- Access can use permission nodes, DiscordSRV-linked Discord roles, or the plugin's optional built-in Discord bot and account-link flow. Choose one with `access.mode` in `config.yml`.
- A tag's permission node always grants access, including in either Discord mode. A Discord role can also grant access to a player who does not have that permission node.
- `sltagdisplay.headtag.*` grants every configured headtag, and `sltagdisplay.gangtag.*` grants every configured gangtag. These also grant access when Discord role access is enabled.
- Discord access can be switched off completely by setting `access.mode: permissions`. Permission nodes then become the sole access method. `fallback-to-permissions: true` can additionally grant access from a tag's permission node when the selected Discord provider is unavailable or still loading.
- Each tag can list multiple Discord role IDs, and one Discord role can be listed on multiple tags. When permission fallback is enabled, configure a permission node on every Discord-gated tag too.
- `access.discord.guild-id` accepts multiple Discord server IDs as a comma-separated value or YAML list. DiscordSRV and the built-in bot check configured servers for a linked player's matching tag role.
- LuckPerms can manage the permission nodes, along with any other compatible permissions plugin.
- Players cannot create or edit tag definitions.
- A player's headtag and gangtag choices are saved separately.

### Administration and reliability

- Administrators can create, edit, and remove tag definitions from the in-game management menu.
- Administrators can reload tag configuration without restarting the server.
- The headtag and gangtag systems are separate modules. An issue in one should not disable the other.


## Optional integrations

- **DiscordSRV:** can supply linked account and Discord role information without requiring this plugin to run its own bot.
- **Built-in Discord bot:** optional alternative to DiscordSRV. Players run `/tagdisplay link`, then use the one-time code with the bot's `/sltagdisplay link` Discord command. Set the bot token in the environment variable named by `access.discord.token-environment-variable`; the default is `SLTAGDISPLAY_DISCORD_TOKEN`. The bot needs the Server Members privileged intent enabled in the Discord Developer Portal.
- **LuckPerms:** can manage permission nodes used directly or as a fallback. The plugin uses normal server permission checks.
- **PlaceholderAPI:** provides `%sltagdisplay_headtag%` for chat-format plugins. PlaceholderAPI is optional; in-world displays work without it.
- **TAB:** the plugin will not modify TAB's player list formatting.
- **GitHub Releases:** on startup, the plugin checks the configured repository for a newer release. Operators receive a clickable release notice in chat when an update is available. Set `update-check.enabled: false` to turn this off.
- **Startup tag listing:** logs every loaded headtag and gangtag with its permission node by default. Set `debug.list-active-tags-on-startup: false` to hide the listing.

To use only permission nodes, set `access.mode: permissions`; no Discord connection is started. Permission nodes always grant access regardless of role membership. Set `access.fallback-to-permissions: true` if you also want permission nodes to grant access to players who lack a Discord role while Discord is unavailable or still loading.

## In-game tag management

Players with `sltagdisplay.admin` can run `/tagdisplay admin` to open the management menu. Select headtags or gangtags, then create a tag or click an existing one to edit its display text, permission node, Discord role IDs, and menu icon. The menu also includes a delete confirmation. When entering a permission node, role list, or icon, type `none` to clear the value where supported. Type `cancel` or run `/tagdisplay cancel` to leave a text prompt. Changes save to `plugins/SLTagDisplay/config.yml` and reload the tag definitions immediately.

Set `admin-menu.enabled: false` to disable the in-game admin menu. Set `modules.headtags.enabled` or `modules.gangtags.enabled` to `false` to stop that module's displays and player selection menu. These options take effect after `/tagdisplay reload`; the tag definitions stay in the config for later re-enabling. A disabled module produces a console warning and a chat warning for admins with `sltagdisplay.admin` on startup, reload, and admin join. Admins who open its menu see the setting and required permission; regular players only see that the option is disabled.

When the plugin starts, it adds missing default configuration options to an existing `config.yml` while keeping current values and tag definitions. You do not need to replace or rebuild your server's config after updating the plugin.

## Build

The project uses Gradle and Paper's standard Bukkit-compatible `plugin.yml` format.

```text
gradle build -PpaperTarget=26.3
gradle build -PpaperTarget=1.21.11
```

The output JAR filename identifies its target. The Paper version can be changed with `paperTarget`; use a supported 26.x release for the main build, or `1.21.11` for the compatibility build.

## Support

For help with SL Tag Display, join the [ShadowLight Discord support server](https://discord.gg/FMvSubmg3M).

## Current implementation status

- Tag configuration, menus, saved choices, display entities, and permission/Discord role checks: implemented.
- DiscordSRV role lookup and optional built-in Discord bot/link flow: implemented; needs configuration and live-server verification.
- PlaceholderAPI headtag expansion: implemented and optional.
- In-game creation, editing, and deletion of tag definitions: implemented through `/tagdisplay admin`.
- In Game Player Manageable Tag Access - Allow players to give owned tags to others in game (non discord stack): Planned / WIP
- In Game Player Manageable Tag Access #2 - (Discord Stack) same as before, but also assigns the cooresponding discord role : Planned / WIP
- Version Compatibility : Planned / WIP
- CraftingStore / Tebex Compt. Hooks : Planned / WIP




## Known Issues

-when the player moves, the tags appear to "jump" as the player moves around. this is an intentional side effect of the text placement magic at work. there is no plans to change this. 

- when tags are set, TagDisplay does not have built in functionality for checking and processing player state changes (noclip, vanish, spectator, etc) so the tags will remain on untill manualy turned off. thus showing the player location if you are using vanish for example. functionality for this may be added in a future update
