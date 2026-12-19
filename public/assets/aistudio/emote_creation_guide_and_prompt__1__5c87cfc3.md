# How the "Billionaire's Command" Emote Was Created (and the Prompt Behind It)

This guide explains how the **Billionaire's Command** cinematic emote for **Sheru Bhai** (`petId = 8`) was designed and built in **Pets On Screen**, followed by the complete prompt you can read, learn from, or adapt to build new emotes.

---

## Part 1: How the Emote Works Under the Hood

Instead of hardcoding animations in Kotlin, the emote was built as a **data-driven 2D choreography engine** in `com.petsonscreen.app.emote` paired with transparent frame assets in `app/src/main/assets/emotes/billionaires_command/`.

### 1. The 4-Act Storyboard (`timeline.json`, 20 seconds total)
1. **Act 1 — The Command (`0.0s – 3.0s`)**: Sheru Bhai switches to `sheru_command_pose` (4 frames at 4 FPS, `ONCE_HOLD_LAST`), raises a hand, and emits golden `SPARK` particles while a synthesized `COMMAND_WHISTLE` plays at `200ms`.
2. **Act 2 — VIP Helicopter Arrival (`2.0s – 10.0s`)**:
   - The `vip_helicopter_hull` and 28 FPS `vip_helicopter_rotor` descend from above the top of the screen (`petYWeight: 0.0, dyDp: -110`) to land next to Sheru (`petYWeight: 1.0, dxDp: 128, dyDp: -44`) using `EASE_OUT` → `EASE_IN_OUT` → `BOUNCE_OUT`.
   - `SMOKE` rises from the turbine (`3.5s – 9.6s`), `DUST` and `WIND` streaks burst on touchdown (`6.0s – 10.0s`), and `HELI_ROTOR` loops until `10.5s` followed by `HELI_LAND_THUD` (`8.0s`) and `DOOR_CHIME` (`8.5s`).
3. **Act 3 — Panther Escort & Gift Presentation (`8.0s – 16.0s`)**:
   - `panther_assistant_walk` steps out of the chopper (`dxDp: 116 → 54`) at 8 FPS while Sheru watches (`sheru_watch_pose`).
   - At `13.0s`, the panther switches to `panther_present_pose` (`ONCE_HOLD_LAST`), Sheru switches to `sheru_receive_pose`, and the `golden_ceremonial_accessory` rises from the panther's hands up over Sheru (`dxDp: 32 → 0, dyDp: -54 → -114`) with `ceremonial_gift_sparks` and `GIFT_SHIMMER`.
4. **Act 4 — 0.45× Slow-Motion Victory Finale (`16.0s – 20.0s`)**:
   - `timeSegments` slows simulation time to `0.45×` from `16000ms` to `20000ms`.
   - Sheru enters `sheru_victory_pose` (WebP `PING_PONG` sequence) bathed in a `GOLDEN_AURA` (`respectSlowMotion: false` so the glow pulses smoothly in real time).
   - `MONEY_RAIN` (swaying `$` bills from top-center of screen) and `GOLD_COIN` (spinning coins that bounce off `petGroundY`) fall in slow motion alongside `COIN_BURST` and `VICTORY_FANFARE`.

### 2. Responsive Screen & Side-Flipping Math
Because Sheru can stand anywhere on any phone or tablet screen, `EmoteController.computeBestSceneAnchor()` picks `sideDir = +1` (spawn chopper on the right) when Sheru is on the left half of the screen, or `sideDir = -1` (mirror everything to the left) when Sheru is on the right. Every keyframe resolves dynamically:
- `x = screenXWeight * screenWidth + petXWeight * petCenterX + sideDir * dxDp * density`
- `y = screenYWeight * screenHeight + petYWeight * petGroundY + dyDp * density`

### 3. Performance, Memory & Audio Design
- **Sliding Lookahead Cache (`EmoteAssetCache`)**: Instead of decoding all frames at once, only the first `800ms` warms up before playback starts; during playback a `1200ms` lookahead window decodes off the main thread inside a **6 MB LRU cache**, and everything is evicted on completion or cancel.
- **Zero-Allocation Rendering (`EmoteCanvasRenderer` + `EmoteParticleSystem`)**: Uses a pre-allocated 220-slot particle pool and reusable `Paint`/`Matrix`/`RectF` instances, interleaving sprites and particles strictly by `zIndex`.
- **Synthesized PCM Audio (`EmoteAudioPlayer`)**: Generates the 7 WAV sound cues mathematically in memory (with optional `.wav`/`.ogg` overrides in `audio/`) and plays them via `SoundPool`.
- **Dual Host Integration**: Works identically inside the app (`PetSpriteStage`) and over other apps (`PetOverlayService` via a full-screen `WindowManager` canvas layer) with a HUD pill showing timer, Mute, FPS toggle (30/60), and Cancel.

---

## Part 2: The Prompt to Create or Recreate This Emote

