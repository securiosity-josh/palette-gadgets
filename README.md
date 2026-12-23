# Builders Tools

Powered building tools for Minecraft 1.21.1 on NeoForge. Works with NeoForge 21.1.228 or newer.

<img src="docs/images/gradient_wall.jpg" alt="A castle wall with moss climbing up from the ground, made with the Gradient Tool">

| Item | What it does | Recipe |
| --- | --- | --- |
| Texturiser | Swaps existing blocks for others | 4 quartz blocks, 3 emeralds, 2 lapis blocks |
| Building Tool | Places blocks in different shapes | 4 quartz, 4 lapis, 1 emerald |
| Ring Tool | Builds or swaps rings, discs and cylinders | 4 quartz blocks, 4 lapis, 1 emerald |
| Gradient Tool | Fills or swaps a box with one palette fading into another | 4 emeralds, 3 quartz blocks, 2 lapis |
| Coal Generator | Burns coal to charge the tools | 4 iron, 2 copper, 2 redstone, 1 furnace |

## The tools

- **Right-click** to use a tool, up to 32 blocks away. The blocks it will change are outlined.
- **Alt + V** opens the settings menu. You can change the key under Options > Controls.
- **Sneak + right-click** a block to pick it. The tool then uses only that block, from anywhere in your inventory.
- With **Random** on, which is how a new tool starts, it mixes the blocks in your hotbar instead. Bigger stacks are used
  more often: with 48 stone and 16 andesite, about 75% will be stone. Every block item in the hotbar counts, including
  torches and shulker boxes, so move those out first.
