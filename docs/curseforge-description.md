# FW Paint

Open source (MIT) — [github.com/nullabork/fw-paint-fabric](https://github.com/nullabork/fw-paint-fabric)

![One palette, two paints: a gradient wall and its noise counterpart](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/gradient-vs-noise-same-palette-walls-v2.0.0-beta.1.jpg)

**Paint with blocks.** A client-side mod (Fabric **and** NeoForge) with four paints — **Solid**
(one block: walls, columns, volumes), **Gradient** (smooth colour/brightness blends), **Noise**
(natural, blotchy 3D patterns), and **Pattern** (hand-drawn 2D block grids painted as planes) —
driven by **Palettes** and **Patterns**: named, saved block ramps and drawings you build once and
reuse everywhere. A **Finder** tab ranks every block in the game by colour. Any paint works
through any placement mode, with or without markers. Fluids count as empty space —
paint under water or lava exactly as in air. Placement is the legit, multiplayer-safe way
(normal block-place interactions the server validates), so it works on servers.

> **v2.** Palettes replace v1's per-tool block picker. v1 gradient settings are not
> migrated — build your first palette on the Paint tab and you're going again in a minute.

## OK, but how do I actually use this?

Two ideas run the whole mod. **One**: nothing happens unless you're holding your chosen paint
tool item (a stick is traditional), so your hands stay safe for normal play. **Two**: your paint
is four choices, always in the same order — **Paint with** (Solid / Gradient / Noise / Pattern),
then the **block, palette or pattern**, then **Placed as** (a placement mode or a marker), then
**Options**. The Paint screen (**K**) walks through them, quick select (hold **G**) changes them
without leaving the world, and the HUD in the top-left always shows what is set.

The 60-second version:

1. Press **K** → **Settings** → click any item in the **Paint tool** list.
2. Hold that item. Hold **G** → click **Solid** under Paint with.
3. Still holding: click one of your blocks under **Block**.
4. Release G, aim at any block face, **right-click**. You're painting — hold to keep going.

From there it deepens as far as you like: palettes blend gradients and noise along your build,
patterns paint hand-drawn grids, and markers (shapes and lines) aim and bound
everything — a giant gradient cylinder is a two-minute job. Every section of the screen has a
**?** that opens the matching page of the in-game **Help** tab, a drill-down manual for every
piece.

### Every input

| Input | Does |
| --- | --- |
| **K** | Open / close the FW Paint screen (Paint, Finder, Settings, Help) |
| **G** (hold) | Quick select: paint with · block, palette or pattern · placed as · options |
| **B** | Next palette, pattern or block (whichever the paint type uses) |
| **L-Ctrl** | Modifier: the other way · both ends · all nodes (with MMB: delete connected) |
| **Alt** (hold) | Lock a marker drag to an axis |
| **Right-click** | Paint (hold to keep going); a control's quick action; cancels a half-made marker |
| **Left-click** | Shape corners and line points; drag controls; open a marker's settings from its cog |
| **Middle-click** | Delete the smallest marker piece you aim at — Ctrl+MMB deletes the whole line |
| **Scroll** (on a marker's control) | Push / pull it — Ctrl+scroll grows / shrinks it |

Keys are rebindable under Options → Controls → Key Binds → **FW Paint**; the Settings tab's
**Keys & gestures** list always shows the live bindings.

## The screen

**K** opens the screen and closes it again. Four tabs: **Paint**, **Finder**, **Settings**,
**Help**. On Paint, the four lines down the left are your whole set-up — **Paint with**, the
**block / palette / pattern**, **Placed as** and **Options** — each showing what it is set to.
Click a line to change it; Back and Next step through them. Every section has one **?** — hover
for a summary, click to open that Help topic. Messages on the action bar always say where to go:
"FW Paint · Area: what happened — K › Tab".

![The Paint screen: the four lines down the left, and the four paints](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/paint-screen-paint-with-four-lines-v3.3.0.jpg)

## Quick select

Hold **G** and the same four lines appear side by side as columns. Click anything to apply it at
once — set several things in one hold — then release. **Paint with** is the paint type; the
second column follows it (your palettes, your patterns, or — with Solid — the match modes and
the blocks you carry); **Placed as** has the Blocks modes (Single / Face any / Face target / Face
perp / 3D Fill) and the Markers (Shape / Line / Spline / Off); **Options** lists only the toggles
the current choice uses. The palette in use opens to name any blocks you're missing, and a line
under the columns describes whatever you point at.

**Recent**, along the bottom, keeps the last set-ups you painted with (newest first, saved
between sessions). Each is a snapshot of all four columns: click one and everything goes back to
it. A set-up that's already there moves to the front instead of being listed twice.

![Quick select: four columns and the Recent bar](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/quick-select-four-columns-recent-bar-v3.3.0.jpg)

## The HUD

Line one says **Paint · Mode**; line two shows the palette strip, pattern or block. Yellow lines
appear only for options that apply and aren't at their default (● Don't match palette, Fill voids
first: off, Place in air: off, Perp snap 90°). No tool or nothing picked yet? The HUD says so
and where to fix it (K › Settings, K › Paint). With a line marker in view it also shows the
line's length and node count. **B** steps to the next palette (Gradient/Noise),
pattern (Pattern) or block (Solid).

## Palettes

One palette drives **both gradient and noise painting**. On the **Paint** screen, with Gradient
or Noise as the paint, the **Palette** line lists your palettes, with **+ New palette** on top.
Green **● in use** is what paints now, and **N missing** counts blocks that aren't in your
inventory (by default painting refuses then; Settings → **When blocks are missing** → Skip them
paints around them). Double-click a row to use it; **Use / Edit / Duplicate / Delete** sit
beside a gradient preview, a draggable noise preview, a full summary and the names of any
missing blocks. Painting Noise, **Scale, just for now** tries other noise sizes without changing
the palette.

**The editor** has its own top bar (‹ Paint, name, Cancel, Save — Save puts the palette in use)
and three steps down the left, each showing what it is set to:

- **1 Blocks** — which blocks, and how much of each. Your colour-sorted blocks (Hotbar /
  Inventory / Both) with **Auto colour** and **Auto brightness**: **click** one to add it to the
  bar (again to take it out) or **drag** it to a spot; right-click bans it from Auto picks. The
  **bar** runs START to END with each block's share as a percentage: drag a white bar to resize
  the blocks either side, drag a block along the bar to move it, off the bar to remove it.
  **Order** (Colour ↑ / Colour ↓ / Bright ↑ / Bright ↓, or Custom when arranged by hand) and
  **Curve** (Linear / Ease in / Ease out / In/out / Step) sit under it — click a curve and the
  percentages change.
- **2 Blend** — **Sizing** (Min blocks — shortest run that fits the ratios; Fill space — out to
  the marker's edge / first block; Set steps — fixed length), **Variation** (Off / ±1–±3
  colour-neighbour window + how often — cells shimmer to nearby colours from your inventory),
  **Chaos** (how ragged the bands are) and **Step length** (the wobble).
- **3 Noise** — Smooth / Perlin / Fractal, Lock XYZ scale, Seed with a Random button. Only used
  by Noise paint.
- **Preview** — on steps 2 and 3, **As gradient | As noise**; Expand enlarges it, drag the noise
  cube to move through the noise, and a yellow warning flags Auto segments that touch.
- **Auto segments** — the crosshatched wildcards: *Auto colour* and *Auto brightness* resolve to
  a real inventory block **when you paint**, deterministically: at the bar's start they read
  the block you started on; at the end they scan to the marker's edge or the first solid block — and
  if there's nothing to find, they pick the *opposite* of your start (lightest↔darkest for
  brightness, the furthest colour for colour) so you still get a full ramp. A bar of nothing
  but Autos is a reusable "gradient from whatever I'm standing on".
