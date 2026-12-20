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

- Open chat: a strip of tabs sits above the input, each room in its own colour. **All** shows everything; each room's
  tab shows its own lines, and lines the server doesn't sort (command replies, notices) show in every tab. Click a tab
  to switch. The chat's background takes on the open room's colour.
- A badge on a tab counts lines you haven't seen there; opening the tab clears it.
- Rooms you've hidden (and rooms the server hides) wait behind **+N**: click it for the list.
- When the tabs don't all fit, scroll them with the mouse wheel over the strip, or the **<** and **>** buttons.
- "to: Network" (or the like) on the right says where the server sends what you type.
- With chat closed, a small strip in the corner can show the open room and the rooms with unread lines (see Hiding).

## Settings

Click the gear at the strip's end, press the **Open settings** key, or use Mod Menu's config button if you have Mod
Menu. Every change shows at once.

- **Tabs**: which rooms get a tab, and each room's colour.
- **Look**: standard or compact tabs, with or without a gap, solid, see-through or text-only tabs, how strong the chat's
  colour is, the colour bar beside each chat line, unread badges or numbers, and the "to:" label.
- **Hiding**: when the tabs show (only with chat open, always, for a few seconds after new lines, or by a key), whether
  they expand when the mouse is over them, the corner strip's badges and opacity, whether the hotbar shows while chat
  is open, how many lines the chat keeps, and the chat tabs on or off (off is vanilla chat, from the next start).
- **Controls**: next and previous tab, show or hide the tabs, open the settings, and go to tab 1 to 9 or to All. They're
  also under "FusionCraft Client" in Options, Controls, Key Binds. All start unbound. Pick keys that don't type a
  character: with chat open, a tab key acts instead of typing, so a letter or number bound to one couldn't be typed
  (Show or hide tabs is the exception: it types as normal with chat open).

The game saves your settings in `config/chatrooms.json`. One switch lives only there: `"send_hello": false` stops
the mod telling servers it's installed, so no server sends rooms and chat stays vanilla everywhere.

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
