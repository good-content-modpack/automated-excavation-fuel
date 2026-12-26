# Automated Excavation Fuel

Forge 1.20.1 / Java 17. The build targets Forge 47.4.29 and MixinExtras 0.5.4 or later. Integrations use the Good Content production versions and SRG names, not an arbitrary development environment. No remote or binary release is implied by this checkout.

## Operation

Cast **200 mB of liquid Ichor over one charcoal** on a Tinkers casting table. One Excavation Charge funds 200 successful block removals, with or without drops. The recipe is data-driven; a pack without Tinkers must supply its own charge recipe.

Make an Excavation Feed from a barrel, three copper ingots and stone. Insert charges by hand, hopper or item pipe. Use it to read remaining breaks. A full Feed holds 12,800 breaks. Keep it loaded in the same dimension, within 64 blocks horizontally of the **target**. No Y limit. It never loads chunks. Use multiple Feeds for a long bore. Removal returns whole unused charges; finish a partial charge before dismantling.

- An operation reserves a break before performing work. A block-type change commits payment. No block change, no payment. Nested calls on the same target share one reservation. The ledger has no global balance.
- Targets include placed blocks. A purpose-built crop harvester collecting produce or replanting a crop is not a general-purpose breaker. A drill, quarry, robot or automated spell targeting that same crop still performs excavation. Tree felling and mature geode cluster harvesting by supported breakers count. Growth acceleration alone does not.
- Real-player handheld digging and casting are outside the automation hooks. Fake-player server harvest, Create drilling, clearing rollers, attacking deployers, schematic replacement, OC2 block operations, Gas Lift drilling, Rat Quarry, Rat tree work, Magnetic Quarry, annihilation planes and selected Ars, Malum, Blood Magic and Tinkers operations have adapters. Unowned or fake-player-primed TNT and an extending piston with an inline Quark iron rod have separate batch handling. This is not a universal interception of world edits.
- Loading a world without this mod would remove its Feeds and charges. Before upgrading, make a stopped-server backup of the whole world and matching pack. Restore the pair together if needed.

## Checks

`./gradlew --no-daemon verifyFull` runs the repository checks and stages a reobfuscated JAR. The unit tests cover the ledger, **not** the behavior of every third-party machine. Use disposable production Forge fixtures for those. For every adapter compare empty, one remaining break, failed/protected work, overlap, player placement, successful destruction without drops, reload and refueling. Check cargo and progress, not just the balance. Check actual block deltas for bulk operations. Do not count an applied mixin as an in-world pass.
