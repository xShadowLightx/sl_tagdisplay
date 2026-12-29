===============================================================================
                              SL TAG DISPLAY
                    Player selected headtags and gangtags
===============================================================================

Thank you for installing SL Tag Display!

This file is included for server owners and administrators. It is plain text so
it can be opened in Visual Studio Code, Notepad, or any other text editor.


1. QUICK START
-------------------------------------------------------------------------------

1) Start the server once to create plugins/SLTagDisplay/config.yml.
2) Edit the headtags and gangtags sections in config.yml.
3) Give players the permission nodes listed under each tag, or configure
   Discord role access.
4) Run /tagdisplay reload, or restart the server.
5) Players can use /headtag and /gangtag to choose an available tag.

Each tag needs display text and an access rule. Tags with invalid or missing
settings are skipped and a warning is written to the server console.


2. PLAYER COMMANDS
-------------------------------------------------------------------------------

/headtag                 Open the headtag selection menu.
/gangtag                 Open the gangtag selection menu.
/tagdisplay help         Show the plugin commands.
/tagdisplay link         Create a one time code for built in Discord linking.
/tagdisplay unlink       Unlink the player's Discord account.
/tagdisplay cancel       Cancel an active admin text prompt.


3. ADMIN COMMANDS
-------------------------------------------------------------------------------

/tagdisplay admin        Open the in game tag management menu.
/tagdisplay reload       Reload the plugin configuration and tag definitions.

The management menu can create, edit, and delete tags. Admin menu access uses
the sltagdisplay.admin permission. The menu can be disabled in config.yml with
admin-menu.enabled: false.


4. PERMISSIONS
-------------------------------------------------------------------------------

sltagdisplay.admin          Manage tags and reload the plugin.
sltagdisplay.update-notify  Receive GitHub release update notices.
sltagdisplay.headtag.*      Use every configured headtag.
sltagdisplay.gangtag.*      Use every configured gangtag.

Each tag also has its own configured permission. For example:

  sltagdisplay.headtag.shadowlight001
  sltagdisplay.gangtag.publictag001

Permission nodes grant access even when Discord access is enabled. A matching
Discord role can also grant access to a linked player.


5. CONFIGURATION
-------------------------------------------------------------------------------

The main configuration is plugins/SLTagDisplay/config.yml.

access.mode can be set to:
  permissions       Use configured permission nodes only.
  discordsrv        Check roles through DiscordSRV account links.
  builtin-discord   Use this plugin's optional Discord bot and link flow.

Each tag can list one or more Discord role IDs:

  discord-roles:
    - "123456789012345678"
    - "234567890123456789"

access.discord.guild-id accepts multiple server IDs. You can use a
comma-separated value:

  guild-id: "123456789012345678, 234567890123456789"

Or a YAML list:

  guild-id:
    - "123456789012345678"
    - "234567890123456789"

fallback-to-permissions controls whether a configured tag permission can grant
access while Discord role information is unavailable or still loading. Direct
permission access always takes precedence.

Other useful options:
  modules.headtags.enabled: false   Disable the headtag module.
  modules.gangtags.enabled: false   Disable the gangtag module.
  debug.list-active-tags-on-startup: false   Hide the startup tag listing.
  update-check.enabled: false      Disable GitHub update checks.

The plugin adds missing default config options when it loads an older config.
Existing values and tag definitions are kept.


6. DISCORD INTEGRATIONS
-------------------------------------------------------------------------------

DiscordSRV:
  - Install and configure DiscordSRV.
  - Set access.mode to discordsrv.
  - Configure the Discord server IDs and role IDs in config.yml.
  - Link Minecraft accounts through DiscordSRV.

Built in Discord bot:
  - Set access.mode to builtin-discord.
  - Create a Discord bot and enable the Server Members intent.
  - Invite the bot to each configured server with the needed permissions.
  - Set the bot token in the environment variable named by
    access.discord.token-environment-variable. The default is
    SLTAGDISPLAY_DISCORD_TOKEN.
  - In Minecraft, run /tagdisplay link. Then use the bot's /sltagdisplay link
    command in Discord with the one time code.

Discord integration access requires a linked Minecraft account and membership
in a configured Discord server with a role listed on the tag.


7. OPTIONAL PLACEHOLDER
-------------------------------------------------------------------------------

With PlaceholderAPI installed, use this placeholder in chat formats:

  %sltagdisplay_headtag%

The placeholder returns the player's selected headtag. SL Tag Display does not
change chat format or tab list settings on its own.


8. DATA AND TROUBLESHOOTING
-------------------------------------------------------------------------------

plugins/SLTagDisplay/player-selections.yml stores player selections.
plugins/SLTagDisplay/discord-links.yml stores built in Discord account links.

Check the server console at startup for loaded tag counts and warnings. If a
tag is unavailable, confirm that its display and permission or Discord role
IDs are configured correctly, then run /tagdisplay reload.

The plugin copies this README.txt into its data folder if no copy exists. It
does not overwrite an existing README.txt, so server owners can add local notes.


Project and releases:
https://github.com/xShadowLightx/sl_tagdisplay

Discord support:
https://discord.gg/FMvSubmg3M

===============================================================================