You can read this prompt to see the exact blueprint behind the emote, or copy and modify the bracketed parts (character, duration, props, particles, audio) to create a brand-new emote:

```text
Create a data-driven 2D Cinematic Emote Engine and a flagship 20-second epic emote called "Billionaire's Command" exclusively for Sheru Bhai (petId = 8) that works seamlessly both inside the in-app Compose stage and in the floating Android WindowManager overlay service.

1. Architecture & Data-Driven Timeline:
- Put all emote engine classes under `com.petsonscreen.app.emote` and store each emote under `app/src/main/assets/emotes/<emote_id>/timeline.json` with transparent RGBA PNG/WebP sprite sequences in `frames/`.
- Support device-independent keyframe positioning using:
  x = screenXWeight * screenWidth + petXWeight * petCenterX + sideDir * dxDp * density
  y = screenYWeight * screenHeight + petYWeight * petGroundY + dyDp * density
- Automatically compute `sideDir` (+1 or -1) based on which side of the screen has more room beside Sheru Bhai, and mirror `flipWithSideDir` layers and horizontal particle velocities accordingly.
- Support easing curves (`LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`, `OVERSHOOT`, `BOUNCE_OUT`), frame playback modes (`LOOP_FPS`, `ONCE_HOLD_LAST`, `PING_PONG`), zIndex layering, and slow-motion `timeSegments`.

2. Performance & Memory Constraints:
- Drive playback via Android `Choreographer` at 30 FPS default (with a 30/60 FPS toggle in the HUD).
- Decode sprite frames off the main thread in `EmoteAssetCache` with a bounded 6 MB LRU cache: warm only the opening 800ms before start, prefetch a 1200ms lookahead window during playback, and evict all temporary bitmaps immediately on completion or cancellation.
- Render layers and particles in `EmoteCanvasRenderer` and a pre-allocated 220-slot `EmoteParticleSystem` with zero per-frame object allocations, interleaving particles and sprites by `zIndex`.

3. Synchronized Audio Engine:
- Build `EmoteAudioPlayer` using `SoundPool` that loads custom `.wav`/`.ogg` files if provided, or synthesizes crisp PCM WAV sound effects on a background thread for: command whistle, looping helicopter rotor, landing thud, door chime, gift shimmer, coin burst, and victory fanfare.
- Support instant mute/unmute and clean audio stop/release on cancel.

4. Storyboard for "Billionaire's Command" (20s, Sheru Bhai only):
- 0s–3s: Sheru Bhai performs a command signal pose with golden command sparks and a command whistle.
- 2s–10s: A black-and-gold VIP helicopter (separate hull + 28 FPS spinning rotor layers) descends from the top of the screen with turbine smoke and lands beside Sheru with bounce easing, rotor wind streaks, dust burst, and landing thud.
- 8s–16s: A black panther assistant exits the chopper, walks up to Sheru, bows, and presents a glowing golden ceremonial crown/trophy that floats up to Sheru with shimmer sparks.
- 16s–20s: Trigger 0.45x slow-motion time scaling (`timeSegments`). Sheru enters a looping WebP royal victory pose surrounded by a real-time pulsing golden aura, while swaying dollar bills (`MONEY_RAIN`) and ground-bouncing gold coins (`GOLD_COIN`) rain down with a coin burst and victory fanfare.

5. User Interaction & HUD:
- Allow triggering Sheru Bhai's emotes by double-tapping or long-pressing Sheru (both on the in-app stage and over other apps in the overlay).
- Show a compact floating HUD bar during playback with the emote title, elapsed/total progress, Mute toggle, 30/60 FPS toggle, and Cancel button.
- Pause normal Shimeji wandering physics for that mascot during the emote and restore normal behavior cleanly when finished or cancelled.
```

---

## Part 3: Why Each Piece of the Prompt Matters

| Prompt Section | Why It Is Written That Way |
| --- | --- |
| **Relative Weights (`screenWeight` + `petWeight` + `dxDp`)** | Allows a helicopter to enter from the top edge of *any* screen (`screenYWeight=0, petYWeight=0`) and land accurately right next to the pet (`petYWeight=1, dxDp=128`) regardless of screen resolution or portrait/landscape mode. |
| **`sideDir` Mirroring** | Prevents the helicopter or panther from spawning off-screen when Sheru is standing near the right edge of the display. |
| **6 MB LRU + 1.2s Lookahead** | Keeps memory flat and prevents out-of-memory crashes or main-thread frame drops when running inside a long-lived background `Service` (`PetOverlayService`). |
| **Zero-Allocation `Canvas` + Pool** | Avoids GC pauses at 30–60 FPS while rendering 200+ particles (`MONEY_RAIN`, `GOLD_COIN`, `DUST`, `WIND`) over other apps. |
| **`respectSlowMotion` Toggle** | Lets falling money and coins glide dramatically at `0.45×` speed during the `16–20s` finale while keeping Sheru's `GOLDEN_AURA` pulsing smoothly at normal wall-clock speed. |
