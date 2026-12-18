# Portal rendering and seamless transitions: research notes

These notes record what was researched before implementing the dark oak door, and why the
current implementation looks the way it does.

## 1. How do portals show the world behind them?

### Vanilla 1.20.1

- A nether portal is a translucent, animated-texture block. It does **not** render the
  destination dimension; it is a purple surface.
- The end portal and end gateway use dedicated shaders (`rendertypeEndPortalShader`,
  `rendertypeEndGatewayShader`) that draw a faked starfield, not the destination world.
- The client only ever holds **one** `ClientLevel`. There is no second world available to
  render through a hole in the first one.

### How Immersive Portals does it

From the Immersive Portals implementation notes and the public repository
(github.com/iPortalTeam/ImmersivePortalsMod):

1. **Stencil method (the one actually used):** render portals from the outer one inward;
   mark the portal shape in the stencil buffer, clear depth inside it, re-render the world
   from a camera transformed into the other dimension, then restore the portal shape in the
   depth buffer. Roughly one extra world render per visible portal.
2. **Framebuffer method (fallback):** render the other world into an off-screen framebuffer
   and composite it into the portal shape. It duplicates compositing work and gets
   translucency wrong.

Both methods require the client to hold several loaded levels and chunk sets at once,
which is the hard part and why Immersive Portals is a large project.

### What this mod does (decision)

Reimplementing that engine is a multi-month project and cannot be verified without running
the game. Immersive Portals has an official Forge 1.20.1 build (CurseForge project 355440,
file 6368524, version 3.0.7), so The Other **depends on it** and creates real IP portals:

- The door is not reimplemented. On opening a marked door we spawn IP's standard cluster of
  four `Portal` entities (forward, flipped, reverse, flipped reverse) bound with
  `PortalExtension.initializeClusterBind`, exactly the pattern IP's own `PortalGenInfo`
  uses for nether portals.
- Shapes come from `PortalManipulation.createOrthodoxPortal(...)` with the doorway AABB and
  the destination plane center; the destination door is created facing the same direction,
  so no rotation is needed.
- IP owns the see-through rendering, the remote chunk streaming and the seamless
  teleport - including the client already knowing the destination dimension, which is why
  no loading screen appears.

## 2. Seamless dimension transition without the loading screen

### What causes the screen

On a dimension change the server sends `ClientboundRespawnPacket`. In
`ClientPacketListener#handleRespawn` the client builds the new `ClientLevel` and calls
`Minecraft#setScreen(new ReceivingLevelScreen())`. That screen ("Loading terrain") closes
when the player's chunk is compiled, after a 30 second timeout, or when the player is a
spectator.

### Options considered

| Approach | Verdict |
| --- | --- |
| Close `ReceivingLevelScreen` from a client tick | Fragile: it flashes for at least a frame |
| Cancel the screen opening from Forge's `ScreenEvent.Opening` | Clean, no mixin: `Minecraft#setScreen` posts the event and respects cancellation |
| Mixin into the respawn transition | More invasive, needs refmap tooling |
| Custom client level switch (Immersive Portals style) | High risk, out of scope |

### What we do

- `ScreenEvent.Opening` replaces `ReceivingLevelScreen` with no screen when the current or
  previous dimension is `the_other:the_other` (both directions of the trip). Setting the new
  screen to null (instead of cancelling) also closes the interim `ProgressScreen` that
  `Minecraft#setLevel` opens with "Joining world...".
- A five-tick watchdog clears any leftover `ReceivingLevelScreen`/`ProgressScreen` right
  after a dimension change involving The Other.
- Immersive Portals teleports the player itself, with the destination already known to the
  client (it streams remote chunks through its own dimension-tagged protocol), so the
  vanilla respawn path is normally not used at all; the suppression above is a safety net.
- The dimension is a lit superflat world for now, so there is something real to see. The
  first opening also builds and loads the destination door and platform before the portal
  cluster is spawned.

## 3. Door geometry and state facts (verified against 1.20.1 bytecode)

- `DoorBlock` properties: `FACING`, `OPEN`, `HINGE`, `HALF`, `POWERED`.
- Closed door shapes: `FACING=EAST` -> `EAST_AABB` (x 0..3), `SOUTH` -> `SOUTH_AABB`
  (z 0..3), `WEST` -> `WEST_AABB` (x 13..16), `NORTH` -> `NORTH_AABB` (z 13..16). The leaf
  sits on the side opposite `FACING`.
- Doors are two blocks; all saved data is normalized to the lower half.

## 4. Teleport path

Owned by Immersive Portals: the four-entity portal cluster teleports any entity crossing
the portal plane (the client-side camera is moved before rendering, which is what makes it
seamless). The Other only creates and removes the cluster when a marked door opens or
closes, and keeps the door pairing in saved data.
