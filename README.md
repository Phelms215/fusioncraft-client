# FusionCraft Client

FusionCraft's Fabric client mod for Minecraft 26.4 and 26.4.1. Its first feature adds tabs to the vanilla chat, for
servers that sort their chat into rooms. It speaks an open protocol, [docs/PROTOCOL.md](docs/PROTOCOL.md), so any
server can use it. With a server that doesn't, chat stays vanilla.

Its mod id is `chatrooms`, kept from its first releases as Chat Rooms, so those update in place and keep their settings.

## Getting it

- [Modrinth](https://modrinth.com/mod/fusioncraft-client), or
- [fusioncraft.org/client](https://fusioncraft.org/client).

It needs Fabric Loader 0.20.1 or later, Fabric API and Java 25.

## Using it

- Open chat: a strip of tabs sits above the input. **All** shows everything; each room's tab shows its own lines, and
  lines the server doesn't sort (command replies, notices) show in every tab. Click a tab to switch.
- A number on a tab counts lines you haven't seen there; opening the tab clears it.
- "to: Network" (or the like) on the right says where the server sends what you type.
- **Next chat tab** and **Previous chat tab** are in Controls, under Multiplayer, unbound at first. Pick keys that don't
  type a character (F6 and F7, say): a letter or bracket would also go into the chat box.

## Settings: config/chatrooms.json

| Key | Default | What it does |
|---|---|---|
| `enabled` | `true` | `false` turns the mod off: vanilla chat |
| `send_hello` | `true` | `false` never tells servers the mod is there, so none sends rooms: vanilla chat |
| `history` | `400` | how many messages the chat keeps (100 to 1000; vanilla keeps 100, as it does with `enabled` or `send_hello` false) |
| `badges` | `true` | the unread counts on tabs |

The mod saves nothing else: no chat text, no room lists.

## Building

`./gradlew build` (JDK 25; Gradle fetches it if needed). The jar is in `build/libs/`.

## Licence and contributing

The source is available under the [PolyForm Noncommercial License 1.0.0](LICENSE): anyone may read it, build it and
change it, but not use it commercially. So it's source available, not open source. The icon and any bundled art aren't
under it: see [ASSETS.md](ASSETS.md).
Issues are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md) for how changes reach a release.

## Credits

Logo made by FusionCraft Member & Community Leader ZenBerry
