# Chat rooms protocol, version 1

This protocol lets a server sort its chat into rooms, and lets a client show them as tabs. It's open, under the neutral
`chatrooms:` namespace, so any client or server can speak it. It adds to vanilla chat and never replaces it:

- Every chat line still arrives as a normal system chat message. No line ever needs a payload to be shown.
- A client that doesn't speak it sends nothing and gets nothing new. A server that doesn't speak it drops the client's
  hello like any unknown payload.
- The worst a wrong or lost payload does is put a line in the wrong tab.

## 1. Transport

- A **session** is the client's connection to the server it joined (for a proxy, the connection to the proxy). A server
  switch behind a proxy doesn't end it. An accepted hello holds for the whole session, until it disconnects.
- Messages are custom payloads (`minecraft:custom_payload`), in the **play** phase only. A server ignores `chatrooms:*`
  payloads a client sends in any other phase and never sends one outside play, and a client ignores any it receives
  outside play.
- **VarInt** is Minecraft's: a 32-bit integer, 7 bits a byte, low bits first, the high bit set on every byte but the
  last, at most 5 bytes. Every VarInt here is from 0 to the stated maximum; anything else makes the payload invalid.
- **String** is Minecraft's: a VarInt byte length, then that many bytes of UTF-8. A length over the field's limit makes
  the payload invalid.
- **Byte** is one unsigned byte.
- A reader **ignores bytes after the last field it knows**, so a later version can append fields.
- A payload over its channel's size limit, or one that doesn't decode, is **ignored whole**: no partial use, no error
  shown, and never a disconnect. A sender never sends an invalid payload.

## 2. Messages

| Channel | Way | Body | Limit |
|---|---|---|---|
| `chatrooms:hello` | client to server | VarInt min version, VarInt max version | 32 bytes |
| `chatrooms:rooms` | server to client | VarInt version; VarInt n (0-16); n × (String id, String label, String kind, Byte flags); String send room | 4096 bytes |
| `chatrooms:select` | client to server | String room id | 64 bytes |
| `chatrooms:tag` | server to client | VarInt n (1-4); n × String room id | 256 bytes |
| `chatrooms:filter` | server to client | Byte flags (any bytes after it are ignored) | 16 bytes |
| `chatrooms:mentions` | server to client | Byte flags (any bytes after it are ignored) | 16 bytes |

### Fields

A value outside its field's rules makes the whole payload invalid (section 1).

- **Room id**: matches `^[a-z0-9][a-z0-9._-]{0,47}$` (at most 48 bytes). Opaque: a client never reads meaning into one.
  It's compared byte for byte.
- **Label**: what the tab shows. Plain text, 1 to 24 characters (code points), at most 96 bytes. The client takes out
  each `§` with the character after it (a format code) and any control characters, and shows the rest as literal text,
  never as a formatted component.
- **Kind**: at most 16 bytes; one of `events`, `world`, `near`, `network`, `private`, `group`, `party`. A client treats
  any other value as `other`. (`party` came after the first clients; an older client reads it as `other`, section 7.)
  Kinds are hints for icons and for picking a tab after a switch (section 4); they never change which lines show.
- **Flags**: bit 1 (value 1) sendable: the player can type into it. Bit 2 (value 2) counts unread. Bit 3 (value 4) hidden
  by default: the client starts it collapsed. A client ignores bits it doesn't know.
- **Send room**: where the player's typing goes now. Either the id of a listed room with the sendable flag, or the empty
  string: typing isn't routed by rooms.
- **Version**: in hello, the lowest and highest the client speaks (each 1 to 255, min not over max). In rooms, the
  version the server chose, from the client's range.

### filter

The server's chat filter for this player, so the client can offer it in its settings. It needs no version change: a
client that doesn't know it ignores it, as any unknown channel.

- **Flags**: bit 1 (value 1) the filter is off for this player. Bit 2 (value 2) they may turn it off (never for a child
  account). A client ignores bits it doesn't know, and any bytes after the first. An empty body, or one over 16 bytes,
  is ignored whole.
