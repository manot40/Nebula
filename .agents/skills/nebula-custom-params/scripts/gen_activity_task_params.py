#!/usr/bin/env python3
"""Generate src/main/resources/defs/ActivityTaskParam.json.

ActivityTask.json doesn't say which level, story or item a mission targets, only its
text does. This matches the zh_CN text (more consistent than en_US) against the names
of levels/stories/items that belong to the same event. Rerun after a client data update.
"""

import json
import re
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]
OUTPUT = ROOT / "src/main/resources/defs/ActivityTaskParam.json"

# QuestCondition ids
ITEM_CONDS = (48, 49)
LEVEL_CONDS = (109, 110)
CLEAR_COUNT_COND = 113
STORY_COND = 124

LEVELS_ACTIVITY_TYPE = 9


def load(path):
    return json.loads((ROOT / "resources" / path).read_text(encoding="utf-8"))


def norm(text):
    return re.sub(r"[\W_]+", "", unicodedata.normalize("NFKC", text or "")).lower()


def main():
    tables = {n: load(f"bin/{n}.json") for n in
              ("Activity", "ActivityTask", "ActivityTaskGroup", "ActivityLevelsLevel", "ActivityStory", "Item")}
    text = {n: load(f"language/zh_CN/{n}.json") for n in
            ("ActivityTask", "ActivityLevelsLevel", "ActivityStory", "Item")}

    def names(table, key, keep):
        return [(row["Id"], norm(text[table].get(row.get(key)))) for row in tables[table].values() if keep(row)]

    result, unmatched, seen = [], [], {}

    for task in tables["ActivityTask"].values():
        cond = task["CompleteCond"]
        activity = tables["ActivityTaskGroup"][str(task["ActivityTaskGroupId"])]["ActivityId"]
        event = activity // 100  # Activities of the same event share this prefix

        if cond == CLEAR_COUNT_COND:
            matches = [a["Id"] for a in tables["Activity"].values()
                       if a["ActivityType"] == LEVELS_ACTIVITY_TYPE and a["Id"] // 100 == event]
        else:
            if cond in ITEM_CONDS:
                names_list = names("Item", "Title", lambda r: 73000 <= r["Id"] < 74000)
            elif cond in LEVEL_CONDS:
                names_list = names("ActivityLevelsLevel", "Name", lambda r: r["ActivityId"] // 100 == event)
            elif cond == STORY_COND:
                names_list = names("ActivityStory", "Title", lambda r: r["ChapterId"] == event)
            else:
                continue  # Condition isn't supported by the server yet

            desc = norm(text["ActivityTask"].get(task["Desc"]))
            found = [(i, n) for i, n in names_list if n and n in desc]
            # Longest name wins, so "Stage II" isn't matched by "Stage I"
            longest = max((len(n) for _, n in found), default=0)
            matches = [i for i, n in found if len(n) == longest]

        if len(matches) != 1:
            unmatched.append((task["Id"], cond, text["ActivityTask"].get(task["Desc"])))
            continue

        # Two level/story missions of one event should never share a target
        if cond in LEVEL_CONDS or cond == STORY_COND:
            key = (activity, cond, matches[0])
            if key in seen:
                sys.exit(f"Tasks {seen[key]} and {task['Id']} both matched {matches[0]}")
            seen[key] = task["Id"]

        result.append({"Id": task["Id"], "Param": matches[0]})

    lines = ",\n".join("  " + json.dumps(r) for r in result)
    OUTPUT.write_text(f"[\n{lines}\n]\n", encoding="utf-8", newline="\n")

    print(f"Wrote {len(result)} params to {OUTPUT.relative_to(ROOT)}")
    for entry in unmatched:
        print("  Unmatched:", *entry)


if __name__ == "__main__":
    main()
