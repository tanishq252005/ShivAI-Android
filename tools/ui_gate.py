"""Classify the actual emulator UI, never waive a missing recorder control."""
import re
import sys
import xml.etree.ElementTree as ET

def center(node):
    m = re.fullmatch(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds", ""))
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    if x2 <= x1 or y2 <= y1:
        return None
    return ((x1 + x2) // 2, (y1 + y2) // 2)

def classify(root):
    nodes = list(root.iter("node"))
    titles = [n.get("text", "").replace("’", "'") for n in nodes
              if n.get("resource-id") == "android:id/alertTitle" and n.get("package") == "android"]
    # Only recover the unrelated Android System UI overlay. An app ANR is a
    # genuine test failure, and no arbitrary button or permission is tapped.
    if "System UI isn't responding" in titles:
        for n in nodes:
            if (n.get("package") == "android" and n.get("resource-id") == "android:id/aerr_wait"
                    and n.get("text") == "Wait" and n.get("enabled") == "true"
                    and n.get("clickable") == "true" and center(n)):
                return "SYSTEM_UI_WAIT %d %d" % center(n)
        return "SYSTEM_UI_ANR_NO_WAIT"
    if any("isn't responding" in t or "keeps stopping" in t for t in titles):
        return "APP_OR_OTHER_ANR"
    for n in nodes:
        if (n.get("package") == "com.shivai.memory.preview"
                and n.get("resource-id", "").endswith("/recorder_start")
                and "Start recording" in (n.get("text"), n.get("content-desc")) and n.get("clickable") == "true"
                and n.get("enabled") == "true" and center(n)):
            return "RECORDER_READY"
    return "NOT_READY"

if __name__ == "__main__":
    print(classify(ET.parse(sys.argv[1]).getroot()))
