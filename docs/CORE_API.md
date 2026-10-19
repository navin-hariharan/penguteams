# Core module API (`dev.penguteams.core`)

The core module is the foundation the other modules build on: SNBT reading and writing, the SNBT
config system and its editor screens, networking helpers, icons and colours, the GUI widget toolkit,
the sidebar buttons, permission and stage providers, and JEI / REI / EMI support.
Client-only code lives in `client` sub-packages. Translation keys use the `penguteams.core.*`
prefix; ids (payloads, textures, sidebar buttons, items) use the `penguteams` namespace.

## Bootstrapping

```java
CoreModule.init(IEventBus modBus, ModContainer container, Dist dist); // called by PenguTeams
CoreClient.init(IEventBus modBus);                                     // called from CoreModule on Dist.CLIENT
```

Payload ids are `penguteams:core/<name>`. The core module registers no commands.

## Networking: `net.NetworkHelper`

```java
NetworkHelper.registerC2S(MyPayload.TYPE, MyPayload.STREAM_CODEC, MyPayload::handle);
NetworkHelper.registerS2C(MyPayload.TYPE, MyPayload.STREAM_CODEC, MyPayload::handle);
NetworkHelper.sendTo(ServerPlayer, payload); NetworkHelper.sendToAll(MinecraftServer, payload); NetworkHelper.sendToServer(payload);
StreamCodec<B, E> NetworkHelper.enumStreamCodec(Class<E>)
```

Call the `register*` methods during your module's `init`, before `RegisterPayloadHandlersEvent` fires.

## Config: `snbt.config.SNBTConfig` and `config.manager.ConfigManager`

```java
SNBTConfig CFG = SNBTConfig.create("mymod-client");
BooleanValue SHOW = CFG.addGroup("ui").addBoolean("show_hud", true).comment("Show the HUD");
ConfigManager.getInstance().registerClientConfig(CFG, "mymod.client_settings");                       // config/<name>.snbt
ConfigManager.getInstance().registerServerConfig(CFG2, "mymod.server_settings", true, changedOnServer -> {}); // world/serverconfig, synced when true
ConfigManager.getInstance().registerStartupConfig(CFG3, "mymod.startup_settings");
ConfigManager.getInstance().save(key);
```

Value types: boolean, int, long, double, enum, string, string list, string map and int array.
Server configs have a default copy in `config/` that seeds new worlds, and a per-world copy in
`<world>/serverconfig/`.

Client UI: `ConfigManagerClient.editConfig(key[, readOnly])` opens the editor and returns whether it
could. `ConfigManagerClient.createConfigGroup(key)` returns an `Optional<ConfigGroup>`. For a custom
screen, build `new ConfigGroup(id, accepted -> ...)` (the callback is a `ConfigCallback`) and fill it
with `addBool`, `addInt`, `addLong`, `addDouble`, `addString`, `addEnum`, `addList` and `addColor`,
nesting with `getOrCreateSubgroup(id)`; then call `new EditConfigScreen(group).openGui()`.
`ConfigGroup.forConfig(SNBTConfig, groupName, serverConfig)` builds a group for an existing config.
Values marked `excluded()` are saved but not shown in the editor.

SNBT I/O: `SNBT.read / write / tryRead / tryWrite / writeLines`, `SNBTCompoundTag` (comments,
single-line compounds, boolean literals) and `SNBTNet` (wire format).

## Icons and colours

- `Color4I` is a colour, not an `Icon`; turn it into one with `Color4I.rgb(0xRRGGBB).toIcon()`.
  Other helpers: `rgba(int)`, `hsb(...)`, `fromString("#AARRGGBB")`, `withAlpha`.
- `Icon.getIcon(String | ResourceLocation | JsonElement)`, `Icon.empty()`, `combineWith`, `withTint`,
  `withColor`, `withBorder`, `withPadding`, `withUV`. Codecs: `Icon.CODEC` (JSON) and
  `Icon.STREAM_CODEC` (network).
- `Icons.*` (in `client.icon`) map to `penguteams:textures/core/icons/<name>.png`.
- Faces: `FaceIcon.getFace(GameProfile)` and `EntityIconLoader.getIcon(EntityType | Entity)`. An
  entity with a settings file (`assets/<ns>/textures/faces/<path>.json`) uses it; otherwise a
  `GeneratedFaceIcon` is painted from its spawn-egg colours, and without an egg `faces/normal.png`
  or `faces/hostile.png` is used.

## Client hooks (all on `NeoForge.EVENT_BUS`)