- One **?** per section explains it.

![The palette editor, step 1: pick blocks, the bar with its shares, Order and Curve](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/palette-editor-blocks-step-bar-order-curve-v3.3.0.jpg)

## Patterns

![A patterned wall painted stroke by stroke, variance shimmer included](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/pattern-wall-placed-variation-v2.1.0-beta.1.jpg)

Draw a block grid by hand (up to **32×32**) and paint it as a plane. Pick **Pattern** under
Paint with, then **+ New pattern**. The editor has two steps, **Draw** and **Repeat**. Draw:
pick your ink (an Eraser is pinned at the top), then choose what plain left-click does — **Draw** (a drag that
starts on your ink erases it), **Line** (straight/45°), **Fill**, **Pick** (eyedrop) or
**Origin** (where placement starts; empty cells are holes). The shortcuts work from any tool:
**Shift-drag** line, **right-click** fill, **middle-click** pick, **Ctrl-click** origin.
**Repeat**: Tile None / Sides / Start–end / Both, **Start from Top/Bottom** (keeps
ground-up painting upright), and Variation; the preview shows the wall, variance included.
Painting advances out of the clicked face, the width crossing a plane snapped from your facing
(45°/90°) — adjacent strokes **continue the drawing** instead of restarting, so you can build a
patterned wall column by column. **B** steps through your patterns while Pattern is the paint.

