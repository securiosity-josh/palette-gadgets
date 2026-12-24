<img src="docs/images/logo.png" alt="The Palette Gadgets logo: a paintbrush in front of a brick wall that fades into moss" width="160">

# Palette Gadgets

Powered gadgets for texturing builds, for Minecraft 1.21.1 on NeoForge. Works with NeoForge 21.1.228 or newer.

<img src="docs/images/gradient_wall.jpg" alt="A castle wall with moss climbing up from the ground, made with the Gradient Gadget">

| | Item | What it does | Recipe |
| --- | --- | --- | --- |
| <img src="docs/images/texturiser.png" alt="" width="32"> | Texturiser Gadget | Swaps existing blocks for others | 4 quartz blocks, 3 emeralds, 2 lapis blocks |
| <img src="docs/images/ring_gadget.png" alt="" width="32"> | Ring Gadget | Builds or swaps rings, discs and cylinders | 4 quartz blocks, 4 lapis, 1 emerald |
| <img src="docs/images/gradient_gadget.png" alt="" width="32"> | Gradient Gadget | Fills or swaps a box with one palette fading into another | 4 emeralds, 3 quartz blocks, 2 lapis |
| <img src="docs/images/polar_array_gadget.png" alt="" width="32"> | Polar Array Gadget | Copies part of a build and repeats it in a circle | 4 emeralds, 4 lapis, 1 quartz block |
| | Coal Generator | Burns coal to charge the gadgets | 4 iron, 2 copper, 2 redstone, 1 furnace |

## The gadgets

- **Right-click** to use a gadget, up to 32 blocks away. The blocks it will change are outlined.
- **Alt + V** opens the settings menu. You can change the key under Options > Controls.
- **Sneak + right-click** a block to pick it. The gadget then uses only that block, from anywhere in your inventory.
- With **Random** on, which is how a new gadget starts, it mixes the blocks in your hotbar instead. Bigger stacks are used
  more often: with 48 stone and 16 andesite, about 75% will be stone. Every block item in the hotbar counts, including
  torches and shulker boxes, so move those out first.
