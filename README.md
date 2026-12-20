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
- When the tabs don't all fit (with the hotbar showing, say), every tab but one shrinks to its first letter, keeping
  its colour and unread count; point at a letter and that tab opens out to its full name.
- You type into the tab that's open: **All** sends to Network, and a tab you can't type in (**Events**) greys out the
  chat box. Links and buttons in chat still work there.
- In **Private**, a chip at the left of the chat box shows who you're writing to. Click it to pick anyone online, or
  type `/to <name>`; Ctrl+R and Ctrl+Q switch between the people you've written to. With nobody picked, typing replies
  to your last whisper.
- With chat closed, a small strip in the corner can show the open room and the rooms with unread lines (see Hiding).

## Settings

Click the gear at the strip's end, press the **Open settings** key, or use Mod Menu's config button if you have Mod
Menu. Every change shows at once.

- **Tabs**: which rooms get a tab, and each room's colour.
- **Look**: standard or compact tabs, with or without a gap, solid, see-through or text-only tabs, how strong the chat's
  colour is, the colour bar beside each chat line, and unread badges or numbers.
- **Hiding**: when the tabs show (only with chat open, always, for a few seconds after new lines, or by a key), whether
  they expand when the mouse is over them, the corner strip's badges and opacity, whether the hotbar shows while chat
  is open, how many lines the chat keeps (set by More Chat History instead, if you have it), and the chat tabs on or
  off (off is vanilla chat, from the next start).
- **Controls**: next and previous tab, show or hide the tabs, open the settings, and go to tab 1 to 9 or to All. They're
  also under "FusionCraft Client" in Options, Controls, Key Binds. All start unbound. Pick keys that don't type a
  character: with chat open, a tab key acts instead of typing, so a letter or number bound to one couldn't be typed
  (Show or hide tabs is the exception: it types as normal with chat open). Next and previous recipient are Ctrl+R and
  Ctrl+Q, with chat open in Private.

The game saves the settings you change in `config/chatrooms.json` (the ones you never changed follow the mod's
defaults, so a later version's new default reaches you). One switch lives only there: `"send_hello": false` stops
the mod telling servers it's installed, so no server sends rooms and chat stays vanilla everywhere.

The mod saves nothing else: no chat text, no room lists.

## Building

`./gradlew build` (JDK 25; Gradle fetches it if needed). The jar is in `build/libs/`.

The Minecraft 1.21.1 build (for the Cobblemon world) is its own Gradle build in `mc-1.21.1/`:
`./gradlew -p mc-1.21.1 build` from here, and its jar is in `mc-1.21.1/build/libs/`. It shares the root's
Minecraft-free code and tests (the protocol, room state and config, copied in at build time), and has its own
entrypoint, mixins and network glue on 1.21.1's names and Fabric API 0.116.

`tools/vectors.py` makes the protocol's test vectors with a reference encoder; CI checks they match the spec.
`docs/SPIKE-6562.md` records how 26.4 and Fabric API behave where the mod depends on them.

## Licence and contributing

The source is available under the [PolyForm Noncommercial License 1.0.0](LICENSE): anyone may read it, build it and
change it, but not use it commercially. So it's source available, not open source. The icon and any bundled art aren't
under it: see [ASSETS.md](ASSETS.md).
Issues are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md) for how changes reach a release.

## Credits

Logo made by FusionCraft Member & Community Leader ZenBerry