![The pattern editor, Draw step: ink list and the canvas with its tools](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/pattern-editor-draw-step-ink-canvas-v3.3.0.jpg)

## Placement modes

Where blocks go, shared by all four paints. Pick them on the Paint screen's **Placed as** line
or in quick select. The
**green face tint + arrow** previews every face the next click grows from, and rides the
advancing fronts while you hold.

- **Single** — one column out of the clicked face; re-clicking continues from its first air gap.
- **Face any** — the whole connected plane extrudes together: click a wall's top to raise it, its
  side to thicken it.
- **Face target** — like Face any, but only blocks of the clicked block's type are selected and
  grow (click a stone floor: the stone extrudes, the grass beside it doesn't).
- **Face perp** — a 1-block-wide run through the clicked block crossing your view (perpendicular
  to your look), snapped to 45° or 90° — diagonal stair-stepped lines included.
- **3D Fill** — a connected blob centred on the clicked block; tap for the first shell, hold to
  grow. Contained by walls and by the marker it starts in.
- **Off** — the tool does nothing; clicks work as normal.
- Everywhere: a **marker's edge stops a column or fill**, even in open air.
- Plants you could place into (hanging roots, grass, vines) count as solid and are left alone.

![Placed as: the Blocks modes and the Markers](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/paint-screen-placed-as-modes-markers-v3.3.0.jpg)

**Options** is the fourth line. The Paint screen lists what the selected mode uses first and the
rest under Not used; quick select shows only what it uses:

- **Don't match palette** (Face any / target / perp; off again after a relaunch — the yellow
  dot) — the selection won't spread onto blocks of your palette, pattern or Solid block: lay a
  layer, click beside it, and the selection stops at the layer.
- **Fill voids first** (Face any / target, in markers) — levels the lowest columns before
  stacking new layers.
- **Place in air** (every placing mode, on by default) — blocks with nothing next to them go
  straight into the air, no scaffolding needed (aim at the sky to drop one block at reach); turn
  it off for servers whose anti-cheat flags that.
- **Only place inside markers** (every placing mode, off by default) — a click on the outside of
  a shape or tube places nothing, so a slip can't spread a blob over the
  outside. Clicks away from markers paint as normal; the HUD shows a yellow reminder.
- **Smart fluid placement** (Solid with a water bucket; Face modes and 3D Fill; on by default) —
  pours every other cell and lets the gaps fill themselves. See Solid paint.
- **Perp snap 45° | 90°** — Face perp runs and pattern planes.

## Markers

**Shape** and **Line / Spline** — regions you make, then drag, turn and reshape. They aren't
real blocks: they bound painting (painting that begins inside a marker stays inside it) and
steer gradients. They place and edit at sight range, far beyond block reach, and are saved per
world and dimension; **Clear all markers** (the Options line) wipes them. Boxes and rings from earlier
versions come back as shapes.

A shape and a line work the same way, so knowing one is knowing the other. Left-click puts
points and drags controls, right-click does a control's quick action (or cancels something
half-made), middle-click deletes, **Ctrl** means the other way / all of it, scroll pushes and
pulls, Ctrl+scroll grows and shrinks, and **Alt** locks a drag to an axis. Controls are coloured
by what dragging does — Start teal, End orange, Move white, Size green, Turn blue, Bend pink.
Three cubes ride together just off the marker's surface **on the side you stand**: white
**move**, the grey **cog** and blue **rotate**. They slide along it to stay a few blocks from
you and come round it as you walk, so they are never left underneath it or under the ground.
The cog opens the marker's **settings window**; aiming at a control shows its keys on the action
bar. A
faint ghost outline shows through terrain, so a buried marker stays findable and editable.
Both kinds are edited in either marker mode; the mode only decides what a click on nothing makes.

**The settings window** has everything about one marker in columns, with a small picture of what
each choice does. A change applies at once and shows on the marker behind the window. Along the
bottom: **Dig**, **Drop it** / **Undo drop**, Help, Delete and Done.

