<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/banner.png" alt="Pengu's Teams: teams, chunk claims, maps and a web control panel in one NeoForge mod" /></p>

<p><strong>Pengu's Teams</strong> is an all-in-one NeoForge mod for multiplayer servers that covers everything a group needs to share a world: <strong>teams and parties</strong>, <strong>chunk claims with protection, per-player trust and force-loading</strong>, a <strong>world map, minimap and waypoints</strong>, and a <strong>web control panel</strong> that runs right inside your server. Claims also show up on <strong>BlueMap</strong> and <strong>JourneyMap</strong> (where you can claim straight from the map), and <strong>LuckPerms</strong> can set limits per player.</p>

<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/demo.gif" alt="Animated illustration: claiming chunks, force-loading, allies claiming next door and dropping a waypoint" /><br /><em>Illustration: claiming, force-loading and waypoints at a glance.</em></p>

<hr />

<h2>Features</h2>

<h3>Teams and parties</h3>
<p><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-teams.png" alt="Teams and parties" /></p>
<p>Every player has a personal team; a party shares claims, chat and allies.</p>
<ul>
<li>Owner, officer and member ranks, invitations and allies ("friends")</li>
<li>Team chat with history</li>
<li>Optional shared lives and team stages</li>
<li>Server teams that operators can create for spawn, a market and more</li>
</ul>

<h3>Claims and protection</h3>
<p><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-claims.png" alt="Claims and protection" /></p>
<p>Claim chunks from the map or with commands, and force-load your farms, optionally even while everyone is offline.</p>
<ul>
<li>Each team decides who may edit blocks, use doors and chests, interact with entities or fight</li>
<li>Explosion, mob-griefing, fire, fluid and piston protection</li>
<li>Per-dimension rules and automatic expiry of abandoned claims</li>
</ul>

<h3>Trust</h3>
<p><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-trust.png" alt="Trust levels and trusted players" /></p>
<p>Let single players into your claims <em>without</em> making them allies, on four levels: <strong>Access</strong>, <strong>Container</strong>, <strong>Build</strong> and <strong>Permission</strong>. Manage it with <code>/trust</code> and friends, or on the web panel's Trust page.</p>

<h3>World map and minimap</h3>
<p><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-maps.png" alt="World map and minimap" /></p>
<p>A full-screen map and a configurable minimap, drawn as you explore, showing claims, team members, other players and mobs. Allies can share explored map regions with each other.</p>

<h3>Waypoints</h3>
<p><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-waypoints.png" alt="Waypoints" /></p>
<p>Place waypoints from the map, a keybind or a command. They show up as beacons in the world and on both maps, and you can share them with your party, chosen players or the whole server. Death points are added for you.</p>

<h3>Web control panel</h3>
<p><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-web.png" alt="Web control panel" /></p>
<p>Built into the server: manage your team, allies and trust, chat with your team, and claim chunks on a terrain map from a phone or PC. Operators get an admin area.</p>

<h3>BlueMap and JourneyMap</h3>
<p><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-integrations.png" alt="BlueMap and JourneyMap" /></p>
<p>Claims appear as team-coloured areas on BlueMap's 3D web map and as team regions on JourneyMap's full-screen map and minimap. Both integrations are optional.</p>

<h3>Claim Mode for JourneyMap</h3>
<p><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-journeymap.png" alt="Illustration: Claim Mode on JourneyMap's full-screen map" /></p>
<p>A toolbar button on JourneyMap's full-screen map: <strong>drag to claim</strong>, <strong>right-drag to release</strong>, <strong>hold Shift to force-load</strong>.</p>

<p><strong>Also included:</strong> sidebar buttons in the inventory screen (My Team, Party Lives, World Map, Manage Claims, settings) that you can rearrange, an in-game editor for every config file, Game Stages support, and JEI / REI / EMI compatibility (their item lists stay clear of the sidebar).</p>

<hr />

<h2>In game</h2>
<p><em>These pictures are illustrations (drawn mock-ups), not screenshots. They show the idea of each screen; the in-game look differs in detail.</em></p>

<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/ingame-minimap.png" alt="Illustration of the minimap" /><br /><em>Minimap with claims, waypoints and the info lines below it.</em></p>
<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/ingame-worldmap.png" alt="Illustration of the world map" /><br /><em>Full-screen world map with claims, players and waypoints.</em></p>
<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/ingame-claims.png" alt="Illustration of the claim manager" /><br /><em>Claim manager: drag over chunks to claim them.</em></p>
<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/ingame-team.png" alt="Illustration of the team screen" /><br /><em>The My Team screen with members, ranks and allies.</em></p>