- **Reading it**: the filter is off only when both bits are set. A stored off on an account that can't change it (value
  1) counts as on, as the server treats it. So 0 is on and can't be changed, 2 is on and may be turned off, 3 is off
  and may be changed, and 1 is on and can't be changed.
- **When**: after every hello the server accepts, once it knows the setting, and after every `/chat filter on`, `off`
  or `status` answer. Never to a client that hasn't sent hello.
- **Changing it**: the client runs the command `/chat filter on` or `/chat filter off` for the player. There's no
  message for it. The server answers with filter again. A client shows no filter setting until a server has sent filter,
  and forgets it at every server switch and disconnect.

### mentions

The player's mention settings, so the client can offer them in its settings: whether "@TheirName" in game chat pings
their Discord, and whether a mention highlights their name in game, with a sound. Like filter, it needs no version
change.

- **Flags**: bit 1 (value 1) Discord pings are on. Bit 2 (value 2) the in-game highlight is on. Bit 3 (value 4) they may
  change these (never a camera or child account, whose settings are the member's). A client ignores bits it doesn't
  know, and any bytes after the first. An empty body, or one over 16 bytes, is ignored whole.
- **When**: after every hello the server accepts, once it has read the settings, and after every `/mentions discord` or
  `/mentions game` `on`, `off` or `status` answer. The server reads them again at each hello, since they can also be
  changed outside the game. After any `/mentions` call that gets no settings back (a refused change, a change the
  server couldn't complete, or a `status` whose read failed), it sends the settings it last knew again, if it has any,
  so the client's toggle goes back. Never to a client that hasn't sent hello. When the server can't read them at hello,
  or the account may not see them, it sends nothing.
- **Changing them**: the client runs `/mentions discord on` or `off`, or `/mentions game on` or `off`, for the player.
  There's no message for it. The server answers with mentions again. A client shows no mention settings until a server
  has sent mentions, and forgets them at every server switch and disconnect.

### The messages in order

1. **hello.** The client sends it each time it enters play, including after every server switch behind a proxy. The
   server picks the highest version both speak. If there's none, it sends nothing more, and the client stays on vanilla
   chat.
2. **rooms.** The server sends it after each hello it accepts, and whenever the list or the send room changes. It's
   authoritative: the client replaces what it had. The list order is the tab order. The same id never appears twice;
   a list that repeats one is invalid.
3. **select.** The client sends it when the player picks a sendable tab. The server checks the id is listed and
   sendable, stores it as the send room, and answers with rooms. A well-formed id that isn't listed or isn't sendable
   changes nothing, and the server still answers rooms, so the client shows the truth. An invalid select, or one sent
   before an accepted hello, is ignored with no answer. The client's own tabs (All, below) send nothing.
4. **tag.** The server sends it immediately before a system chat line, in the same flush, with nothing between them. It
   names the rooms that line belongs to. A line in more than 4 rooms is tagged with its first 4, in the list's order.
   - The client keeps it as the **pending tag** and pairs it with the next non-overlay system chat message it handles.
   - It takes the pending tag at the start of handling that message, before anything can drop the line (a blocked
     sender, chat settings), so a dropped line never leaves a stale tag.
   - A newer tag replaces a pending one. Overlay (action bar) messages never take a tag. A server never tags one.

## 3. What the client shows

- **All** is the client's own first tab. It isn't a room and is never sent. It shows every line.
- A tagged line shows in All and in each listed room it names. A room id the list doesn't have shows it in All only.
- An **untagged line shows in every tab**, so command replies, server notices and anything a server doesn't sort are
  never hidden.
- **Unread**: a tagged line adds one to each room it names that has the unread flag and isn't the active tab. The count
  stays on the client, shows up to 99 (then "99+"), and clears when the tab is opened.
- Without a rooms message there are no tabs and chat is vanilla.

## 4. Server switches

A switch behind a proxy starts a new play phase in the same session: the client sends hello again. After every switch
the server sends a fresh rooms list to a session with an accepted hello, even if that switch's hello was ignored for
rate, so a quick switcher is never left without tabs. Room state belongs to the session. If the active tab's id isn't in the new list, the client picks the first listed room of
the same kind; failing that, All. Unread counts of rooms that are gone are dropped.

## 5. What a server must do

These hold for any server that speaks the protocol.

- **Silent to the silent.** A session that never sent an accepted hello gets byte-identical packets whether rooms are on
  or off. Its lines are never decoded or classified for it.
- **A tag and its line are one write.** Both go out together, under the connection's write lock, and where a proxy
  queues messages for a player between servers, the pair is queued as one entry, so no flush can orphan a tag.
- **Only the server speaks for rooms.** A proxy drops every `chatrooms:*` payload a backend sends, in every phase
  (configuration as well as play), so no backend can forge a list or a tag. It also drops `chatrooms:*` a client sends
  outside play.
- **Rate.** At most 5 hellos and 10 selects per session in any 10 seconds; the rest are ignored. Invalid and ignored
  payloads count toward the rate.
- **Vanish and privacy.** A tag goes only with a line its recipient already gets, and payloads carry room ids, labels
  and versions only: no UUIDs, names, member lists, counts, positions or staff state. Any later member list or join
  event must use the same vanish filter as the rest of the server.
- A backend plugin can make any line look like an event (a death's translate key, say). The worst it does is put that
  line in the Events tab.

## 6. What a client must do

- Never run a command, open a link, or build chat from a server's string. A tab click sends select with the server's id,
  nothing else.
- Treat every payload as untrusted: copy the raw body (at most the channel's limit) and parse it later, inside a guard.
  A codec that throws can disconnect a player, so it mustn't.
- Save nothing but its own settings: no chat text, no room lists.

## 7. Later versions

A version appends fields (old readers ignore them) or changes meaning; a change of meaning needs a new version number,
which hello negotiates. New kinds and flags need no new version: old clients read them as `other` and ignore the bits.

## 8. Test vectors

Bodies only (the channel id is the payload's).

| Message | Bytes | Body (hex) |
|---|---|---|
| hello, versions 1 to 1 | 2 | `01 01` |
| hello, versions 1 to 200 (a two-byte VarInt) | 3 | `01 c8 01` |
| rooms v1: `events` "Events" events 0; `world.lobby` "This World" world 2; `network` "Network" network 3; send `network` | 87 | `01 03 06 65 76 65 6e 74 73 06 45 76 65 6e 74 73 06 65 76 65 6e 74 73 00 0b 77 6f 72 6c 64 2e 6c 6f 62 62 79 0a 54 68 69 73 20 57 6f 72 6c 64 05 77 6f 72 6c 64 02 07 6e 65 74 77 6f 72 6b 07 4e 65 74 77 6f 72 6b 07 6e 65 74 77 6f 72 6b 03 07 6e 65 74 77 6f 72 6b` |
| select `network` | 8 | `07 6e 65 74 77 6f 72 6b` |
| tag `network`, `world.lobby` | 21 | `02 07 6e 65 74 77 6f 72 6b 0b 77 6f 72 6c 64 2e 6c 6f 62 62 79` |
| rooms v1, no rooms, no send room | 3 | `01 00 00` |

Invalid, each ignored whole: a tag with n = 0 or 5; a kind over 16 bytes; a rooms list with 17 rooms or a repeated id; a room id with a capital
letter or over 48 bytes; a label of 25 characters; a send room that isn't listed or isn't sendable; hello with min over
max, or with min 0.

## 9. FusionCraft's rooms (informative)

How FusionCraft's network uses version 1; not part of the protocol. In tab order:

- `events` (Events, not sendable, no unread count): server lines whose root translate key is a join, leave, death or
  advancement.
- `world.<group>` (This World, sendable): chat from the player's own server group, while they're on one. The id carries
  the group, so old lines don't mix in after a switch.
- A `near` room (Near You, sendable), only on worlds set up for it: chat from players close by.
- `network` (Network, sendable, the default send room): all network chat, Discord included.
- `private` (Private, kind `private`): every whisper, since a room id never carries a player's name (section 5).
- `party` (Party, kind `party`): the player's party, while they're in one.
- `group.<name>` (kind `group`): one per chat group the player is in, its name in lower case.
- Notices, command replies and plugin output stay untagged.
- `/room` (alias `/ch`) does the same for vanilla players by command: list, send to, hide and show rooms.
