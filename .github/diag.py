"""Only for one look, not to be merged: what the main thread waits for when it draws no frame for a second."""
import re, sys
sys.path.insert(0, ".github/scripts")
sys.argv = ["athlete3d.py", "diag", "release-apk/app-release-test.apk", "quick"]
from phone import adb
adb("root"); adb("wait-for-device")
adb("push", ".github/watch.sh", "/data/local/tmp/watch.sh")
adb("shell", "nohup sh /data/local/tmp/watch.sh > /data/local/tmp/watch.log 2>&1 &")
try: exec(compile(open(".github/scripts/athlete3d.py").read(), "athlete3d.py", "exec"))
finally:
    get = lambda f: adb("exec-out", "cat", f"/data/local/tmp/{f}", timeout=120).decode("utf-8", "replace")
    events = []
    for line in get("log.txt").splitlines():
        m = re.match(r"\s*(\d+\.\d+)\s+(.*)", line)
        if m and ("Skipped" in line or "Avatar3D" in line or "ANR" in line): events.append((float(m[1]), "LOG " + m[2][:150]))
    short = lambda r: re.sub(r"\s+#(\d+) pc [0-9a-f]+\s+", r"#\1 ", r)[:200]
    for part in re.split(r"(?m)^@@ (?=\d)", get("watch.log"))[1:]:
        head, _, body = part.partition("\n")
        t, pid, call = head.split()[:3]
        end = re.search(r"@@ end (\S+)", body)
        out = [f"DUMP syscall {call}, took {float(end[1]) - float(t):.1f} s" if end else f"DUMP syscall {call}"]
        for th in re.split(r'\n(?=")', body):
            first, *rows = th.split("\n")
            if f"sysTid={pid} " in first + " " or f"sysTid={pid}\n" in th: out += ["  main"] + ["    " + short(r) for r in rows[:28] if r.strip()]
            elif re.match(r'"(RenderThread|FEngine|Shader|GLThread|hwuiTask0)', first): out += ["  " + first[:50]] + ["    " + short(r) for r in rows[:10] if r.strip()]
        events.append((float(t), "\n".join(out)))
    zero = min((t for t, _ in events), default=0)
    print("===== what the main thread waited for")
    for t, text in sorted(events, key=lambda e: e[0]): print(f"{t - zero:7.1f} {text}")