- Each block costs FE: 100 to exchange, 50 to place. A full tool holds 200,000. Creative mode uses no power or blocks.
- On the [Ring Tool](#ring-tool) and [Gradient Tool](#gradient-tool), sneak + right-click sets their points instead.
- Changes ripple outward from where you click: up to a second when swapping, and up to five seconds when
  building (two for a 5x5). `buildTicksPerWidth` in the config file sets the building speed. Putting the tool away stops it.
- **Alt + Z** undoes your last click with any of the tools. See below.

<img src="docs/images/texturiser.jpg" alt="A plain stone wall next to the same wall mixed with andesite, cobblestone, gravel and moss">

*Before and after one click with the Texturiser.*

### Settings

<p>
<img src="docs/images/texturiser_menu.jpg" alt="The settings menu of the Texturiser, with a wheel showing the mix of blocks" width="49%">
<img src="docs/images/building_menu.jpg" alt="The settings menu of the Building Tool, with a wheel to choose the mode" width="49%">
</p>

In the menu, left-click an option to go to the previous choice and right-click for the next. On the Building Tool, click a
slice of the wheel to pick that mode, or left-click and right-click its middle to step through them. On the Texturiser
the wheel shows your mix of blocks, and on the Ring Tool it shows the ring from above. On the Gradient Tool it shows an example of the fade. Options that do nothing right now are greyed out.

| Setting | What it does |
| --- | --- |
| Mode | The shape to build, listed below. Building Tool only |
| Area or length | A slider from 1x1 to 16x16, flat on the side you click. Even sizes have no middle block, so they reach one block further east, up and south |
| Fuzzy | On: swaps every type of block. Off: only the type you click. Texturiser and Surface mode |
| Connected | On: spreads through touching blocks, so it won't jump across others. Off: swaps matches anywhere in the area. Texturiser and Surface mode |
| Random | On: mixes the blocks in your hotbar. Off: uses only the block you picked. Picking a block turns it off |
| Clumping | Off: every block is picked separately. Low, medium, high: gathers the mix into bigger and bigger patches, in the same proportions. **Sneak + scroll** changes it too. Only used while Random is on |
| Fluids | On: aims at the surface of water and lava, so you can build on or swap it. Off: aims through it |
| Pattern | Follows hotbar: the odds shift as stacks run down. Locked: keeps the current mix for the whole build. Only used while Random is on |

While the pattern is locked, empty hotbar slots are refilled from the rest of your inventory. If you run out of a block
completely, the tool stops and tells you which.

Clumping goes by world position, so separate clicks join up, and all the tools make the same patches. The patches also depend
on the mix, though. In survival, with the pattern following the hotbar, the odds shift as you use up blocks, so lock the
pattern for a big build. High makes patches about 16 blocks wide, so one click may be mostly one block.

### Building modes

<img src="docs/images/building.jpg" alt="A column, a wall, stairs, a flat area and a grid">

*From left to right: Column, Wall, Stairs, Area and Grid.*

| Mode | From the top or bottom of a block | From a side |
| --- | --- | --- |
| Area | A flat square | A flat square |
| Build to Me | Up or down to your height | A line to you |
| Column | Up or down | Centred on the block |
| Row | Ahead of you | Straight out |
| Wall | Stands up or hangs down, across your view | Flat on the side |
| Floor | A flat square | A level square, straight out |
| Stairs | Climbs or drops away from you | Comes out towards your height |
| Surface | Covers blocks of the type you click | The same |
| Grid | Every other block in a square | The same |

### Ring Tool

<p>
<img src="docs/images/ring_preview.jpg" alt="The green outline of a ring, with the number of blocks it needs" width="53%">
<img src="docs/images/ring.jpg" alt="A round stone building with a path around it, made of several rings" width="40%">
</p>

1. **Sneak + right-click** a block to set the centre. Particles mark it, and the tooltip shows its position.
2. Choose the size with **Alt + V**. The outline and the number of blocks update as you go.
3. **Right-click** anywhere, even at the sky, to build. The ring starts at the height of the centre block. On flat ground,
   that means a centre in the ground gives a ring in the ground, so use a block on top of it, or Exchange.

| Setting | What it does |
| --- | --- |
| Action | Place: fills in where there is room. Exchange: swaps the blocks already there, and Fuzzy and Connected work as on the Texturiser |
| Diameter | 3 to 65, odd numbers only, so there is always one centre block |
| Thickness | From 1 up to a solid disc |
| Height | 1 to 32 layers, going up |

- **Sneak + middle-click** picks a block, since sneak + right-click is taken.
- Outside creative mode it only starts if you have enough blocks and power for the whole ring. With a locked pattern, that
  means enough of each block. Unlocked, it only counts your hotbar, as that is what it mixes.
- One click changes at most 10,000 blocks, and 32 per tick, so big rings don't slow down a server. `shapeMaxBlocks` and
  `shapeBlocksPerTick` in the config file change this, for the Gradient Tool too. Putting the tool away stops it; click again to do the rest.
- You have to be within 32 blocks of the ring's edge.

Rings match the "thick" style of pixel circle generators. Even when 1 thick, a ring never has blocks that only touch at their corners, so
there are no gaps.

### Gradient Tool

<img src="docs/images/gradient_directions.jpg" alt="Three walls fading from dark to light: from the centre, from the bottom and from one side">

*Dark to light in each direction: Radial, Vertical and Linear.*

1. Put the first mix of blocks in your hotbar, press **Alt + V**, type a name and click **Save**. It becomes palette A.
2. Do the same with the second mix, under another name. It becomes palette B.
3. **Sneak + right-click** two blocks to set opposite corners of the area. A third click starts a new area.
4. **Right-click** to build. Fuzzy starts on for this tool, so every type of block in the area is swapped, and you can change the
   settings and click again. With Fuzzy off, only the type you click is swapped.

The list on the left of the screen shows every block it takes, in red if you don't have enough. It is exact, because
the block at each position is always the same for the same settings. The blocks can be anywhere in your inventory. Outside creative mode it
only starts if you have everything. Blocks that are already right are skipped.

| Setting | What it does |
| --- | --- |
| Action | Exchange: swaps the blocks already there. Place: fills in where there is room |
| Points | What sneak + right-click sets: the area's corners, or the start and end of the fade (the centre if radial) |
| Direction | Linear: from the start (green) to the end (red), at any angle. Vertical: straight up, so every layer has its own mix. Radial: outwards from the centre (white) |
| Blend | Dithered: every block is picked separately. Clumped: the fade happens in patches |
| Blend width | How much of the way is a fade. The rest is solid A and solid B. At 0% there is a hard edge in the middle |

- If you don't set a direction, linear goes from corner 1 to corner 2, vertical from the bottom of the area to the top, and
  radial starts in the middle. For vertical, the start and end only set the heights. Click the top one first to turn it upside down.
- The start and end don't have to be inside the area. A new area forgets the old direction.
- The area can be up to 64,000 blocks, including air. As on the Ring Tool, one click changes at most 10,000 of them, and
  you have to be within 32 blocks of its edge.
- In small areas, clumping can give noticeably more of one palette, as only a few patches fit.

#### Saved palettes

<img src="docs/images/gradient_menu.jpg" alt="The settings menu of the Gradient Tool, with an example of the fade and buttons for the palettes" width="60%">

A palette remembers the blocks in your hotbar and their amounts. Saving with a name that is taken replaces that palette, and **X** deletes the one whose
name is in the box. A tool holds up to 16. They are stored on the tool, so another tool doesn't have them.

### Undo

Undo works on your last 20 clicks, newest first, and is also in the settings menu. It is forgotten when you leave the
world.

- In survival it is an exact reverse: you get your blocks back and hand over what the old ones dropped. If you no longer
  have those drops, it tells you what it needs, and you can try again once you do.
- Power is not refunded.
- Blocks that have changed since, chests and other blocks that store something, and protected blocks are left alone.

### What exchanging leaves alone

- Unbreakable blocks, blocks that store something (such as chests and machines), doors, plants and torches.
- Blocks you couldn't see from the clicked side because a solid block covers them.

In survival you get normal mining drops, so stone gives cobblestone and glass gives nothing. They go into your main
inventory, not your hotbar, so they don't become part of your palette. If it is full, they drop on the ground. Stairs,
logs and slabs keep their direction when swapped for the same kind of block.

## Coal Generator

Burns coal, charcoal and coal blocks to make 80 FE per tick, so one coal gives 128,000 FE. Put a tool in the right-hand
slot to charge it. It also powers any machine or cable touching it, and hoppers and pipes can add fuel. It pauses when
full, so no fuel is wasted.

It can't be crafted, and is hidden from the creative tab, when a mod with its own generators is installed, such as Powah,
Ender IO or Just Dire Things. Generators you already have keep working. To change this, set `coalGenerator` to `ALWAYS` or
`NEVER`, or edit the list of mods, in `config/builderstools-common.toml`, then restart the game.

The tools can be charged by other mods' chargers too. Modpacks can add fuels with the `builderstools:generator_fuel` item
tag, and change costs, capacity, range, animation speed and generator output in `config/builderstools-server.toml`. A copy in a world's
`serverconfig` folder overrides it for that world.

## Development

Needs Java 21. In IntelliJ, open this folder as a Gradle project. On macOS or Linux, use `./gradlew`.

| Command | What it does |
| --- | --- |
| `.\gradlew.bat runClient` | Starts Minecraft with the mod, and JEI for looking up recipes |
| `.\gradlew.bat build` | Runs the unit tests and builds the jar into `build/libs` |
| `.\gradlew.bat runGameTestServer` | Runs the in-world tests on a real server, without a window |

Versions are set in `gradle.properties`. `neo_version` is what the mod is built against, and `neo_version_min` is the
oldest version players can use. Before raising `neo_version`, check that the tests still pass on `neo_version_min`.
For that, set `neo_version` to it and leave `jei_version` empty, because JEI needs a newer NeoForge.

### Code layout

| Package | Purpose |
| --- | --- |
| `item` | The tools. `PaletteToolItem` holds what they share; extend it to add another, or `AnchoredToolItem` if its shape is set with clicks. `ToolAction` does the placing and exchanging |
| `palette` | Choosing blocks: the picked block, weighted and clumped picking, locked patterns, saved palettes, blending two palettes, reading and refilling the hotbar |
| `area` | Choosing positions: building modes, shapes, rings and gradients |
| `placement` | Placing or exchanging a block so that claim mods, refunds and block rules work |
| `energy` | The FE stored in a tool |
| `undo` | Remembering and reversing changes |
| `generator` | The Coal Generator |
| `registry` | Registering everything with NeoForge |
| `network` | Messages between the client and the server |
| `client` | Client-only code: key bindings, menus and outlines |

## Roadmap

1. **Exchanging.** Done, as the Texturiser.
2. **Clumping option.** Done. `ClumpedPicker` explains how it keeps the proportions right.
3. **Ring tool.** Done. `RingShape` has the circle maths.
4. **Shell Tool.** To do. Domes, spheres and bowls. Details [below](#to-do-shell-tool).
5. **Gradient Tool.** Done. `Gradient` has the ramp, and `BlendedPicker` chooses the blocks. Saving palettes works on
   every tool in `PaletteToolItem`, so another tool only needs buttons for it.
6. **Polar array.** Copy a region and repeat it N times around a centre. Quarter turns are exact; other angles need
   rounding to the grid, with checks for gaps and overlaps. Blocks that face a direction must be rotated too.
7. **Ghost-block preview and undo for all tools.** Outlines and undo are done. Showing the actual blocks needs the
   server and client to agree on the random picks. With clumping they already do; without it, a shared seed could work.

New tools that extend `PaletteToolItem` get undo automatically.

### To do: Shell Tool

The same approach as the Ring Tool: the same controls, settings style, palette and clumping, inventory handling, and Place
and Exchange as the other tools, reusing the existing classes. The centre is set and shown as on the Ring Tool.

- **Shapes:** top dome, full sphere, bottom bowl.
- **Diameter:** odd numbers only, as on the Ring Tool.
- **Height:** independent of the diameter, for shallow domes such as 83 wide but only 12 tall.
- **Thickness:** from 1 up to solid. Build the shell at that thickness directly. Never build a solid shape and hollow it out.
- **Watertight at 1 thick:** no gaps where blocks only touch at their corners or edges. This includes shallow domes, where
  the curve is nearly flat near the top and steep near the base.
- **Base:** exactly matches a Ring Tool circle of the same diameter, so a dome sits perfectly on a ring.
- **Building:** the same block count check, and spread over ticks, as on the Ring Tool.
- **Tests:** watertightness on shallow and tall domes, symmetry, and the base circle matching the Ring Tool.

To settle first: the Ring Tool stops at a diameter of 65, so an 83 wide dome needs a higher limit, on both tools if they are
to match.