- `CustomClickEvent` is posted for click strings `custom:<ns>:<id>` (chat, sidebar, config). Call
  `setHandled()` (or cancel it) once you have handled it.

  ```java
  NeoForge.EVENT_BUS.addListener((CustomClickEvent e) -> { if (e.id().equals(MY_ID)) { openMyScreen(); e.setHandled(); } });
  ```
- `RegisterCustomColorEvent`: `register("my_color", TextColor)` adds a named colour for text components.
- `SidebarButtonCreatedEvent#getButton()` returns a `RegisteredSidebarButton`, on which you can call
  `addVisibilityCondition(BooleanSupplier)`, `addOverlayRender(ButtonOverlayRender)`,
  `setTooltipOverride(Supplier<List<Component>>)` and `setForceHidden(boolean)`.

## Sidebar buttons

Buttons are data: `assets/<ns>/sidebar_buttons/<path>.json` with the fields `icon`, `click[]`,
`shift_click[]`, `tooltip[]`, `shift_tooltip[]`, `requires_op`, `required_mods[]`, `sort_index`,
`default_enabled`, `loading_screen` and `environment_condition`. The name key is
`sidebar_button.<ns>.<path with / as .>`, plus `.tooltip`.

Only `icon` and `click` are required.

Bundled buttons: `penguteams:config` (opens the client settings through the click action
`static_method:dev.penguteams.core.client.util.ClientUtils:openClientConfig`),
`penguteams:teams/my_team`, `penguteams:teams/team_lives`, `penguteams:claims/chunks` (world map) and
`penguteams:claims/claim_chunks` (claim manager). Click actions (`ClientUtils.handleClick`):
`http(s):<url>` (with the vanilla link prompt), `file:<path>`, `command:<command>`,
`static_method:<class>:<method>` (a public static no-argument method, run on the client) and
`custom:<ns>:<path>` or any other `<ns>:<path>`, which posts a `CustomClickEvent`. Right-clicking the
sidebar enters edit mode, where buttons can be dragged, added and removed; the layout is saved in
`config/penguteams-client.snbt` (`sidebar.buttons`), next to `sidebar.enabled` and `sidebar.position`.

## Widgets: `client.ui`

`BaseScreen`, `Panel`, `Widget`, `Button`, `TextBox`, `ContextMenu` and friends, plus ready-made screens:

- `AbstractThreePanelScreen<T extends Panel>`: top, main and bottom panel. Implement `doCancel`,
  `doAccept`, `getTopPanelHeight` and `createMainPanel`; optionally override `mainPanelInset()`.
- `AbstractButtonListScreen`: optional search box (`setHasSearchBox`, `getFilterText`) and `addButtons(Panel)`.
- `AbstractGroupedButtonListScreen<G, E>(Component title)`: implement `getGroups()`
  (`List<GroupData<G, E>>`) and `createRowPanel(Panel, E)`. Groups can be collapsed.
- `KeyReferenceScreen(String... langKeys)` or `KeyReferenceScreen(List<KeyReferenceScreen.Entry>)`.
- `LoadingScreen([title])`, `SimpleToast.info / error(title, subtitle)`, and
  `config.ui.EditStringConfigOverlay` for inline text editing.
- `ColorSelectorPanel`, `ContextMenu`, `DropDownMenu`, `ModalPanel` and the Nord-styled `NordButton` /
  `NordTheme` (`NordColors`).

## Input: `client.input.InputHelper`

```java
public static final KeyMapping OPEN = InputHelper.createSimpleKeyMapping("key.mymod.open", "key.categories.mymod", GLFW.GLFW_KEY_J);
InputHelper.createKeyMapping(name, category, keyCode, KeyModifier.CONTROL, KeyConflictContext.IN_GAME);
```

Mappings created before `RegisterKeyMappingsEvent` are registered automatically.

## Integrations: `integration.*`

- `PermissionHelper`: uses LuckPerms when it is installed, otherwise a fallback that returns the
  defaults. Integers and strings are read from LuckPerms *meta* values, booleans from permission
  checks (an undefined node returns the default). Install your own provider with
  `PermissionHelper.getInstance().setProviderImpl(...)`.
- `StageHelper`: Game Stages when installed, otherwise entity tags. `getInstance().getProvider()`
  returns the active provider; `setProviderImpl` replaces it.
- `client.integration`: JEI, REI and EMI plugins, each loaded only by its own mod. They keep the item
  list overlay clear of the sidebar; the JEI plugin also lets JEI look up items and fluids under the
  cursor in the mod's screens (skipped when REI is installed).

## Notes

- Entity faces are generated rather than shipped as one texture per mob.
