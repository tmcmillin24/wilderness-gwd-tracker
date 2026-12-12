# Wilderness GWD Tracker

A RuneLite plugin for tracking ecumenical key farming trips in the Wilderness God Wars Dungeon.

## Features

- Automatically opens the sidebar in the entrance cavern (configurable).
- Tracks kills, detected key drops, collected keys, kills since the last key, expected keys and observed drop rate during each trip.
- Detects Wilderness Diary and claimed Combat Achievement rewards to display the corresponding key limit and drop rate.
- Shows inventory keys, last observed banked keys and shards, total keys held and remaining capacity.
- Remembers bank observations per character and displays the last observed time in UTC.
- Resets trip counters when leaving the main dungeon, and includes an optional compact in-game overlay.

## Usage

Enable Wilderness GWD Tracker in RuneLite, open your bank to initialize the cached counts, and enter the Wilderness GWD cavern. The sidebar opens automatically by default. Bank values are last observed, not a remote live bank lookup. If a bank observation is unavailable the panel requests that you open the bank. Inventory values may temporarily display zero during initialization.

Kill and drop tracking uses RuneLite NPC loot events; observed counts depend on the events RuneLite provides. The plugin does not automate gameplay or send data to a custom external service.

## Development

Use Java 11 and the included Gradle wrapper. Run `./gradlew run` to launch the development client.

## License

BSD 2-Clause; see [LICENSE](LICENSE).