- **Dig** — Off, **Dig inside** or **Dig outside**. Dig inside: while part of the marker is
  within your reach, only blocks inside it break, so you mine out exactly its shape (walk out of
  reach and you dig as normal). Dig outside: blocks inside it can't be broken, so you can clear
  everything round it and leave its shape standing. Works with any tool, in survival and
  creative.
- **Shape** — left-click one corner, left-click the opposite corner: a box. Its window turns it
  into a **Cylinder, Triangle, Star or Sphere** (each keeps the size you have), **Filled or
  Hollow**, and — hollow — **Capped** or open like a pipe. Drag the bottom and top faces to
  change the height, and the two green side cubes for width and depth: dragging one side
  squashes a cylinder into an oval or a box into a slab, **Ctrl** resizes both and keeps the
  proportions. A hollow shape has a third cube on the inside of its wall — drag it to thicken
  the wall. Sizes land on whole blocks. Scroll a face for a block taller or shorter. **Rotate**
  gives the same two rings as a line, so a shape can sit at any angle. Gradients run bottom to
  top by default (the top of the marker is the top of the gradient), or across with **Set the
  angle…**, or inside out / outside in; **Show as gradient** and **Drop it** work on shapes too.
- **Line / Spline** — a curve in 3D: click a start and an end (nodes sit on the block grid, so
  straight lines are easy; points aimed at the sky land at Marker reach). Drag the nodes; a
  dragged point keeps its distance from you (scroll mid-drag to push it further or pull it
  nearer). Double-click the line to add a node. **Every node has its own size and twist**,
  easing smoothly between nodes — drag a node's green size or blue twist cube (Ctrl: all nodes,
  right-click resets) to taper it into a tentacle; Ctrl+scroll on a node resizes it.
  - **Curve** — five ways the line runs between its nodes. **Handles**: two pink handles per
    node, bent by hand (right-drag one to slide it in/out at the same angle; double-click a node
    to flip it sharp ↔ smooth). **Straight**: no bending. **Smooth**: bends itself through every
    node, with a **Tightness** slider. **One handle**: one handle between each pair of nodes.
    **Pulled**: the middle nodes pull the line towards them without it passing through them.
    **Turn into handles** keeps the shape and gives it handles to adjust by hand.
  - **Profile** — sweep a **circle, square, triangle or star** along the curve, or a **Drawn**
    profile: a shape you draw yourself, block by block, flat against any face (left-drag draws,
    right-drag rubs out; **Edit drawing** reopens it). The picture stays where you drew it and
    each node's size scales it, so it can taper. **Shell** or **Solid**, a shell **Capped** or
    open.
  - **Gradient runs** — across (bottom to top of every slice cut at right angles to the line, so
    it follows each bend), along start → end, inside out, or outside in. **Show as gradient**
    draws the line in your gradient palette's blocks, live, and **Set the angle…** gives a pink
    plane with **T** and **B** grips to choose which way is top. While painting with Gradient,
    the cog opens a short window with these and the look, without leaving your paint mode.
  - **Drop it** — the line falls, tumbles and settles like a branch on a hill — a natural
    resting place before you paint (Undo drop puts it back).
  - **3D Fill inside the tube grows from the spot you aim at** (even mid-air) and stays inside
    it. **Rotate** puts two rings round the whole line: grab either anywhere and pull to turn
    the line about its centre (Ctrl: 15° steps). Alt+drag a ring tilts just that ring, so you
    can turn the line about any direction.
- **Marker walls count as block faces** — inside a shape or tube, the wall within reach
  selects like a real block face in every paint mode, so you can paint a shape's skin from the
  inside with no scaffolding.

