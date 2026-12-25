---
name: nebula-client-extraction
description: >-
  Use when resources/bin or resources/language may be stale, missing a table, or need regenerating after a game patch; when handler work needs to know what the Stella Sora client sends, when it sends it, or how it uses a response; or when dealing with data.arcx, lua.arcx, encrypted client files, client Lua, or third-party StellaSoraData dumps.
---

# Extracting Data From the Stella Sora Client

An installed, patched client already contains every table, translation and Lua script. `ClientExtract.java` reads them offline, needs only JDK 21, and never writes to the client. Use it instead of the CDN, a public dump, or new decryption code.

To query JSON already in `resources/`, use `nebula-data-extraction`. For opcodes, protos and packet logs, use `nebula-packet-re`.

## Setup

Run from the repo root. The tool finds the client from the game's own log:

```bash
X=.agents/skills/nebula-client-extraction/scripts/ClientExtract.java
java $X info      # client folder, game version, data version: quote both versions in your findings
```

If detection fails, ask the user for the folder containing `StellaSora.exe` and pass `--client <folder>`. Drive-wide searches take minutes. The versions come from `prefs.dat` and are only as new as the last patch, so if currency matters, ask the user to launch the game once first.

Decompiling Lua also needs [unluac](https://github.com/MakoStar/unluac) (MIT), built once outside the repo:

```bash
git clone https://github.com/MakoStar/unluac "$TMP/unluac" && cd "$TMP/unluac"
git checkout 744c8149d93f7739f17b7f0f506822fb93ba7193
javac -nowarn -d classes $(find src -name '*.java')   # then pass --unluac "$TMP/unluac/classes"
```

## Quick reference

| Goal | Command |
| :--- | :--- |
| Is `resources/bin` current? | `java $X tables all --compare resources/bin` |
| Export tables | `java $X tables EnergyBuy ActivityTask --out <dir>` (or `all`) |
| Export translations | `java $X text en_US/Item --out <dir>` (or `all`) |
| Which scripts mention something? | `java $X lua-find '<regex>'` |
| Read scripts | `java $X lua '<path regex>' --out <dir> --unluac <classes>` |

Table text fields are translation keys such as `ActivityTask.100030101.1`; export the matching `text` file to read them. `lua-find` ignores case and shows up to six matches per script, then `+N more`.

`--out` overwrites matching files, so use a scratch folder. Write into `resources/` only when the user asked for an update, and run `--compare` first.

## Tracing a request through the client

1. `lua-find '^<name>_req$'` finds the sender, usually a `*Data.lua` or `Player*Data.lua` class. Decompile it.
2. `lua-find '<sender function name>'` finds its callers, usually `*Ctrl.lua` UI scripts. Decompile **every** caller. The sender shows the field names; only the callers show the trigger and special values, and callers can differ.
3. Read the success callback, and the ack's handler in `GameCore/Network/HttpNetHandler*.lua` if it has one.
4. For each value the client keeps, `lua-find` the field or its setter to find everything else that writes it: a `*_notify` (often named differently from the request), login data, a daily reset. The server must keep those consistent.
5. Look up opcode-to-message mappings in `GameCore/Network/NetMsgId.lua`.

Chained `NextPackage` messages are processed **before** the request's success callback, so notifies queued with `player.addNextPackage(...)` are already applied when the UI refreshes.

Example: `activity_task_reward_receive_req`. The sender only shows `QuestId = nActivityTaskId`. Most event screens pass `0` with the current group and tab, while `ActivityTaskCtrl_01.lua` passes a real ID, so the handler must support both.

Report the script path, the quoted lines and the version from `info`. Client code proves what the client sends and reads. It does not prove server-side rules such as validation, drop weights or limits, so label those as inferred.

## Common mistakes

| Mistake | Instead |
| :--- | :--- |
| Citing a public Lua or JSON dump | Dumps can be months old. Extract from the installed client. |
| "No callers found" in a dump | Dumps can be incomplete. Search the installed client with `lua-find`. |
| Treating a table missing from the client as a tool failure | The table may have been removed. `tables all --compare` lists files that exist only in `resources/bin`. |
| Committing extracted tables or decompiled Lua | They are copyrighted game files. Keep them in a scratch folder or gitignored `resources/`. |

If the tool says the client format or key has changed, the game was updated. Compare the header constants in `ClientExtract.java` with [NebulaProtoGen](https://github.com/Hiro420/NebulaProtoGen)'s `ArcxExtract.cs` before reverse-engineering anything yourself.