- Each block costs FE: 100 to exchange, 50 to place. A full gadget holds 200,000. Creative mode uses no power or blocks.
- On the [Ring Gadget](#ring-gadget), [Gradient Gadget](#gradient-gadget) and [Polar Array Gadget](#polar-array-gadget), sneak + right-click sets their points instead.
- Changes ripple outward from where you click: up to a second for the Texturiser, longer for
  big rings and gradients. `buildTicksPerWidth` in the config file sets the speed of placing. Putting the gadget away stops it.
- **Alt + Z** undoes your last click with any of the gadgets. See below.

<img src="docs/images/texturiser.jpg" alt="A plain stone wall next to the same wall mixed with andesite, cobblestone, gravel and moss">

*Before and after one click with the Texturiser.*

### Settings

<img src="docs/images/texturiser_menu.jpg" alt="The settings menu of the Texturiser, with a wheel showing the mix of blocks" width="60%">

In the menu, left-click an option to go to the previous choice and right-click for the next. On the Texturiser
the wheel shows your mix of blocks, on the Ring and Polar Array Gadgets the shape from above, and on the Gradient Gadget an example of the fade. Options that do nothing right now are greyed out.

| Setting | What it does |
| --- | --- |
| Area | Texturiser only. A slider from 1x1 to 16x16, flat on the side you click. Even sizes have no middle block, so they reach one block further east, up and south |
| Fuzzy | On: swaps every type of block. Off: only the type you click |
| Connected | On: spreads through touching blocks, so it won't jump across others. Off: swaps matches anywhere in the area |
| Random | On: mixes the blocks in your hotbar. Off: uses only the block you picked. Picking a block turns it off |
| Clumping | Off: every block is picked separately. Low, medium, high: gathers the mix into bigger and bigger patches, in the same proportions. **Sneak + scroll** changes it too. Only used while Random is on |
| Fluids | On: aims at the surface of water and lava, so you can build on or swap it. Off: aims through it |
| Preview | On: shows see-through blocks where they will go. Off: only outlines. Your own choice, the same for every gadget |
| Pattern | Follows hotbar: the odds shift as stacks run down. Locked: keeps the current mix for the whole build. Only used while Random is on |

The hotbar only matters while you choose a mix. Once the pattern is locked, the blocks can be anywhere in your inventory, or in
storage you carry, like backpacks and pocket storage, so you can use the hotbar for other things. The gadget takes from
your main inventory first, then storage, then the hotbar. If you run out of a block completely, it stops and tells you which.
A picked block and the Gradient Gadget's palettes work the same way.

Clumping goes by world position, so separate clicks join up, and all the gadgets make the same patches. The patches also depend
on the mix, though. In survival, with the pattern following the hotbar, the odds shift as you use up blocks, so lock the
pattern for a big build. High makes patches about 16 blocks wide, so one click may be mostly one block.

### Ring Gadget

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
  `shapeBlocksPerTick` in the config file change this, for the Gradient and Polar Array Gadgets too. Putting the gadget away stops it; click again to do the rest.
- You have to be within 32 blocks of the ring's edge.

Rings match the "thick" style of pixel circle generators. Even when 1 thick, a ring never has blocks that only touch at their corners, so
there are no gaps.

### Gradient Gadget

<img src="docs/images/gradient_directions.jpg" alt="Three walls fading from dark to light: from the centre, from the bottom and from one side">

*Dark to light in each direction: Radial, Vertical and Linear.*

1. Put the first mix of blocks in your hotbar, press **Alt + V**, type a name and click **Save**. It becomes palette A.
2. Do the same with the second mix, under another name. It becomes palette B.
3. **Sneak + right-click** two blocks to set opposite corners of the area. A third click starts a new area.
4. **Right-click** to build. Fuzzy starts on for this gadget, so every type of block in the area is swapped, and you can change the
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
- The area can be up to 64,000 blocks, including air. As on the Ring Gadget, one click changes at most 10,000 of them, and
  you have to be within 32 blocks of its edge.
- In small areas, clumping can give noticeably more of one palette, as only a few patches fit.

#### Saved palettes

<img src="docs/images/gradient_menu.jpg" alt="The settings menu of the Gradient Gadget, with an example of the fade and buttons for the palettes" width="60%">

A palette remembers the blocks in your hotbar and their amounts. Saving with a name that is taken replaces that palette, and **X** deletes the one whose
name is in the box. A gadget holds up to 16. They are stored on the gadget, so another gadget doesn't have them.

### Polar Array Gadget

<img src="docs/images/polar_array.jpg" alt="A round tower with eight buttresses around it, seen from above" width="60%">

*One buttress built by hand, and the other seven with one click. The diagonal ones are approximate.*

1. **Sneak + right-click** two blocks to set opposite corners of the part to copy.
2. **Sneak + right-click** the centre to repeat it around. This copies the blocks, as they are at that moment. If you change the original
   later, set the centre again.
3. Choose the number of copies with **Alt + V**, and check the preview.
4. **Right-click** anywhere to build.

| Setting | What it does |
| --- | --- |
| Action | Place: fills in where there is room. Exchange: swaps the blocks already there, and Fuzzy and Connected work as on the Ring Gadget |
| Points | What sneak + right-click sets: the corners or the centre. It moves on to the centre by itself the first time |
| Count original | On: the original is one of the copies, so 8 copies builds 7 more. Off: builds all of them |
| Copies | 2 to 64, evenly spread over the circle |
| Start | Turns the first copy clockwise, in steps of 5 degrees. Only used when the original doesn't count |
| Radius snap | Pushes each copy in or out until it touches a round wall of this radius, without overlapping it. A Ring Gadget wall 25 wide has a radius of 12 |

**Which copies are exact?** Quarter turns are perfect copies. At any other angle the blocks have to be rounded to the grid, so those copies are
approximate, and the menu tells you how many there are. Gaps from the rounding are filled, so walls stay closed, and stairs and
other blocks with a direction face the nearest of the four sides. For example, with 8 copies the 4 diagonal ones are approximate. They can take a
few more or fewer blocks than the original. The preview shows exactly what you will get.

- It takes the same blocks as the original from your inventory or storage you carry, and only starts if you have them all. It doesn't use
  your hotbar's mix, so Random, Clumping and Pattern don't apply. To texture the copies, use the Texturiser on them afterwards.
- **Left out:** blocks that store something, such as chests, furnaces, signs, beds, banners and most machines. That way nothing in them can be
  copied. Also fluids, unbreakable blocks and blocks without an item. The chat lists what was left out.
- Crops start again as seedlings, and water inside blocks isn't copied. Double slabs, candles, snow layers and the like cost as many items
  as they contain.
- Torches, doors and plants are placed where they have support. Exchange only swaps full building blocks, so it skips those.
- Where copies overlap, the first one going clockwise wins, and the original is never changed if it counts.
- You can copy up to 4,096 blocks, within 64 blocks of the centre. One click changes at most 10,000, and you have to be within 32 blocks of the copies.

### Preview

Hold a gadget to see the blocks before you click. It shows the exact mix you will get, facing the right way, and stops where
your blocks or power run out. Every click after that gives a new mix. After an exchange the preview stays away for two
seconds, or until you look at another block, so you can see the result.

Fences, walls and panes only connect to blocks that are already there, except on the Polar Array Gadget. How solid the preview looks is `previewOpacity` in
`config/palettegadgets-client.toml`.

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

In survival you get normal mining drops, so stone gives cobblestone and glass gives nothing. Storage items you carry, like
backpacks and pocket storage, are topped up first if they already hold that block. The rest goes into your main
inventory, not your hotbar, so they don't become part of your palette. If it is full, they drop on the ground. Stairs,
logs and slabs keep their direction when swapped for the same kind of block.

### Other mods

Blocks from decoration mods work like any others. Tested with Chipped, Chisel, Rechiseled, XTones, Connected Glass and Macaw's
mods, and with most of the All the Mods 10 pack. Blocks that store data can't be swapped, which includes FramedBlocks.

## Coal Generator

Burns coal, charcoal and coal blocks to make 80 FE per tick, so one coal gives 128,000 FE. Put a gadget in the right-hand
slot to charge it. It also powers any machine or cable touching it, and hoppers and pipes can add fuel. It pauses when
full, so no fuel is wasted.

It can't be crafted, and is hidden from the creative tab, when a mod with its own generators is installed, such as Powah,
Ender IO or Just Dire Things. Generators you already have keep working. To change this, set `coalGenerator` to `ALWAYS` or
`NEVER`, or edit the list of mods, in `config/palettegadgets-common.toml`, then restart the game.

The gadgets can be charged by other mods' chargers too. Modpacks can add fuels with the `palettegadgets:generator_fuel` item
tag, and change costs, capacity, range, animation speed and generator output in `config/palettegadgets-server.toml`. A copy in a world's
`serverconfig` folder overrides it for that world.

## Development

Released under the [MIT license](LICENSE).

Needs Java 21. In IntelliJ, open this folder as a Gradle project. On macOS or Linux, use `./gradlew`.

| Command | What it does |
| --- | --- |
| `.\gradlew.bat runClient` | Starts Minecraft with the mod, and JEI for looking up recipes |
| `.\gradlew.bat build` | Runs the unit tests and builds the jar into `build/libs` |
| `.\gradlew.bat runGameTestServer` | Runs the in-world tests on a real server, without a window |

Versions are set in `gradle.properties`. `neo_version` is what the mod is built against, and `neo_version_min` is the
oldest version players can use. Before raising `neo_version`, check that the tests still pass on `neo_version_min`.
For that, set `neo_version` to it and leave `jei_version` empty, because JEI needs a newer NeoForge.

Jars are named `palettegadgets-<Minecraft version>-<mod version>.jar`. The mod version, `mod_version`, only describes the
mod: the last number goes up for fixes and the middle one for new features. The same features keep the same mod version on
every Minecraft version. Release tags look like `v1.21.1-0.1.0`.
Pushing one makes GitHub build the mod and publish a release with the jar attached.

### Code layout

| Package | Purpose |
| --- | --- |
| `item` | The gadgets. `PaletteGadgetItem` holds what they share; extend it to add another, or `AnchoredGadgetItem` if its shape is set with clicks. `GadgetAction` does the placing and exchanging |
| `palette` | Choosing blocks: the picked block, weighted and clumped picking, locked patterns, saved palettes, blending two palettes, reading and refilling the hotbar |
| `area` | Choosing positions: flat areas, rings, gradients and turned copies |
| `placement` | Placing or exchanging a block so that claim mods, refunds and block rules work |
| `energy` | The FE stored in a gadget |
| `undo` | Remembering and reversing changes |
| `generator` | The Coal Generator |
| `registry` | Registering everything with NeoForge |
| `network` | Messages between the client and the server |
| `client` | Client-only code: key bindings, menus and outlines |

## Roadmap

1. **Exchanging.** Done, as the Texturiser. There used to be a Building Tool too, but Building Gadgets already does that well.
2. **Clumping option.** Done. `ClumpedPicker` explains how it keeps the proportions right.
3. **Ring gadget.** Done. `RingShape` has the circle maths.
4. **Shell Gadget.** To do. Domes, spheres and bowls. Details [below](#to-do-shell-gadget).
5. **Gradient Gadget.** Done. `Gradient` has the ramp, and `BlendedPicker` chooses the blocks. Saving palettes works on
   every gadget in `PaletteGadgetItem`, so another gadget only needs buttons for it.
6. **Polar Array Gadget.** Done. `PolarCopy` has the turning and gap filling, `CopiedBlocks` decides what may be copied and what it
   costs, and `PlannedLevel` works out how the blocks will connect before they are placed.
7. **Ghost-block preview and undo for all gadgets.** Done. The client and server both make the same `BlockPlan`, using the
   gadget's `NEXT_ROLL` for the random picks, so the preview shows exactly what a click does. `GhostBlocks` draws it.

New gadgets that extend `PaletteGadgetItem` get undo automatically.

### To do: Shell Gadget

The same approach as the Ring Gadget: the same controls, settings style, palette and clumping, inventory handling, and Place
and Exchange as the other gadgets, reusing the existing classes. The centre is set and shown as on the Ring Gadget.

- **Shapes:** top dome, full sphere, bottom bowl.
- **Diameter:** odd numbers only, as on the Ring Gadget.
- **Height:** independent of the diameter, for shallow domes such as 83 wide but only 12 tall.
- **Thickness:** from 1 up to solid. Build the shell at that thickness directly. Never build a solid shape and hollow it out.
- **Watertight at 1 thick:** no gaps where blocks only touch at their corners or edges. This includes shallow domes, where
  the curve is nearly flat near the top and steep near the base.
- **Base:** exactly matches a Ring Gadget circle of the same diameter, so a dome sits perfectly on a ring.
- **Building:** the same block count check, and spread over ticks, as on the Ring Gadget.
- **Tests:** watertightness on shallow and tall domes, symmetry, and the base circle matching the Ring Gadget.

To settle first: the Ring Gadget stops at a diameter of 65, so an 83 wide dome needs a higher limit, on both gadgets if they are
to match.