<hr />

<h2>Installation</h2>
<ol>
<li>Install <a href="https://neoforged.net/">NeoForge</a> for Minecraft <strong>1.21.1</strong> (21.1.90 or newer).</li>
<li>Put the <code>penguteams-&lt;version&gt;.jar</code> into the <code>mods</code> folder of the <strong>server and every client</strong>. The mod has its own network messages and screens, so both sides need it.</li>
<li><em>Optional:</em> LuckPerms, BlueMap, JourneyMap, JEI / REI / EMI and Game Stages are picked up automatically when installed. None of them is required.</li>
</ol>

<h2>Getting started</h2>
<table>
<thead><tr><th>Action</th><th>How</th></tr></thead>
<tbody>
<tr><td>Open your team screen</td><td>The <em>Open My Team</em> key (unbound by default) or the My Team sidebar button; <code>/penguteams team info</code> prints the same in chat</td></tr>
<tr><td>Create a party</td><td>Team screen, web panel, or <code>/penguteams team party create &lt;name&gt;</code></td></tr>
<tr><td>Invite a friend</td><td><code>/penguteams team party invite &lt;player&gt;</code>; they accept in chat, on the team screen or in the web panel</td></tr>
<tr><td>Open the world map</td><td>Press <strong>M</strong></td></tr>
<tr><td>Claim chunks</td><td>Press <strong>C</strong> on the map to open the claim manager, then drag with the left mouse button. Right-drag releases; hold Shift to force-load</td></tr>
<tr><td>Claim the chunk you stand in</td><td><code>/claim</code> (release it with <code>/abandonclaim</code>)</td></tr>
<tr><td>Let a friend build in your claims</td><td><code>/trust &lt;player&gt;</code> while standing in one of your claims</td></tr>
<tr><td>Open the web panel</td><td><code>/penguteams web</code> and click the link</td></tr>
</tbody>
</table>
<p>All keys are under <em>Controls &rarr; Pengu's Teams: Map &amp; Claims</em> (world map, claim manager, waypoint list, place waypoint here, show/hide minimap, minimap zoom) and <em>Pengu's Teams: Teams</em> (Open My Team).</p>

<hr />

<h2>Commands</h2>
<p>Everything is registered under <code>/penguteams</code>; the claim and trust commands also have short forms such as <code>/trust</code> and <code>/claim</code>. <em>Op</em> means permission level 2.</p>
<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/commands.png" alt="Command reference card" /></p>

<table>
<thead><tr><th>Command</th><th>What it does</th></tr></thead>
<tbody>
<tr><td><code>/penguteams team ...</code></td><td>Team info and lists, team chat, create/join/leave parties, invites, kicks, allies, party settings, ownership transfer. Operators can also manage server teams, force-add/remove/disband parties and manage team stages</td></tr>
<tr><td><code>/claim</code> / <code>/abandonclaim</code></td><td>Claim or release the chunk you stand in, or every chunk within a radius (0&ndash;512 blocks)</td></tr>
<tr><td><code>/penguteams claims load</code> / <code>unload</code></td><td>Force-load or stop force-loading your team's claimed chunks</td></tr>
<tr><td><code>/claimslist</code></td><td>Your claims and force-loads per dimension against your limits</td></tr>
<tr><td><code>/abandonallclaims</code></td><td>Asks for confirmation, then releases all of your team's claims</td></tr>
<tr><td><code>/trust</code>, <code>/containertrust</code>, <code>/accesstrust</code>, <code>/permissiontrust</code>, <code>/untrust</code>, <code>/trustlist</code></td><td>Manage who may use your claims</td></tr>
<tr><td><code>/penguteams claims admin ...</code></td><td>Operator tools: bypass protection, per-player bonus claims and force-loads, claim/unclaim as another team, view loaded chunks, and server-wide cleanup</td></tr>
<tr><td><code>/penguteams web</code> / <code>web logout</code></td><td>Get a one-time login link for the web panel, or end all your web sessions</td></tr>
</tbody>
</table>
<p>Short forms are on by default; set <code>short_commands: false</code> in <code>penguteams-claims.snbt</code> to keep only the <code>/penguteams claims ...</code> forms. A short form whose name another mod already registers is left to that mod.</p>

<hr />

