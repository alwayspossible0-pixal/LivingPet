# Bramble Floating Pet Pack Verification

- **Character**: Bramble (Woodland Moss-Quill Hedgehog)
- **Schema**: `manifest.json` + `rig_spec.json` (priority + `blendMs`) + `lines.json` + `states/*.svg` (`viewBox="0 0 260 260"`)
- **Bubble Clearance**: `bubbleOffsetDp = 24.0dp` above safe canvas (`>= 28px` clearance at peak bob)
- **Contrast Ratios**: ink vs light `16.3:1`, cream muzzle vs ink `14.7:1`, moss glow vs AMOLED `14.53:1`, speech bubble text `16.85:1`
- **Pacing**: Supports `120 Hz` (`8.33 ms`) and `60 Hz` (`16.67 ms`) with thermal/battery safety fallback (`120 -> 60 -> 30 -> 0 FPS`)

| State | Priority | Blend (ms) | Status Line | Bounds (X / Y) | Bubble Clearance (with Bob) | Clipped? |
|---|---:|---:|---|---|---:|:---:|
| `idle` | 10 | 320 | Moss steady, paws warm. | X `59.0..201.0`, Y `64.9..226.0` | 48.9px (42.9px) | NO |
| `thinking` | 35 | 260 | Sniffing out a clue... | X `61.0..224.01`, Y `62.9..226.0` | 46.9px (37.9px) | NO |
| `working` | 50 | 220 | Trimming twigs & tasks. | X `56.0..198.0`, Y `72.32..226.0` | 56.32px (46.32px) | NO |
| `notification` | 60 | 200 | Psst—ready when you are! | X `59.0..207.75`, Y `63.97..226.0` | 47.97px (35.97px) | NO |
| `attention` | 65 | 180 | All done, sprout clean! | X `56.1..203.9`, Y `60.9..226.0` | 44.9px (32.9px) | NO |
| `error` | 90 | 140 | Oof—snagged on a thorn. | X `58.4..204.42`, Y `60.71..227.0` | 44.71px (39.71px) | NO |
| `sleeping` | 100 | 420 | Curled in soft moss... | X `59.0..215.74`, Y `74.1..229.0` | 58.1px (55.1px) | NO |
| `tapLeft` | 75 | 140 | Whoa—gentle left boop! | X `57.13..211.33`, Y `73.7..226.0` | 57.7px (49.7px) | NO |
| `tapRight` | 75 | 140 | Right-ear scritch accepted! | X `48.67..202.87`, Y `73.7..226.0` | 57.7px (49.7px) | NO |
| `tickle` | 80 | 150 | Haha—my quills are ticklish! | X `54.17..219.54`, Y `67.42..226.0` | 51.42px (37.42px) | NO |
