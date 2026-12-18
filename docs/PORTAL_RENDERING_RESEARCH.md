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

### What we do instead, and why

The destination is an **empty flat world**. A real second-world render needs a second
`ClientLevel`, so for now the door paints the flat-world view analytically onto the doorway
rectangle: the horizon sits at eye height (exact for a ground plane), the ground below it is
split into distance bands fading into haze, and the sky above fades from horizon haze to
zenith blue. Every quad is a sub-rectangle of the doorway, so no stencil is needed and the
result is geometrically consistent from any camera height:

- Hook: `RenderLevelStageEvent.Stage.AFTER_PARTICLES` (Forge).
- Geometry: horizontal strips of the 1x2 doorway, camera-relative vertices transformed by
  the event's `PoseStack` (verified: the pose stack holds camera rotation, not translation;
  `LevelRenderer#renderChunkLayer` receives the camera offset separately).
- Sides: drawn from both sides of the door for now; the one-sided rule can return with a
  real destination renderer.
- Depth: depth test on, depth writes off. A closed door hides the strips by depth; an open
  door shows them. No door model hiding and no chunk-meshing mixin is needed.

The renderer is isolated behind the marked-door check so a real destination-scene renderer
(framebuffer of a second `ClientLevel`) can replace the quad later without touching the
door logic.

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
- The server force-loads the destination chunk: when a player is near a marked door, the
  paired door's chunk is loaded every second; the first crossing also builds and loads the
  platform before the teleport.
- The dimension is a lit superflat world for now, so the window preview and what you see
  after entering match.

## 3. Door geometry and state facts (verified against 1.20.1 bytecode)

- `DoorBlock` properties: `FACING`, `OPEN`, `HINGE`, `HALF`, `POWERED`.
- Closed door shapes: `FACING=EAST` -> `EAST_AABB` (x 0..3), `SOUTH` -> `SOUTH_AABB`
  (z 0..3), `WEST` -> `WEST_AABB` (x 13..16), `NORTH` -> `NORTH_AABB` (z 13..16). The leaf
  sits on the side opposite `FACING`.
- Doors are two blocks; all saved data is normalized to the lower half.

## 4. Teleport path

`ServerPlayer#changeDimension(ServerLevel, ITeleporter)` with
`repositionEntity.apply(false)` and an explicit `moveTo` in `ITeleporter#placeEntity`.
`getPortalInfo` is not used. The player is placed 1.2 blocks in front of the paired door,
facing it, and a 60 tick cooldown plus a plane-crossing test prevents re-trigger loops.