![A line's settings window: Curve, Profile, Gradient runs and Look](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/marker-window-line-curve-profile-gradient-look-v3.3.0.jpg)

![Rotate mode: pulling a ring turns the whole line](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/marker-line-rotate-gimbal-ring-pulled-v3.0.1.jpg)

### Look: restyle a marker

The **Look** column of the settings window is how that marker is drawn. Nothing here is placed.
The look is saved with the marker; **Reset look** puts it back.

- **Colour** — eight colours each for the faces and the edge lines; click the lit one again for
  the default.
- **Opacity** — a slider each for faces and edge lines, in 10% steps.
- **Show as a block** — pick any block from a filterable list and the marker is drawn with that
  block's textures (as full cubes).
- **Show when obscured** — whether faces and edge lines still show where real blocks are in
  front of them (edges do by default, faces don't).
- A marker shown as a block or as its gradient keeps its edge lines, handles and cog on top, so
  it can always be grabbed.

![A line tube shown as Deepslate Emerald Ore](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/marker-line-tube-shown-as-emerald-ore-v3.0.0.jpg)

![The same tube filled with a rainbow gradient](https://raw.githubusercontent.com/nullabork/fw-paint-fabric/master/docs/images/marker-line-tube-gradient-fill-v2.4.0.jpg)

## Gradient painting

The palette in use, blended along your build — through a marker or free-hand.

- **In a marker**: paint inside a shape or a line's tube and the palette runs the way its
  Gradient runs setting says — bottom to top, across, along, or inside out.
- **Anywhere else**: the gradient grows out of the clicked face, sized by the palette's Sizing.
  **Paint memory** continues a half-finished gradient when re-clicked (cleared when you switch or
  edit palettes, or after the Settings idle timer); a *finished* gradient starts a fresh one on
  top.
- **3D gradients**: sphere-ish blends out from the clicked block; each fill remembers its centre.
  3D needs the bar to end in a real block (Auto at the start is fine).
- Honest ramps: running out of a palette block stops the paint with an "out of X" message — no
  silent substitutions.

## Noise painting

A seedable 3D noise field: valleys get the start of your palette's bar, peaks the end — with
the palette's noise type (Smooth / Perlin / Fractal), per-axis Scale, and Seed.

- **Region fill**: make a shape or a line tube, switch to 3D Fill, right-click an
  empty spot inside — the whole region floods at once. Or paint anywhere: Single / Face / 3D.
- The editor's noise preview shows it at real world coordinates starting at your feet — exactly
  what painting that spot would place. Drag the cube to move through the noise.

## Solid paint

One kind of block through any mode — pick **Solid** under Paint with. **Blocks from** (Hotbar /
Inventory / Both) fills the list; **left-click** a block to paint with it, **right-click** to
exclude it from matching (or include it again); the big preview shows what paints (or a **?**
when the mode decides at click time) and lists what's excluded. **Which block paints**: **This
block**, **Exact block** (copies the clicked block), **Closest colour / brightness** (nearest
match from your blocks, measured as the eye sees it — Oklab). **B** steps to the next block.

**Water and lava buckets** are in the block list too. Pick one as This block and Solid pours a
source into each cell, through any mode and into markers (in survival each cell empties one
bucket). **Smart fluid placement** (an option, on by default) saves water buckets in the Face
modes and 3D Fill: it pours only every other cell each way and the gaps turn into sources by
themselves, so an area takes about a quarter of the buckets. Paint the same area again and it
fills any gaps that are still not sources. On a multiplayer server a bucket only pours beside a
block face you can see within reach.

## Finder tab

Every placeable block in the game ranked by colour — discover blocks beyond your inventory.

- **Sort: Colour** — a rainbow (greys dark→light, then hue families) — or **Brightness**.
- Click a block to make it the **Reference** and centre it among its nearest colour neighbours,
  or pick a **Pure colour** in the hue/saturation field (+ brightness slider) — a coloured marker
  line shows where it falls. The target button re-centres after scrolling.
- Colours come from each block's actual textures — resource packs included.

## Settings

- **Paint tool** — click a row to make that item the tool (with a filter box; the current one is
  marked ● current).
- **General** — **Colour match** Perceptual (Oklab) or Classic; **When blocks are missing**:
  Don't paint or Skip them; **Paint memory** idle time — see above.
- **HUD** — **Move HUD…** repositions the HUD with a preview of your real HUD.
- **Keys & gestures** — every input as currently bound, with **Change in Controls…**.
- Mode options and marker settings (**Marker reach**, **Clear all markers**) live on the Paint
  screen's **Options** line.

## Requirements

- **Minecraft 26.4** · **Java 25** · pick your loader's file:
  - **Fabric** — Fabric Loader 0.20.1+ and **Fabric API** for 26.4
  - **NeoForge** — no other dependency
- Client-side only — nothing to install on the server.
- Placement sends normal "use block" interactions the server validates (Litematica-style); an
  aggressive anti-cheat may rate-limit very fast fills.

---

*Open source (MIT) — [github.com/nullabork/fw-paint-fabric](https://github.com/nullabork/fw-paint-fabric)*