<h2>Trust levels</h2>
<p>Trust covers every claim of the team in every dimension and only ever adds rights on top of the team's own settings. Each level includes the ones before it.</p>
<table>
<thead><tr><th>Level</th><th>Command</th><th>Allows</th></tr></thead>
<tbody>
<tr><td><strong>Access</strong></td><td><code>/accesstrust &lt;player&gt;</code></td><td>Doors, trapdoors, gates, buttons, levers, pressure plates, beds and other blocks without an inventory</td></tr>
<tr><td><strong>Container</strong></td><td><code>/containertrust &lt;player&gt;</code></td><td>Also chests, furnaces and other blocks with an inventory or menu; right-clicking animals, villagers, item frames and armor stands</td></tr>
<tr><td><strong>Build</strong></td><td><code>/trust &lt;player&gt;</code></td><td>Also breaking and placing blocks, editing signs, buckets, and hitting non-living entities such as item frames, paintings, armor stands and boats</td></tr>
<tr><td><strong>Permission</strong></td><td><code>/permissiontrust &lt;player&gt;</code></td><td>Also managing the team's trust list, giving at most Build trust</td></tr>
</tbody>
</table>
<ul>
<li>The trust commands act on the team that owns the chunk you stand in, or on your own team when you stand outside claims.</li>
<li>The team owner, its officers, players with Permission trust and ops may change trust. Only the owner, officers and ops can give or take away Permission trust.</li>
<li>Team members never need trust. Fake players (machines) never inherit trust; they follow the team's fake-player settings.</li>
</ul>

<hr />

<h2>Permissions and LuckPerms</h2>
<p>Without a permission mod, limits come from the server config and op levels decide admin rights. With <strong>LuckPerms</strong> installed, these nodes are read per player:</p>
<table>
<thead><tr><th>Node</th><th>Type</th><th>Meaning</th></tr></thead>
<tbody>
<tr><td><code>penguteams.claims.max_claimed</code></td><td>meta (number)</td><td>Chunks the player may claim</td></tr>
<tr><td><code>penguteams.claims.max_force_loaded</code></td><td>meta (number)</td><td>Chunks the player may force-load</td></tr>
<tr><td><code>penguteams.claims.chunk_load_offline</code></td><td>permission</td><td>The team's force-loads stay active while this member is offline (with <code>force_load_mode: default</code>)</td></tr>
<tr><td><code>penguteams.claims.no_wilderness</code></td><td>permission</td><td><code>true</code>: may only build inside claims; <code>false</code>: exempt from <code>no_wilderness</code></td></tr>
<tr><td><code>penguteams.web.admin</code></td><td>permission</td><td>Admin rights in the web panel</td></tr>
</tbody>
</table>
<p>Example:</p>
<pre>/lp group vip meta set penguteams.claims.max_claimed 1000
/lp group vip meta set penguteams.claims.max_force_loaded 50
/lp group vip permission set penguteams.claims.chunk_load_offline true</pre>
<p>A party combines its members' limits according to <code>claiming.party_limit_mode</code> (<code>largest</code>, <code>sum</code>, <code>owner</code> or <code>average</code>), capped by <code>hard_team_claim_limit</code> / <code>hard_team_force_limit</code>. Creating parties, inviting and adding allies also check the command nodes <code>penguteams.team.party.create</code>, <code>penguteams.team.party.invite</code> and <code>penguteams.team.party.allies.add</code>.</p>

<hr />

<h2>Configuration</h2>
<p>Server configs live per world in <code>&lt;world&gt;/serverconfig/</code>; a copy in <code>config/</code> is the default for new worlds and is what a modpack ships. Operators can edit the claims config in game (the server settings button on the map, or <strong>Ctrl + S</strong>), and every file can also be edited by hand while the server is stopped.</p>
<table>
<thead><tr><th>File</th><th>Side</th><th>Contents</th></tr></thead>
<tbody>
<tr><td><code>penguteams-teams.snbt</code></td><td>server, per world</td><td>Party size and shared lives</td></tr>
<tr><td><code>penguteams-claims.snbt</code></td><td>server, per world</td><td>Claim and force-load limits, protection, trust short commands, defaults for new teams</td></tr>
<tr><td><code>penguteams-web.snbt</code></td><td>server, per world</td><td>Web panel address, sessions, permissions</td></tr>
<tr><td><code>penguteams-bluemap.snbt</code></td><td>server, per world</td><td>BlueMap markers</td></tr>
<tr><td><code>config/penguteams-client.snbt</code></td><td>client</td><td>Sidebar</td></tr>
<tr><td><code>config/penguteams-map-client.snbt</code></td><td>client</td><td>Map, minimap and waypoints</td></tr>
<tr><td><code>config/penguteams-migration.snbt</code></td><td>both</td><td>Automatic data import</td></tr>
</tbody>
</table>

<p><strong>Highlights from the claims config:</strong></p>
<ul>
<li><code>pvp_mode</code>: <code>always</code>, <code>never</code> or <code>per_team</code></li>
<li><code>ally_mode</code>: use ally lists, treat everyone as allied, or nobody</li>
<li><code>no_wilderness</code>: blocks can only be edited or used inside claims (per-dimension option available)</li>
<li><code>claiming.max_claimed_chunks</code> (default 500) and <code>force_loading.max_force_loaded_chunks</code> (default 25)</li>
<li><code>force_loading.force_load_mode</code>: <code>never</code>, <code>always</code> or <code>default</code></li>
<li><code>claiming.max_idle_days_before_unclaim</code> and <code>force_loading.max_idle_days_before_unforce</code> to clean up abandoned bases</li>
<li><code>claim_dimension_blacklist</code> / <code>claim_dimension_whitelist</code> (a whole mod can be matched with <code>"somemod:*"</code>)</li>
<li><code>piston_protection</code>, <code>flowing_fluid_protection</code>, <code>fire_spread_protection</code>, <code>protect_unknown_explosions</code></li>
<li><code>force_disable_minimap</code> and <code>require_game_stage</code> to control the map</li>
</ul>
<p>Copy either client file to <code>local/</code> to keep personal settings across modpack updates. Each team's own settings (who may edit blocks, use blocks, interact with or hit entities, see your claims or your location; explosions; mob griefing; PvP; fake players) are changed in the team screen, on the web panel, or with <code>/penguteams team party settings</code>.</p>

<hr />

<h2>Web panel</h2>
<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-dashboard.png" alt="Web panel dashboard (screenshot)" /><br /><em>Screenshot: the dashboard.</em></p>
<ol>
<li>Start the server. The panel listens on <code>0.0.0.0:8095</code> by default; set <code>bind_address</code>, <code>port</code> and <code>public_url</code> in <code>penguteams-web.snbt</code> when the server sits behind a proxy or a domain name.</li>
<li>In game, run <code>/penguteams web</code> and click the link. Each link works once and expires after a few minutes; the session lasts 24 hours by default. The link is only sent to you and never logged.</li>
<li>Operators also see the <strong>Admin</strong> page.</li>
</ol>

<table>
<thead><tr><th>Page</th><th>What it does</th></tr></thead>
<tbody>
<tr><td>Dashboard</td><td>Your team, limits, invitations, quick actions</td></tr>
<tr><td>My team</td><td>Members and ranks, invitations, team settings, leave or disband</td></tr>
<tr><td>Friends</td><td>The team's allies</td></tr>
<tr><td>Team chat</td><td>The same chat as in game</td></tr>
<tr><td>Claims map</td><td>Claim, release, force-load and unload by dragging over server-rendered terrain, plus a claims summary per dimension</td></tr>
<tr><td>Trust</td><td>Add players with a level, change levels, remove one or all</td></tr>
<tr><td>Live map</td><td>BlueMap, when it is installed</td></tr>
<tr><td>Players</td><td>Everyone the server knows, with team and online status</td></tr>
<tr><td>Admin</td><td>All teams, server teams, per-player bonus limits, read-only configs</td></tr>
</tbody>
</table>
<p>Changes made in game show up live. The panel has light and dark themes, works on phones and loads nothing from the internet, so it also works on LAN servers.</p>

<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-claims-drag.gif" alt="Claiming chunks by dragging on the web claim map (screen recording)" /><br /><em>Screen recording: claiming chunks by dragging on the claims map.</em></p>

<p style="text-align: center;">
<img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-team.png" alt="My team" width="32%" />
<img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-chat.png" alt="Team chat" width="32%" />
<img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-claims.png" alt="Claims map" width="32%" />
<br />
<img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-trust.png" alt="Trust" width="32%" />
<img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-friends.png" alt="Friends" width="32%" />
<img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-admin.png" alt="Admin" width="32%" />
<br />
<img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-light.png" alt="Light theme" width="48%" />
<img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/web-phone.png" alt="The panel on a phone" width="20%" />
<br /><em>My team &bull; Team chat &bull; Claims map &bull; Trust &bull; Friends &bull; Admin &bull; Light theme &bull; Phone</em>
</p>

<p><strong>Security:</strong> put the panel behind HTTPS (a reverse proxy) if it is reachable from the internet, and set <code>public_url</code> to the HTTPS address. Every change goes through the same checks as the in-game commands. Set <code>allow_non_op_claim_editing: false</code> to make the claims map view-only for players.</p>

<hr />

<h2>BlueMap and JourneyMap</h2>
<p><strong>BlueMap (server side).</strong> Every team's claims are drawn as team-coloured areas with outlines, merged into regions and labelled with the team name, on a 3D marker set (shown) and a flat one (hidden by default). Markers follow claim changes right away. The web panel adds a <strong>Live map</strong> page and an <em>Open in BlueMap</em> button on the claims map.</p>
<p><strong>JourneyMap (client side).</strong> Claims you are allowed to see are drawn as team-coloured regions on JourneyMap's full-screen map and minimap, with force-loaded chunks in a darker shade and the team name on hover. Pengu's Teams' own minimap starts switched off when JourneyMap is installed.</p>
<p style="text-align: center;"><img src="https://raw.githubusercontent.com/navin-hariharan/penguteams/main/docs/images/feature-journeymap.png" alt="Illustration: Claim Mode on JourneyMap's full-screen map" /><br /><em>Illustration: Claim Mode on JourneyMap's full-screen map.</em></p>
<ul>
<li><strong>Claim Mode:</strong> turn it on with the button on the full-screen toolbar. Left click or drag claims, right click or drag releases, and holding Shift when you press the button force-loads or stops force-loading instead. Your drag is previewed (green claim, red release, orange force-load, grey stop) and sent when you let go; one drag covers up to 1024 chunks.</li>
<li><strong>Right-click menu:</strong> with Claim Mode off, right-click the map and open <strong>Pengu's Teams</strong> to claim, release, force-load or stop force-loading the chunk under the cursor, or to open the claim manager.</li>
</ul>

<hr />

<h2>Migrating from FTB mods</h2>
<p>Coming from FTB Teams, FTB Chunks and FTB Library? Pengu's Teams imports <strong>teams, parties, claims, force-loads, team settings, server configs, the client map and waypoints</strong> automatically the first time a world starts with it. After a migration without errors the FTB files are packed into backup zips and removed; if anything fails, or an FTB mod is still installed, they are kept. A summary is written to <code>&lt;world&gt;/penguteams/migrated_from_ftb.txt</code>. See the <a href="https://github.com/navin-hariharan/penguteams/blob/main/docs/MIGRATION.md">migration guide</a> for the file mapping and what you have to update yourself (permission nodes, data pack tags, commands in scripts).</p>

<hr />

<h2>For modpack makers and developers</h2>
<ul>
<li>Modpack-friendly: ship defaults in <code>config/</code>, and let players keep personal client settings in <code>local/</code>.</li>
<li>Addon authors: <a href="https://github.com/navin-hariharan/penguteams/blob/main/docs/CORE_API.md">Core API</a>, <a href="https://github.com/navin-hariharan/penguteams/blob/main/docs/TEAMS_API.md">Teams API</a>, <a href="https://github.com/navin-hariharan/penguteams/blob/main/docs/CLAIMS_API.md">Claims API</a> and the <a href="https://github.com/navin-hariharan/penguteams/blob/main/docs/WEB_API.md">Web API</a>.</li>
<li>Architecture notes and the full <a href="https://github.com/navin-hariharan/penguteams/blob/main/CHANGELOG.md">changelog</a> are on GitHub.</li>
</ul>

<h2>Links</h2>
<ul>
<li><a href="https://github.com/navin-hariharan/penguteams">Source code on GitHub</a></li>
<li><a href="https://github.com/navin-hariharan/penguteams/issues">Report a bug or request a feature</a></li>
<li><a href="https://github.com/navin-hariharan/penguteams/blob/main/CHANGELOG.md">Changelog</a></li>
</ul>

<h2>License</h2>
<p>Pengu's Teams is licensed under <strong><a href="https://github.com/navin-hariharan/penguteams/blob/main/LICENSE.md">Creative Commons Attribution-NonCommercial 4.0 International (CC BY-NC 4.0)</a></strong>. You may share and adapt it, <strong>including in modpacks</strong>, with credit and not for commercial purposes. The logo, artwork and textures were made for this project and fall under the same license.</p>
