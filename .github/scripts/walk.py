#!/usr/bin/env python3
"""Uses the debug build like a person would, one feature after the other, and reports every one that doesn't work.

  walk.py features   registration, body, look, days, going on after Android closed the app, duels, events, matches, plans
  walk.py features2  map, club, friends, weekly challenge, videos, library, own circuits, counting, Free Flow, Next Move, Kairo, passport
  walk.py looks      the main screens in the Day theme and with large text, what a screen reader would say, and on tablets
  walk.py phones     the main screens, registration and a workout on phones of every size, a folding phone and a tablet
  walk.py versions   the same way through the app, for the oldest and the newest Android
"""
import base64
import glob
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import time

from phone import PKG, Missing, adb, bounds, clear_other_apps, enter_name, find, nodes, running, screen, seed, shot, stop, swipe, tap, texts, tree

problems = []
TABS = ["Home", "Train", "Compete", "Skills", "Hub"]


def open_route(route, timescale=None, wait=9):
    stop()
    adb("shell", "run-as", PKG, "rm", "-f", "files/session.json", "files/session.json.bak", "files/draft.json", "files/draft.json.bak")  # or the app goes on with the workout or test of the check before
    extra = ["--ef", "timescale", str(timescale)] if timescale else []
    adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--es", "route", route, "--ez", "plain_athletes", "true", *extra)
    time.sleep(wait)
    clear_other_apps()


def back(wait=2):
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(wait)


def type_text(text):
    adb("shell", "input", "text", text)
    time.sleep(1)


def expect(*starts):
    """One of these texts must be on the screen."""
    seen = texts()
    if not any(t.startswith(s) or f", {s}" in t for t in seen for s in starts):
        raise Missing(f"expected {' / '.join(starts)}, on screen: {seen[:14]}")


def reach(words):
    """Scrolls down until a text with these words is on the screen. Capitals don't matter: headings are shown in capitals."""
    for _ in range(18):
        if any(words.lower() in t.lower() for t in texts()):
            return
        swipe(0.71, 0.4, 1200)
        time.sleep(1.2)
    raise Missing(f"no {words} on the page: {texts()[:14]}")


def check(name, steps):
    """Runs one feature and keeps going after a problem, so that one run shows all of them."""
    adb("logcat", "-c")
    try:
        steps()
        error = None if running() else "the app is not running any more"
    except (Missing, subprocess.TimeoutExpired) as e:
        error = str(e)
    log = adb("logcat", "-d").decode("utf-8", "replace")
    crash = re.search(r"FATAL EXCEPTION.*(?:\n.*AndroidRuntime.*){0,14}", log)
    if crash and PKG in crash.group(0):
        error = f"{error or 'crash'}\n{crash.group(0)}"
    # Crashes in native code (camera model, 3D) and apps ended by Android leave no FATAL EXCEPTION.
    ended = [line for line in log.splitlines() if re.search(rf"Fatal signal|ANR in {PKG}|Process {PKG} .*has died|F DEBUG +: +(#0[0-9]|Abort|signal)", line)]
    if error and ended:
        error += "\n" + "\n".join(ended[:16])
    if error:
        shot(f"walk_problem_{re.sub('[^a-z]+', '_', name.lower())}")
        problems.append(f"{name}: {error}")
    print(("PROBLEM " if error else "ok      ") + name + (f": {error}" if error else ""), flush=True)


def count_reps():
    """Start, a few taps on the big button, Stop, Confirm. A hold has one button: STOP."""
    hold = tap("Start hold", "Start") == "Start hold"
    x, y = next(((x, y) for t, x, y in nodes() if t.startswith("STOP" if hold else "TAP")), (540, 1300))
    for _ in range(1 if hold else 12):
        adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1)
    if not find("Confirm"):
        tap("Stop")
    tap("Confirm")


def base36(n):
    digits = "0123456789abcdefghijklmnopqrstuvwxyz"
    return base36(n // 36) + digits[n % 36] if n >= 36 else digits[n]


class OtherPhone:
    """A phone with its own key, which signs links as LinkSeal does."""
    def __init__(self):
        self.pem = os.path.join(tempfile.mkdtemp(), "key.pem")
        subprocess.run(["openssl", "ecparam", "-name", "prime256v1", "-genkey", "-noout", "-out", self.pem], check=True)
        der = subprocess.run(["openssl", "ec", "-in", self.pem, "-pubout", "-outform", "DER"], check=True, capture_output=True).stdout
        self.key = self.text(der[27:])  # the first 27 bytes are the same for every key

    @staticmethod
    def text(raw):
        return base64.urlsafe_b64encode(raw).decode().rstrip("=")

    def seal(self, link):
        signed = f"{link}&y={self.key}"
        return signed + "&z=" + self.text(subprocess.run(["openssl", "dgst", "-sha256", "-sign", self.pem], input=signed.encode(), check=True, capture_output=True).stdout)


def fnv(text):
    h = 0x811C9DC5
    for ch in text:
        h = ((h ^ ord(ch)) * 0x01000193) & 0xFFFFFFFF
    return h


def signed_event(phone, value, sent):
    """An event that [phone] organizes, with its ranking. The id is made from what the event is and from the phone."""
    start, end = sent // 86400 * 86400, sent // 86400 * 86400 + 7 * 86400
    made = "\n".join(["Harbour cup", "PUSH_UPS", "Lina", str(start), str(end), "", "", phone.key])
    query = (f"i={hashlib.sha256(made.encode()).hexdigest()[:16]}&n=Harbour%20cup&t=PUSH_UPS&o=Lina&s={base36(start)}&e={base36(end)}"
             f"&r=omar1.{value}.{base36(sent)}.1.Omar&m=1&b=&g={phone.key}&u=lina1&x={base36(sent)}")
    return f"esf://event?{query}&k={base36(fnv('esf-event|' + query) >> 8)}"


def event_link():
    """An event of another athlete with a result in it, signed as OwnEvents.link does."""
    now = int(time.time())
    query = (f"i=walk1&n=Beach%20battle&t=PUSH_UPS&o=Sara&s={base36(now - 3600)}&e={base36(now - 3600 + 7 * 86400)}"
             f"&r=sara1.31.{base36(now - 600)}.1.Sara&m=1&b=&p=Casablanca%20beach")
    return f"esf://event?{query}&k={base36(fnv('esf-event|' + query) >> 8)}"


def features(second=False):
    """Two halves, on two emulators: together they take longer than GitHub gives one job."""
    def duel():
        open_route("compete")
        shot("walk_ranking")
        tap("#1", "#2")
        shot("walk_duel")
        for _ in range(3):
            tap("More", wait=0.3)
        tap("Submit")
        shot("walk_duel_result")
        expect("Victory", "Defeat", "Draw")
        tap("OK")
        expect("Elo ranking")

    def event():
        open_route("compete")
        tap("Events")
        shot("walk_events")
        tap("Enter the bracket")
        shot("walk_event_bracket")
        tap("Play the quarter-final live")
        count_reps()
        if any("TEST 2 OF 2" in t for t in texts()):  # the first event of some weeks is Hybrid Gauntlet, with two tests
            count_reps()
        shot("walk_event_result")
        expect("Victory", "Knocked out")
        tap("OK")

    def event_back():
        open_route("compete")
        tap("Events")
        tap("View bracket", "Continue: Semi-final", "Continue: Quarter-final", "Enter the bracket")
        back()
        expect("This week's battles")

    def world():
        open_route("compete")
        tap("World")
        shot("walk_world")
        hit = next(((x, y) for t, x, y in nodes() if " · tap to attempt" in t or t.startswith("WR ")), None)
        if not hit:
            raise Missing(f"no record to open: {texts()[:14]}")
        adb("shell", "input", "tap", str(hit[0]), str(hit[1]))
        time.sleep(2)
        shot("walk_world_record")
        back()
        expect("PLANET SCORE")

    def open_link(link):
        # Quoted for the phone's own shell, or the & would cut the link.
        adb("shell", f"am start -n {PKG}/.MainActivity -a android.intent.action.VIEW -d '{link}'")
        time.sleep(4)  # the app takes the link after the command is done

    def club():
        now = int(time.time())
        def board(code, name, member, score):
            sent = base36(now // 60 - 10)
            return f"esf://club?c={code}&n={name}&b={sent}&m=walk{member.lower()}!{member}!2!1480!{(now // 86400 + 3) // 7}!{score}!4!{sent}"
        open_route("hub_crew")
        tap("Club name")
        type_text("Bar%sWolves")
        back()  # the keyboard
        shot("walk_club_start")
        tap("Create the club")
        expect("Invite or send the board")
        code = next((t.split("CODE ")[1][:6] for t in texts() if "CODE " in t), None)  # the line above the title is in capitals
        if not code:
            raise Missing(f"no club code: {texts()[:14]}")
        # A member's message for the same club: no question, the board grows.
        open_link(board(code, "Bar%20Wolves", "Mina", 42))
        expect("The board is up to date")
        expect("Mina")
        shot("walk_club")
        tap("Invite or send the board")
        shot("walk_club_send")
        back()
        # Another club asks first.
        open_link(board("ABC234", "Night%20Owls", "Karim", 30))
        expect("Join Night Owls?")
        shot("walk_club_ask")
        tap("Not now")
        expect("Bar Wolves")

    def friends():
        now = int(time.time())
        def news(name, item, sent):
            return f"esf://friend?i=walkfriend1&n={name}&t=2&e=1480&d=12&w={(now // 86400 + 3) // 7}.42&s={base36(sent // 60)}&a=0!{base36(sent // 60)}!100!80!{item}"
        open_route("hub_friends")
        expect("Send my news")
        open_link(news("Youssef", "Iron%20ladder", now - 7200))
        expect("Follow Youssef?")
        shot("walk_friends_ask")
        tap("Follow")
        expect("You follow Youssef now")
        open_link(news("Youssef", "Night%20pull", now - 600))
        expect("Youssef's news is up to date")
        expect("Youssef trained Night pull")
        shot("walk_friends")
        tap("Send my news")
        shot("walk_friends_send")
        back()
        expect("Friends")
        for _ in range(12):
            if find("Open"):
                break
            swipe(0.71, 0.375)
            time.sleep(1.5)
        shot("walk_friends_list")
        tap("Open", tries=20)
        expect("YOUSSEF AND YOU")  # headers are written in capitals
        shot("walk_friend_page")

    def real_people():
        """A friend's result comes onto the board in Compete, and the made-up rivals are called what they are."""
        now = int(time.time())
        open_link(f"esf://friend?i=walkfriend3&n=Nora&t=2&e=1520&d=12&w={(now // 86400 + 3) // 7}.57&s={base36(now // 60 - 30)}&a=")
        expect("Follow Nora?")
        tap("Follow")
        expect("You follow Nora now")
        open_route("compete_people")
        expect("Real people")
        expect("Nora")
        expect("57 ")
        expect("Not signed")
        shot("walk_real_people")
        tap("Elo")
        expect("Elo 1520")
        tap("Judged")
        shot("walk_real_judged")
        # Only looks: joining from here would leave made-up athletes on the real board.
        tap("Worldwide", wait=8)
        expect("🌍 This month, worldwide")
        print("        the board says", [t for t in texts() if "Nobody yet" in t or "board" in t][:4], flush=True)
        shot("walk_real_world")
        reach("Join the board")
        shot("walk_real_world_join")
        for _ in range(3):
            swipe(0.4, 0.8)
        time.sleep(1.5)
        tap("Ranking")
        expect("YOU AND YOUR TRAINING PARTNERS")
        open_route("compete_people")
        tap("🤝 Friends")
        expect("Send my news")
        back()
        expect("Nora")  # the page is still where it was scrolled to, so its title may be above the screen

    def signed_links():
        """The same friend from another phone, a changed link, and a ranking that isn't the organizer's."""
        now = int(time.time())
        youssef, thief = OtherPhone(), OtherPhone()
        def news(sent, elo=1480):
            return f"esf://friend?i=walkfriend2&n=Yassin&t=2&e={elo}&d=12&w={(now // 86400 + 3) // 7}.42&s={base36(sent // 60)}&a="
        open_route("hub_friends")
        open_link(youssef.seal(news(now - 7200)))
        expect("Follow Yassin?")
        if any("isn't signed" in t for t in texts()):
            raise Missing(f"a signed message is called unsigned: {texts()[:14]}")
        tap("Follow")
        expect("You follow Yassin now")
        open_link(thief.seal(news(now - 3600, 3999)))
        expect("Is this really Yassin?")
        shot("walk_other_phone")
        tap("No")
        open_link(youssef.seal(news(now - 1800)))
        expect("Yassin's news is up to date")
        open_link(youssef.seal(news(now - 600)).replace("e=1480", "e=3999"))
        expect("Not added")
        shot("walk_changed_link")
        tap("OK")
        # An event of Lina's: her ranking is taken, the thief's is not.
        open_link(youssef.seal(signed_event(youssef, 31, now - 600)))
        expect("Harbour cup")
        expect("Omar")
        open_link(thief.seal(signed_event(youssef, 99, now - 300)))
        expect("Not added")
        shot("walk_not_the_organizer")
        tap("OK")
        expect("31 reps")

    def own_events():
        open_route("hub_events")
        tap("Event name")
        type_text("Gym%snight")
        back()  # the keyboard
        tap("Create event")
        expect("No results yet")
        tap("Do the test")
        count_reps()
        expect("RANKING")
        if not any("(you)" in t for t in texts()):
            raise Missing(f"my result is not in the ranking: {texts()[:14]}")
        shot("walk_own_event")
        # A friend's message, opened as a link: same event format, another athlete.
        adb("shell", f"am start -n {PKG}/.MainActivity -a android.intent.action.VIEW -d '{event_link()}'")
        time.sleep(4)
        shot("walk_own_event_link")
        expect("Sara")
        expect("📍 Casablanca beach")
        back()
        expect("Your events")
        shot("walk_own_events")

    def sponsors():
        open_route("hub_events")
        tap("Event name")
        type_text("Sponsor%sday")
        back()  # the keyboard
        tap("Create event")
        tap("Add a sponsor", tries=20)
        for field, words in (("Sponsor's name", "Example%sShop"), ("What for", "Prizes"), ("Amount, empty for goods", "1500")):
            tap(field, tries=20)
            type_text(words)
            back()  # the keyboard
        tap("Write it down", tries=20)
        expect("Given: 1 500 MAD")
        shot("walk_sponsors")
        back()
        expect("Sponsored by Example Shop")
        shot("walk_sponsored_event")
        tap("Add a live video", tries=20)
        tap("Video link")
        type_text("https://twitch.tv/example")
        back()  # the keyboard
        shot("walk_live_link")
        tap("Save")
        expect("Watch it live")

    def athlete_file():
        """Goal, one cost and the accounts, then the PDF in Android's share sheet."""
        open_route("hub_project")
        expect("Your athlete file")
        shot("walk_file")
        tap("Crow pose", "Wall handstand", "L-sit", "Pistol squat", "Muscle-up", "Front lever")
        for field, words in (("Rings, travel, a coach", "Rings"), ("Price", "400")):
            tap(field, tries=20)
            type_text(words)
            back()  # the keyboard
        tap("Add this cost", tries=20)
        tap("Open the accounts", tries=20)
        expect("Your accounts")
        back()
        expect("Your athlete file")
        tap("Share as a PDF", tries=30)
        shot("walk_file_share")
        back()
        shot("walk_file_ready")

    def event_judge():
        """The organizer's phone counts for athletes who don't have the app: a replayed athlete does 5 push-ups for each."""
        open_route("hub_events")
        tap("Event name")
        type_text("Judge%sday")
        back()  # the keyboard
        tap("Max push-ups")
        tap("Create event")
        tap("Judge everyone with this phone", tries=20)
        shot("walk_judge_empty")
        tap("Names of the athletes")
        type_text("Sara,Youssef,Lina")
        back()  # the keyboard
        tap("Add")
        expect("WAITING (3)", "Waiting (3)")
        shot("walk_judge_list")
        tap("Call Sara", tries=20)
        tap("Not here yet? Call Youssef first", tries=20)
        expect("Youssef")
        expect("Youssef, may the camera count you?")
        shot("walk_judge_consent")
        tap("Yes, use the camera", tries=20)
        if any(t.startswith("Allow camera") for t in texts()):
            shot("walk_judge_camera")
        tap("Replay: Clean reps", tries=20, wait=8)
        shot("walk_judge_live")
        for _ in range(15):
            if find("It counts, then show the ranking"):
                break
            time.sleep(3)
        shot("walk_judge_decision")
        expect("5 reps")
        tap("It counts, then show the ranking", tries=20)
        shot("walk_judge_ranking")
        expect("WAITING (2)", "Waiting (2)")
        expect("5 reps · ✓ judged")
        # The next one by hand.
        tap("Call Lina", tries=20)
        tap("No, count by tapping", tries=20)
        count_reps()
        shot("walk_judge_taps")

    def match():
        """A whole match on one phone: the passport's code is copied and pasted, one athlete is judged with a reason, and the signed result comes back."""
        open_route("hub_passport")
        tap("Stamp page")
        tap("Show my code", tries=20)
        shot("walk_match_passport")
        tap("Copy the code", tries=20)
        open_route("hub_arena")
        shot("walk_match_empty")
        tap("Create a match")
        tap("Match name")
        type_text("Park%scup")
        back()  # the keyboard
        tap("+ Set 1", tries=20)
        tap("Search a move or a muscle")
        type_text("pull-up")
        back()
        tap("Pull-up", tries=20)
        shot("walk_match_pick")
        expect("Pull-up")
        tap("Choose this exercise", tries=20)
        tap("Create match", tries=20)
        # Somebody else on this phone is asked before the camera looks at them.
        tap("Or a name, without the app", tries=20)
        type_text("Sara")
        back()
        tap("Add", tries=20)
        tap("Call Sara", tries=20)
        tap("Start", tries=20)
        expect("Sara, may the camera count you?")
        shot("walk_match_camera")
        tap("No, count another way", tries=20)
        expect("SET 1 OF 1")
        back()
        tap("Remove", tries=20)
        tap("Scan a passport", tries=20)
        tap("Paste a code I copied", tries=20)
        shot("walk_match_scan")
        expect("Kai is in the match")
        back()
        tap("Call Kai", tries=20)
        tap("Start", tries=20)
        shot("walk_match_turn")
        tap("Tap to count", tries=20)
        tap("Start", tries=20)
        x, y = next(((x, y) for t, x, y in nodes() if t.startswith("TAP")), (540, 1300))
        for _ in range(4):
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(1.5)
        tap("Stop")
        tap("To the decisions", tries=20)
        shot("walk_match_decide")
        expect("4 reps · Pull-up")
        # Refused without a reason, then approved: 4 reps of 2 points.
        tap("Reject", tries=20)
        expect("Say why it is rejected.")
        tap("Approve · 8", tries=20)
        shot("walk_match_ranking")
        tap("Close the match", tries=20)
        expect("🏁 This match is closed.")
        tap(next((t for t in texts() if t.startswith("Every decision (")), "Every decision"), tries=20)  # its number depends on what was decided
        shot("walk_match_log")
        expect("✓ The log is complete.")
        back()
        tap("Give result", tries=20)
        tap("Copy the code", tries=20)
        shot("walk_match_result")
        open_route("hub_arena")
        tap("Scan a code")
        tap("Paste a code I copied", tries=20)
        shot("walk_match_mine")
        expect("#1 of 1 · Park cup")
        expect("8 points · judged by your own phone")

    def plans():
        """The paid version: what is locked, a code from tools/unlock for another passport or changed is refused, the right one opens Ultra. The key is for tests only."""
        code = "ESF1/U/esf_ultra!4070908800!ESF-ATRS-NB7T!TEST%201!1798400000/MEQCIELWND2-sBaOurGzt6urG2XYjFbKEh9HMBibwFxUqrHIAiAzXF3F0PlxYYH9Eh_pStL_NyH3aXu9rsdsKskOXIRQfw"
        def type_code(words):
            """Long texts typed in one go can lose a key on a slow emulator: in pieces, and read again before it is used."""
            for start in range(0, len(words), 12):
                adb("shell", "input", "text", f"'{words[start:start + 12]}'")
                time.sleep(0.6)
            time.sleep(1)
            if words not in texts():
                raise Missing(f"the code was not typed as it is: {[t for t in texts() if t.startswith('ESF1')]}")

        stop()
        seed("try_selling", "1")
        try:
            open_route("hub_report")
            shot("walk_plans_locked")
            expect("This is part of ESF Ultra")
            tap("See the plans")
            shot("walk_plans_ultra")
            expect("Athlete report")
            tap("Free ✓")
            shot("walk_plans_free")
            tap("Unlock code", tries=20)
            type_code(code.replace("TEST", "FAKE"))
            back()  # the keyboard
            tap("Use the code", tries=20)
            swipe(0.71, 0.375)  # the answer stands under the button
            time.sleep(1.5)
            expect("This code is damaged or not from ESF.")
            shot("walk_plans_refused")
            open_route("hub_pro")
            tap("Unlock code", tries=20)
            type_code(code)
            back()
            tap("Use the code", tries=20)
            swipe(0.71, 0.375)
            time.sleep(1.5)
            shot("walk_plans_open")
            expect("Unlocked until")
            open_route("hub_report")  # after a new start
            shot("walk_report")
            expect("Share as PDF")
            tap("Share as PDF", tries=20, wait=6)
            shot("walk_report_share")
            clear_other_apps()
        finally:
            stop()
            adb("shell", "run-as", PKG, "rm", "-f", "files/try_selling")
            open_route("hub")  # check() wants the app running, now without the plans

    def near_you():
        open_route("hub_near")
        tap("City or area (optional)")
        type_text("Casablanca")
        back()  # the keyboard
        shot("walk_near")
        tap("Place name, or what you copied")
        type_text("Beach%sbars")
        back()
        tap("Save spot")
        expect("📍 Beach bars, Casablanca")
        shot("walk_near_spot")
        tap("Make an event here")
        tap("Event name")
        type_text("Bar%snight")
        back()
        tap("Create event")
        expect("📍 Beach bars, Casablanca")
        # The spot and the city are still there when Android closes the app.
        open_route("hub_near")
        expect("Casablanca")
        tap("Workout park", wait=6)
        shot("walk_near_map")
        back()  # from the map app, or from this screen when no app can open a map

    def world_map():
        # The emulator stands in Casablanca. The map itself comes from the internet, so its content is only photographed.
        adb("emu", "geo", "fix", "-7.6192", "33.5860")
        open_route("hub_map", wait=10)
        expect("Zoom in, type a city")
        shot("walk_map_world")
        adb("shell", "pm", "grant", PKG, "android.permission.ACCESS_COARSE_LOCATION")
        tap("Use my location", wait=30)
        for _ in range(6):  # the emulator is slow to tell where it is, then to draw the first tiles
            if find("Workout park") or find("No workout park"):
                break
            time.sleep(5)
        time.sleep(10)
        shot("walk_map_here")
        tap("City", wait=2)
        adb("shell", "input", "keyevent", "123")  # to the end of the text, then delete it
        for _ in range(12):
            adb("shell", "input", "keyevent", "67")
        type_text("Paris")
        back()
        tap("Go", wait=30)
        shot("walk_map_city")
        log = adb("logcat", "-d", "-s", "EsfMap").decode("utf-8", "replace")
        print("\n".join(f"        {line}" for line in log.splitlines() if "parks in" in line), flush=True)
        if not find("Workout park") and find("No workout park"):
            raise Missing("no park in Paris")
        if find("city list"):
            raise Missing("Paris is not in the city list")
        if find("Search this area in Google Maps"):
            tap("Search this area in Google Maps", wait=6)
            shot("walk_map_google")
            back()
        open_route("hub_near")
        tap("🗺 World map", wait=8)
        expect("World map")

    def weekly():
        open_route("hub_weekly")
        tap("Start")
        adb("shell", "cmd", "window", "user-rotation", "lock", "1")  # the phone falls over mid-set
        time.sleep(4)
        shot("walk_weekly_turned")
        adb("shell", "cmd", "window", "user-rotation", "lock", "0")
        time.sleep(4)
        shot("walk_weekly_running")
        if find("Start"):
            raise Missing("turning the phone threw away the running set")

    def record_video():
        # The camera permission has never been asked for here: the phone's camera app must still open.
        adb("shell", "pm", "revoke", PKG, "android.permission.CAMERA")
        open_route("hub_record")
        tap("Venue, city, country")
        type_text("Rabat")
        back()
        shot("walk_record")
        tap("Record video")
        if find("While using the app"):
            tap("While using the app")
        time.sleep(5)
        shot("walk_record_camera")
        if not running():
            raise Missing("the app closed instead of opening the camera")
        focus = adb("shell", "dumpsys", "window").decode("utf-8", "replace")
        focus = "".join(re.findall(r"mCurrentFocus.*", focus))
        if PKG in focus:
            raise Missing(f"the camera app did not open: {focus}")
        for _ in range(3):
            if find("Record video", "Uncut video") or PKG in "".join(re.findall(r"mCurrentFocus.*", adb("shell", "dumpsys", "window").decode("utf-8", "replace"))):
                break
            back()
        shot("walk_record_returned")
        if not any("Rabat" in t for t in texts()):
            swipe(0.29, 0.79)
            time.sleep(1)
            expect("Rabat")

    def big_timer():
        open_route("hub_record")
        tap("Big timer for the frame")
        shot("walk_big_timer")
        back()
        expect("OFFICIAL RECORD ATTEMPT", "Evidence pack", "3 · UNCUT VIDEO", "4 · TIMER AND LOG", "One continuous take")

    def library():
        open_route("train_plan")
        label = None
        for _ in range(14):
            label = next(((x, y) for t, x, y in nodes() if t.startswith("Library (")), None)
            if label:
                break
            adb("shell", "input", "swipe", "540", "1700", "540", "700", "300")
            time.sleep(1)
        if not label:
            raise Missing("no Library button")
        adb("shell", "input", "tap", str(label[0]), str(label[1]))
        time.sleep(2)
        shot("walk_library")
        tap("Search a move or a muscle")
        type_text("push-up")
        back()  # the keyboard covers the results
        tap("Push-up")
        shot("walk_exercise")
        expect("How to do Push-up.")
        back()
        expect("Exercise library")

    def own_circuit():
        open_route("train_plan")
        tap("Build circuit", tries=20)
        tap("Circuit name")
        type_text("Morning")
        back()
        tap("+ Exercise")
        tap("Push-up", tries=20)
        shot("walk_pick")
        expect("How to do Push-up.")  # shown before it is chosen
        tap("Choose this exercise")
        shot("walk_builder")
        tap("Save & start", tries=20)
        expect("Morning")
        shot("walk_own_circuit")
        # One choice for the whole workout, made before it starts.
        tap("Pocket", tries=20)
        shot("walk_count_choice")
        expect("How to count this workout", "Used for every exercise")  # push-ups too, by their rhythm
        tap("Best for each", tries=20)
        expect("Used for every exercise")
        tap("Start session", tries=20)
        shot("walk_own_session")
        expect("SESSION IN PROGRESS")
        # Every exercise can be counted by the phone. Here a replayed athlete does 5 push-ups for the camera rules.
        start = next(((x, y) for t, x, y in nodes() if t.startswith("Start ")), None)
        if not start:
            raise Missing(f"no button to start the block: {texts()[:14]}")
        adb("shell", "input", "tap", str(start[0]), str(start[1]))
        time.sleep(2)
        shot("walk_count_round")
        tap("Count live, Push-up")
        expect("Counted by")
        tap("Camera verified")
        shot("walk_count_live")
        tap("Replay: Clean reps", tries=20, wait=8)
        shot("walk_count_camera")
        for _ in range(12):
            if find("SESSION IN PROGRESS"):
                break
            time.sleep(3)
        shot("walk_count_done")
        expect("Push-up: 5 reps · Camera verified (simulated)")
        # The same by hand: one tap on the button is one rep.
        tap("Count live, Push-up")
        tap("Tap to count")
        tap("Start")
        x, y = next(((x, y) for t, x, y in nodes() if t.startswith("TAP")), (540, 1300))
        for _ in range(2):
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(1.5)
        tap("Stop")
        shot("walk_count_taps")
        expect("Push-up: 2 reps · Tap to count")

    def kairo_form():
        """Kairo trains along: after a round with a set the camera filmed, he says what he saw."""
        growth = json.loads(adb("shell", "run-as", PKG, "cat", "files/growth.json").decode())
        before = json.dumps(growth)
        growth.setdefault("kairo", {})["partner"] = True
        try:
            stop()
            seed("growth.json", json.dumps(growth))
            open_route("train_plan")
            tap("Build circuit", tries=20)
            tap("Circuit name")
            type_text("Watched")
            back()
            tap("+ Exercise")
            tap("Push-up", tries=20)
            tap("Choose this exercise")
            tap("Save & start", tries=20)
            tap("Start session", tries=20)
            tap(*[t for t in texts() if t.startswith("Start ")] or ["Start "], tries=8)
            tap("Count live, Push-up", tries=8)
            tap("Camera verified")
            tap("Replay: Clean reps", tries=20, wait=8)
            for _ in range(12):
                if find("SESSION IN PROGRESS"):
                    break
                time.sleep(3)
            tap("Log round 1", tries=10)
            for _ in range(6):
                if any("found nothing" in t for t in texts()):
                    break
                swipe(0.7, 0.5)
                time.sleep(1.2)
            else:
                raise Missing(f"Kairo said nothing about the filmed set: {texts()[:14]}")
            shot("walk_kairo_form")
        finally:
            stop()
            seed("growth.json", before)
            open_route("hub")

    def pocket_count():
        """The phone in the pocket: a phone that feels nothing says so instead of measuring 0, and squats are counted one by one."""
        open_route("train_plan")
        tap("Build circuit", tries=20)
        tap("Circuit name")
        type_text("Legs")
        back()
        tap("+ Exercise")
        tap("Search a move or a muscle")
        type_text("air")
        back()  # the keyboard covers the results
        tap("Air squat", tries=20)
        tap("Choose this exercise")
        tap("Save & start", tries=20)
        tap("Start session", tries=20)
        start = next(((x, y) for t, x, y in nodes() if t.startswith("Start ")), None)
        if not start:
            raise Missing(f"no button to start the block: {texts()[:14]}")
        adb("shell", "input", "tap", str(start[0]), str(start[1]))
        time.sleep(2)
        tap("Count live, Air squat")
        tap("Pocket motion")
        # The emulator's own sensor: a phone that lies still.
        tap("Start, then pocket the phone", wait=1)
        expect("PUT THE PHONE AWAY", "GET READY")
        shot("walk_pocket_away")
        for _ in range(10):
            if find("Go! Waiting for your first rep"):
                break
            time.sleep(1)
        shot("walk_pocket_go")
        expect("Go! Waiting for your first rep")
        tap("Stop")
        shot("walk_pocket_nothing")
        expect("The phone felt no full rep")
        # Now a scripted pocket: 5 s to put the phone away, 6 squats, then 10 s without one.
        tap("Clean reps", tries=20)
        for _ in range(6):  # the button is higher up
            if find("Try again"):
                break
            swipe(0.4, 0.7)
            time.sleep(1.5)
        tap("Try again", wait=20)
        shot("walk_pocket_count")
        for _ in range(14):
            if find("SESSION IN PROGRESS"):
                break
            time.sleep(3)
        shot("walk_pocket_done")
        expect("Air squat: 6 reps · Pocket motion (simulated)")

    def rhythm_count():
        """An exercise without rules of its own is counted by its rhythm, in the pocket and by the camera, and the number says so."""
        open_route("train_plan")
        tap("Build circuit", tries=20)
        tap("Circuit name")
        type_text("Hips")
        back()
        tap("+ Exercise")
        tap("Search a move or a muscle")
        type_text("glute")
        back()  # the keyboard covers the results
        tap("Glute bridge", tries=20)
        tap("Choose this exercise")
        tap("Save & start", tries=20)
        tap("Start session", tries=20)
        start = next(((x, y) for t, x, y in nodes() if t.startswith("Start ")), None)
        if not start:
            raise Missing(f"no button to start the block: {texts()[:14]}")
        adb("shell", "input", "tap", str(start[0]), str(start[1]))
        time.sleep(2)
        for mode, script, reps in (("Camera verified", "Replay: Clean reps", 5), ("Pocket motion", "Clean reps", 6)):
            tap("Count live, Glute bridge")
            tap(mode)
            expect("Counted by its rhythm, give or take 1. It counts the reps, it doesn't judge them.")
            tap(script, tries=20, wait=4)
            if mode == "Pocket motion":
                for _ in range(6):  # the button is higher up
                    if find("Start, then pocket the phone"):
                        break
                    swipe(0.4, 0.7)
                    time.sleep(1.5)
                tap("Start, then pocket the phone", wait=15)
            shot("walk_rhythm_" + mode.split()[0].lower())
            for _ in range(16):
                if find("SESSION IN PROGRESS"):
                    break
                time.sleep(3)
            shot("walk_rhythm_done_" + mode.split()[0].lower())
            expect(f"Glute bridge: {reps} reps · {mode} (simulated) · counted by rhythm, give or take 1")

    def free_flow():
        """The camera names and counts the movement: a replayed athlete does 5 push-ups, 6 squats and 4 pull-ups. Then a name is put right and all is saved."""
        open_route("train_plan")
        tap("🌊 Free Flow", tries=20)
        shot("walk_flow_intro")
        expect("Start Free Flow")
        tap("⚙ Simulated training (debug builds only)", tries=20, wait=14)
        shot("walk_flow_live")
        for _ in range(30):
            seen = texts()
            if "✓ Squats 6" in seen and any(t.startswith("Pull-ups") for t in seen):
                break
            time.sleep(2)
        time.sleep(12)  # the last pull-ups
        shot("walk_flow_last")
        expect("✓ Push-ups 5")
        expect("out of 10")  # the mark of the last rep, on the picture
        reach("Average of")
        shot("walk_flow_judged")
        # Android closes the app without a word: the sets are still there afterwards.
        stop()
        adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--es", "route", "hub_flow", "--ez", "plain_athletes", "true")
        time.sleep(9)
        clear_other_apps()
        shot("walk_flow_reopened")
        expect("You have 3 sets not saved yet")
        tap("See and save")
        shot("walk_flow_review")
        expect("3. Pull-ups")
        tap("3. Pull-ups\u00a0▾")
        tap("Chin-ups", tries=10)
        expect("3. Chin-ups")
        tap("Save workout", tries=20, wait=4)
        shot("walk_flow_saved")
        expect("Streak:")
        reach("Your movement print")
        tap("How to read it", tries=20)
        shot("walk_flow_print")
        tap("See your history and form", tries=20)
        shot("walk_flow_history")
        expect("Best set")
        tap("Push-ups")
        expect("Set 1 · 5 reps")
        reach("out of 10, on average")
        shot("walk_flow_marks")
        reach("Rep 2: ")
        tap(next(t for t in texts() if t.startswith("Rep 2: ")))
        reach("Why rep 2 got")
        shot("walk_flow_why")
        reach("How far you went")
        reach("Way down")
        reach("How far each rep went")
        reach("Elbow: from about")
        shot("walk_flow_joints")
        reach("Your movement prints")
        reach("Share this print")
        shot("walk_flow_prints")
        back()
        expect("Start Free Flow")

    def gates():
        """The opponent of the week, the gems of a gate that was cleared, and the record against all four."""
        before = adb("shell", "run-as", PKG, "cat", "files/athlete.json").decode()
        now = int(time.time() * 1000)
        week = (now // 86_400_000 + 3) // 7
        bosses = ["The Stone Warden", "The Tide Colossus", "The Ash Runner", "The Chain Keeper"]

        def cleared(w, tier, seconds):
            return {"id": f"g{w}", "circuitName": "Gate", "tier": tier, "mode": "HYBRID", "completion": 1.0, "xpGained": 50, "ratingBefore": 1200, "ratingAfter": 1200,
                    "atMillis": now - (week - w) * 7 * 86_400_000, "elapsedSeconds": seconds, "gateId": f"gate-{w}-{tier}",
                    "items": [{"exerciseId": "pushup", "name": "Push-up", "unit": "REPS", "target": 40, "total": 40, "bestRound": 20}]}

        def down_to(words):
            for _ in range(18):
                if any(words in t for t in texts()):
                    return
                swipe(0.71, 0.4, 1200)
                time.sleep(1.2)
            raise Missing(f"no {words} on the page: {texts()[:14]}")

        try:
            stop()
            seed("athlete.json", json.dumps({**json.loads(before), "workouts": [cleared(week, "BEGINNER", 1210), cleared(week - 1, "INTERMEDIATE", 1325)]}))
            open_route("hub_gates")
            shot("walk_gates")
            expect(bosses[week % 4])
            down_to("Collect 20 gems")
            tap("Collect 20 gems")
            expect("Try for a faster time")
            down_to("Beaten 1× · best E-rank · fastest 20:10")
            down_to("Beaten 1× · best C-rank · fastest 22:05")
            down_to("Not beaten yet")
            shot("walk_gates_opponents")
        finally:
            stop()
            seed("athlete.json", before)
            open_route("hub")  # check() wants the app running, now with the usual athlete

    def accuracy():
        """What is proved about the counters, what isn't, and what this athlete made of their counts."""
        before = adb("shell", "run-as", PKG, "cat", "files/growth.json").decode()
        g = json.loads(before)
        g["counts"] = [{"exerciseId": "pushup", "mode": "POCKET", "counted": 10, "kept": 10, "atMillis": 0, "repMs": 2100}] * 3
        stop()
        seed("growth.json", json.dumps(g))
        try:
            open_route("hub_accuracy")
            expect("3 of 3 sets saved as counted")
            expect("Your usual rep: 2.1 s")
            expect("Sets counted right within one rep")
            shot("walk_accuracy")
        finally:
            stop()
            seed("growth.json", before)
            open_route("hub")  # check() wants the app running

    def feedback():
        """A message for us, handed to another app: the words, the kind and the phone. Nothing is sent from here."""
        open_route("hub_feedback")
        tap("I have an idea")
        expect("What would you add or change?")
        tap("What would you add or change?")
        type_text("More%sstretching")
        adb("shell", "input", "keyevent", "BACK")  # the keyboard
        time.sleep(1.5)
        expect("More stretching")
        shot("walk_feedback")
        if not find("Send it another way"):
            swipe(0.75, 0.35)
            time.sleep(1.5)
        tap("Send it another way")
        time.sleep(3)
        shot("walk_feedback_share")
        if "Help us improve" in texts():
            raise Missing(f"no app was offered for the message: {texts()[:10]}")
        adb("shell", "input", "keyevent", "BACK")
        time.sleep(2)
        expect("Help us improve")

    def next_move():
        """The analysis of the workouts: a muscle chosen by name, its drill, its place in the best moves, and those moves as a workout."""
        before = adb("shell", "run-as", PKG, "cat", "files/athlete.json").decode()
        growth = adb("shell", "run-as", PKG, "cat", "files/growth.json").decode()
        now = int(time.time() * 1000)

        def item(key, name, best, target=None):
            return {"exerciseId": key, "name": name, "unit": "REPS", "target": target or best * 4, "total": best * 4, "bestRound": best}

        def played(days, *items):
            return {"id": f"n{days}", "circuitName": "Push day", "tier": "INTERMEDIATE", "mode": "STRENGTH", "completion": 1.0, "xpGained": 50, "ratingBefore": 1200,
                    "ratingAfter": 1200, "atMillis": now - days * 86_400_000, "items": list(items)}

        try:
            stop()
            kai = json.loads(before)
            seed("athlete.json", json.dumps({**kai, "workouts": [
                played(3, item("pushup", "Push-up", 25), item("bar_dip", "Parallel-bar dip", 10, 60)), played(6, item("pushup", "Push-up", 20), item("bar_dip", "Parallel-bar dip", 10))]}))
            open_route("home_no_athlete")
            tap("♟ NEXT MOVE", wait=4)
            shot("walk_next_move")
            expect("YOUR POSITION THIS WEEK")
            for words in ("Push ahead.", "Brilliant", "Mistake", "0 Hamstrings"):
                for n in range(36):
                    if any(words in t for t in texts()):
                        break
                    # Slowly: a quick swipe goes on by itself and can jump over a card. A slow phone still does it sometimes, so then back up in smaller steps.
                    swipe(*((0.71, 0.4) if n < 18 else (0.4, 0.6)), 1200)
                    time.sleep(1.2)
                expect(words)
            shot("walk_next_move_marks")
            open_route("hub_muscles")
            shot("walk_muscles")
            tap("Back shoulders", tries=16)
            shot("walk_muscle")
            expect("Posterior deltoid", "Deltoid")
            tap("☆ Bring it forward")
            tap(*(f"Wake it up · {m} min" for m in range(1, 6)))
            shot("walk_muscle_drill")
            expect("1 of ")
            tap("Next")
            expect("2 of ")
            tap("Stop")
            back()
            expect("Touch a muscle, or find it by name.")
            # Closed and opened again: the choice is kept, and the best moves follow it.
            open_route("hub_next_move")
            for _ in range(8):
                if any(t.startswith("You chose your back shoulders") for t in texts()):
                    break
                swipe(0.71, 0.4)
                time.sleep(1.2)
            shot("walk_next_move_chosen")
            expect("You chose your back shoulders")
            tap("Play this line", wait=5)
            shot("walk_next_move_line")
            expect("Your circuit · earns XP and tracks progress, Elo unchanged.")
        finally:
            stop()
            seed("athlete.json", before)
            seed("growth.json", growth)
            open_route("hub")  # check() wants the app running, now with the usual athlete

    def kairo():
        """The companion: he greets, plans by how the athlete feels, answers a typed question, tells his story and takes turns in the workout he planned."""
        growth = adb("shell", "run-as", PKG, "cat", "files/growth.json").decode()

        def look_for(words):
            for _ in range(9):
                if any(words in t for t in texts()):
                    return
                swipe(0.75, 0.5)
                time.sleep(1.2)
            expect(words)

        try:
            open_route("hub_kairo")
            shot("walk_kairo")
            expect("KAIRO")
            tap("Strong")
            time.sleep(4)
            shot("walk_kairo_plan")
            tap("Ask him about training")
            type_text("pistol")
            back()
            tap("Ask")
            time.sleep(4)
            shot("walk_kairo_answer")
            if not any("squat" in t.lower() for t in texts()):
                raise Missing(f"no answer about the squat, on screen: {texts()[:14]}")
            tap("The bar behind the bakery")
            look_for("I was fourteen")
            shot("walk_kairo_story")
            # Closed and opened again: he remembers that they met and how the athlete feels.
            open_route("hub_kairo")
            if any("Most people call me Doc" in t for t in texts()):
                raise Missing("Kairo introduces himself a second time")
            # The walk already trained today, so he offers rest and not a plan. Asked for one, he gives it.
            tap("Ask him about training")
            type_text("today")
            back()
            tap("Ask")
            time.sleep(4)
            tap("Train with Kairo", wait=5)
            tap("Start session", tries=16)
            shot("walk_kairo_ready")
            tap(*[t for t in texts() if t.startswith("Start ")] or ["Start "], tries=8)
            tap("Log round 1", tries=10)
            look_for("HIS SET")
            time.sleep(3)
            shot("walk_kairo_turn")
        finally:
            stop()
            seed("growth.json", growth)
            open_route("hub")

    def look_in_the_plan():
        """A tap on an exercise of the workout shows how it is done, a second one hides it."""
        open_route("train_plan")
        tap("Tap an exercise to see how it is done.", tries=20)  # only scrolls to it: the text does nothing
        for _ in range(4):
            # The hint can stand at the lower edge, with the exercises still below it.
            seen = nodes()
            title = next((y for t, _, y in seen if t == "Tap an exercise to see how it is done."), 0)
            names = [(t, x, y) for t, x, y in seen if t.endswith((" reps", " s")) and max(title, 300) < y < 2000]
            if names:
                break
            swipe(0.71, 0.46)
            time.sleep(1.5)
        else:
            raise Missing(f"no exercise in the plan: {[t for t, _, _ in seen]}")
        _, x, y = names[0]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(2)
        shot("walk_plan_look")
        expect("How to do ")

    def passport():
        open_route("hub_passport")
        expect("Athlete licence of Kai.")
        shot("walk_licence")
        tap("Turn it over: code and records")
        time.sleep(3)
        expect("Back of the licence of Kai")
        shot("walk_licence_back")
        tap("Stamp page")
        expect("Athlete passport of Kai.")
        shot("walk_passport")
        # The usual way in, without a route: the passport check, then Home behind it.
        stop()
        adb("shell", "run-as", PKG, "rm", "-f", "shared_prefs/esf_voice.xml")
        adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--ez", "plain_athletes", "true")
        for i in range(4):
            time.sleep(2)
            shot(f"walk_welcome_{i}")
        time.sleep(8)
        if any("PASSPORT" in t or "IDENTITY" in t for t in texts()):
            raise Missing("the passport check does not go away")
        expect("Hub")

    def achievements():
        open_route("hub_achievements")
        expect("Your achievements")
        shot("walk_achievements")
        tap("First workout", "10 workouts", "25 workouts", tries=20)
        expect("Share this card")
        time.sleep(3)  # the card is drawn
        shot("walk_achievement_card")
        tap("Share this card")
        shot("walk_achievement_share")
        back()

    def saga():
        """The arc, the daily hold, the week as a manga page, the comebacks, the inside of the body and the yard."""
        stop()
        kai = json.load(open(".github/fixtures/athlete.json"))
        saved = adb("shell", "run-as", PKG, "cat", "files/athlete.json").decode()
        grown = adb("shell", "run-as", PKG, "cat", "files/growth.json").decode()
        now = int(time.time() * 1000)
        day = 86_400_000
        def kept():
            return json.loads(adb("shell", "run-as", PKG, "cat", "files/growth.json"))
        def done(ago, reps):
            return {"id": f"saga{ago}", "circuitName": "Strength", "tier": "INTERMEDIATE", "mode": "STRENGTH", "completion": 1.0, "xpGained": 100, "ratingBefore": 1200, "ratingAfter": 1210,
                    "atMillis": now - ago * day, "elapsedSeconds": 1800, "items": [{"exerciseId": "pullup", "name": "Pull-up", "unit": "REPS", "target": 30, "total": reps * 4, "bestRound": reps}]}
        try:
            seed("athlete.json", json.dumps({**kai, "workouts": [done(1, 12), done(2, 10), done(9, 10), done(11, 9), done(20, 8), done(22, 8), done(24, 7)], "streakDays": 2, "lastWorkoutEpochDay": now // day - 1}))
            open_route("hub_chapter", wait=8)
            time.sleep(6)  # the page is inked
            expect("Your chapter")
            shot("walk_chapter")
            tap("Share this page", tries=20)
            time.sleep(4)
            shot("walk_chapter_share")
            back()
            open_route("hub_comebacks")
            time.sleep(6)
            expect("Your comebacks")
            shot("walk_comebacks")
            if kept().get("comebacksSeen", 0) < 1:
                raise Missing("no comeback was found in the log, or it was not kept as seen")
            open_route("hub_inside")
            expect("Inside you")
            time.sleep(8)
            shot("walk_inside")
            open_route("hub_yard")
            time.sleep(6)
            shot("walk_yard")
            tap("Use it behind my pages", tries=20)
            open_route("hub")
            time.sleep(5)
            shot("walk_yard_behind")
            open_route("hub_yard")
            tap("Go back to the great hall", tries=20)
            open_route("hub_ten")
            time.sleep(5)
            shot("walk_ten")
            tap("Plank", tries=20)
            time.sleep(5)  # the mountain is painted
            tap("Start the clock", tries=20, wait=16)
            shot("walk_ten_clock")
            tap("Tap anywhere to stop")
            tap("Save this try", tries=20)
            time.sleep(4)
            shot("walk_ten_done")
            hold = kept().get("yearHold") or {}
            if not any(d.get("tries") for r in hold.get("runs", []) for d in r.get("days", [])):
                raise Missing(f"the ten seconds were not kept: {hold}")
            open_route("hub_arc")
            time.sleep(5)
            shot("walk_arc")
            tap("Max pull-ups", tries=20)
            tap("Next", tries=20)
            tap("Begin today", tries=20)
            time.sleep(6)
            shot("walk_arc_begun")
            if not kept().get("arc"):
                raise Missing("the arc was not kept")
        finally:
            stop()
            seed("athlete.json", saved)
            seed("growth.json", grown)
            open_route("hub")  # check() wants the app running, now with the usual athlete

    def own_photo():
        """A photo that is already in the app (choosing one is Android's own screen): placed on the face, moved, taken off the profile."""
        stop()
        athlete = json.load(open(".github/fixtures/athlete.json"))
        try:
            athlete["photo"] = {"id": 1, "width": 900, "height": 1200, "face": {"x": 622, "y": 474, "eyes": 79}}
            seed("athlete.json", json.dumps(athlete))
            with open(".github/fixtures/photo.jpg", "rb") as f:
                adb("shell", f"run-as {PKG} sh -c 'mkdir -p files/photo && cat > files/photo/1.jpg'", data=f.read())
            open_route("hub_passport")
            expect("Athlete licence of Kai.")
            shot("walk_photo_licence")
            tap("Stamp page")
            expect("Athlete passport of Kai.")
            shot("walk_photo_passport")
            tap("Change my photo")
            expect("Your photo as it sits in the passport")
            tap("Closer")
            shot("walk_photo_passport_closer")
            tap("Profile")
            expect("Your photo as it sits in the profile")
            shot("walk_photo_profile")
            tap("Photo on my profile")
            time.sleep(1)
            saved = json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json"))["photo"]
            if saved.get("onProfile") is not False or not saved.get("passport"):
                raise Missing(f"the photo settings are not saved: {saved}")
            # The colours of the photo on the 3D athlete: read only after an OK, corrected by hand, saved, taken back.
            tap("OK, read the colours", tries=20)
            tap("Skin tone 3", tries=20)
            shot("walk_photo_colours")
            tap("This is me", tries=20)
            swipe(0.71, 0.375)  # the answer stands low on the page
            time.sleep(1.5)
            expect("Done. Your athlete wears it everywhere in the app")
            shot("walk_photo_colours_done")
            time.sleep(1)
            look = json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json"))["prefs"]["look"]
            if look.get("skin", 3) != 2 or not look.get("keepsColor"):
                raise Missing(f"the colours of the photo are not saved: {look}")
            tap("Undo", tries=20)
            open_route("hub_photo")
            tap("Remove the photo, use my drawn portrait", tries=20)
            expect("Your drawn portrait is on your passport")
        finally:
            stop()
            adb("shell", "run-as", PKG, "rm", "-rf", "files/photo")
            with open(".github/fixtures/athlete.json") as f:
                seed("athlete.json", f.read())
            open_route("hub_settings")  # check() wants the app running

    def equipment():
        """Added weight and equipment are chosen on the plan, kept, and used by the workout."""
        open_route("train_plan")
        shot("walk_plan_top")
        tap("Added weight", tries=20)
        tap("Change")
        shot("walk_equipment")
        tap("Rope", "Climbing rope")
        tap("Done")
        shot("walk_equipment_chosen")
        stop()
        gear = json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json")).get("gear")
        if not gear or not gear["addWeight"] or not {"WEIGHT", "ROPE", "RINGS"} <= set(gear["owned"]):
            raise Missing(f"the equipment was not kept: {gear}")
        open_route("train_plan")
        tap("Change", tries=20)
        expect("Climbing rope")
        # Special training and skill paths follow the same choice, and say when something is missing.
        stop()
        saved = adb("shell", "run-as", PKG, "cat", "files/athlete.json").decode()
        try:
            seed("athlete.json", json.dumps({**json.loads(saved), "gear": {"owned": [], "addWeight": False}}))
            open_route("train_plan")
            tap("Freestyle 360", tries=20)
            # The steps open under the title, often below the edge of the screen.
            note = "This step needs: Pull-up bar"
            for _ in range(6):
                if any(note in t for t in texts()):
                    break
                swipe(0.67, 0.46, 500)
                time.sleep(1.5)
            shot("walk_equipment_none")
            expect(note)
        finally:
            stop()
            seed("athlete.json", saved)
        # Back to the first choice, with the app open: a check ends by looking whether it still runs.
        open_route("train_plan")
        tap("Change", tries=20)
        expect("Climbing rope")

    def opening():
        """The flexibility session of the week, seen, loaded, and shown by a figure like any other workout."""
        open_route("train_plan")
        tap("Flexibility", tries=20)
        for _ in range(6):
            if any(t == "Load this session" for t in texts()):
                break
            swipe(0.67, 0.46, 500)
            time.sleep(1.5)
        shot("walk_flexibility")
        tap("Load this session")
        time.sleep(2)
        shot("walk_flexibility_plan")

    def one_at_a_time():
        """A round shows its exercises one after the other, and is logged after the last one."""
        open_route("train_session", timescale=1)
        seen = []
        for _ in range(8):
            now = next((t for t in texts() if t.startswith("EXERCISE ")), None)
            if now is None or now in seen:
                raise Missing(f"no new exercise after {seen}: {texts()[:14]}")
            seen.append(now)
            position, count = now.removeprefix("EXERCISE ").split(" OF ")
            shot(f"walk_exercise_{position}")
            if position == count:
                break
            step = next((t for t in texts() if t.startswith("Next: ")), None)
            tap(step or "Next: ")
        tap("Log round 1", "Log last round & review", "Log round & next block")

    def back_in_workout():
        open_route("train_session", timescale=1)
        shot("walk_session")
        back()
        expect("Abandon this workout?")
        tap("Keep training")
        expect("SESSION IN PROGRESS")

    def outside_the_app():
        """The workout goes on from the pill, from the lock screen's notification and in the widget's receiver, one step a tap."""
        def notification():
            """Its title and button, from Android's own list. The screen can't be read there: that waits until nothing moves, and its clock ticks."""
            for record in adb("shell", "dumpsys", "notification", "--noredact").decode("utf-8", "replace").split("NotificationRecord(")[1:]:
                if f"pkg={PKG} " in record[:200]:
                    title, button = re.search(r"android\.title=\w+ \((.*)\)", record), re.search(r'\[0\] "(.*?)" ->', record)
                    return title and title[1], button[1] if button else ""
            return None

        def press(wait=3, height=0.402):
            """The button, by its place: ours is the first notification, and Android opens the first one."""
            w, h = screen()
            adb("shell", "input", "tap", str(int(w * 0.22)), str(int(h * height)))
            time.sleep(wait)

        if int(adb("shell", "getprop", "ro.build.version.sdk")) >= 33:
            adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
        open_route("home_no_athlete")
        tap("Train today", "Train again")
        tap("Start session", tries=20)
        expect("SESSION IN PROGRESS")
        tap("Hub")
        expect("Workout under way")
        shot("walk_pill")
        tap("Workout under way")
        shot("walk_pill_open")
        expect("Open the workout")
        tap("Start")
        expect("Next: ", "Round done")
        adb("shell", "input", "keyevent", "HOME")
        time.sleep(3)  # going home closes the list of notifications, also one opened too soon
        adb("shell", "cmd", "statusbar", "expand-notifications")
        time.sleep(3)
        shot("walk_notification")
        first = notification()
        if not first or not first[1].startswith("Next: "):
            raise Missing(f"no button for the next step in the notification: {first}")
        press()
        shot("walk_notification_next")
        second = notification()
        if not second or second == first:
            raise Missing(f"the notification stays at {first} after its button: {second}")
        # Android closes the app: the notification stays, and its button starts the app again behind the scenes.
        for _ in range(4):
            adb("shell", "am", "kill", PKG)  # does nothing while Android still counts the app as in use
            time.sleep(4)
            if not running():
                break
        if running() or notification() != second:
            raise Missing(f"after Android closed the app (still running: {running()}), the notification is {notification()}, not {second}")
        press(6)
        shot("walk_notification_after_close")
        if notification() in (None, second):
            raise Missing(f"the notification stays at {second} when the app was closed: {notification()}")
        press(9, 0.3)  # its title opens the app on the workout, whatever page was open before
        shot("walk_notification_opened")
        expect("SESSION IN PROGRESS")
        back()
        tap("Abandon")
        if notification():
            raise Missing(f"the notification is still there after the workout: {notification()}")

    def backup():
        """Saved to a file with a password, then brought back on a phone without an athlete."""
        name = json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json"))["name"]
        open_route("hub_backup")
        tap("Password (8 characters or more)")
        type_text("walk%sthe%sbar")
        back()
        tap("The same password again")
        type_text("walk%sthe%sbar")
        back()
        shot("walk_backup")
        tap("Save backup", wait=6)
        shot("walk_backup_where")
        tap("SAVE", "Save", wait=6)
        expect("Backup saved and checked")
        shot("walk_backup_saved")
        kept = ("athlete.json", "growth.json", "rivals.json", "draft.json", "session.json")
        stop()
        for f in kept:
            adb("shell", "run-as", PKG, "sh", "-c", f"'[ -f files/{f} ] && mv files/{f} files/walk_{f}; rm -f files/{f}.bak'")
        try:
            open_route("home", wait=12)
            back()
            tap("I have a backup")
            tap("Choose the file", wait=5)
            shot("walk_backup_choose")
            hit = next(((x, y) for t, x, y in nodes() if t.startswith("ESF-backup-")), None)
            if not hit:
                raise Missing(f"the backup is not in the list: {texts()[:20]}")
            adb("shell", "input", "tap", str(hit[0]), str(hit[1]))
            time.sleep(4)
            tap("Password of this backup")
            type_text("wrong%spassword")
            back()
            tap("Open", wait=6)
            expect("Wrong password")
            tap("Password of this backup")
            adb("shell", "input", "keyevent", "123")  # to the end: a tap can land inside the text
            for _ in range(16):
                adb("shell", "input", "keyevent", "67")
            type_text("walk%sthe%sbar")
            back()
            tap("Open", wait=6)
            expect(f"Welcome back, {name}")
            shot("walk_backup_found")
            tap("Bring it back", wait=6)
            restored = json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json"))
            if restored["name"] != name:
                raise Missing(f"another athlete came back: {restored['name']}")
            shot("walk_backup_back")
        finally:
            stop()
            for f in kept:
                adb("shell", "run-as", PKG, "sh", "-c", f"'rm -f files/{f}.bak; [ -f files/walk_{f} ] && mv files/walk_{f} files/{f}'")
        # The app was closed to put the files back: it has to start on them again.
        open_route("home_no_athlete")
        expect(name)

    def widget():
        """Added from Settings, as a person would, then today's workout started from the home screen."""
        open_route("hub_settings")
        for _ in range(8):
            if find("Add the widget"):
                break
            swipe(0.71, 0.46)
            time.sleep(1.5)
        shot("walk_settings_widget")
        tap("Add the widget")
        time.sleep(2)
        shot("walk_widget_question")
        tap("Add to home screen", "Add to Home screen", "Add automatically", "Add", tries=4)
        adb("shell", "input", "keyevent", "HOME")
        time.sleep(4)
        w, h = screen()
        for _ in range(3):
            if any("of 4 days" in t for t in texts()):
                break
            adb("shell", "input", "swipe", str(int(w * 0.9)), str(h // 2), str(int(w * 0.1)), str(h // 2), "200")
            time.sleep(2)
        shot("walk_widget")
        expect("0 of 4 days", "1 of 4 days", "2 of 4 days", "3 of 4 days", "4 of 4 days")
        stop()  # the widget starts a closed app
        adb("shell", "run-as", PKG, "rm", "-f", "files/session.json", "files/session.json.bak")
        if find("Start"):
            tap("Start", wait=9)
            expect("SESSION IN PROGRESS")
            back()
            tap("Abandon")
        else:  # today's training is already done
            open_route("hub")

    def killed_in_workout():
        open_route("train_plan")
        tap("Start session", tries=20)
        expect("SESSION IN PROGRESS")
        time.sleep(1)
        stop()  # as Android does when it needs the memory
        adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--ez", "plain_athletes", "true")
        time.sleep(9)
        shot("walk_session_reopened")
        expect("SESSION IN PROGRESS")
        back()
        tap("Abandon")
        time.sleep(1)
        saved = adb("shell", "run-as", PKG, "ls", "files").decode("utf-8", "replace")
        if "athlete.json" not in saved or "session.json" in saved:
            raise Missing(f"an abandoned workout is still on the phone: {saved.split()}")

    def killed_in_verification():
        done = [{"test": t, "value": 8.0, "mode": "TAP"} for t in ("PULL_UPS", "DIPS")]
        now = int(time.time() * 1000)
        stop()
        seed("draft.json", json.dumps({"verification": {"savedAt": now - 60_000, "tests": done, "restUntil": now - 1_000}}))
        adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--ez", "plain_athletes", "true")
        time.sleep(9)
        shot("walk_verification_reopened")
        expect("VERIFICATION · TEST 3 OF 7")
        back()
        tap("Stop")
        saved = adb("shell", "run-as", PKG, "ls", "files").decode("utf-8", "replace")
        if "athlete.json" not in saved or "draft.json" in saved:
            raise Missing(f"a stopped verification is still on the phone: {saved.split()}")

    def register():
        """The welcome pages of a new athlete, closed and opened again in the middle."""
        def start():
            stop()
            adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--ez", "plain_athletes", "true")
            time.sleep(9)
            clear_other_apps()

        stop()
        adb("shell", "run-as", PKG, "mv", "files/athlete.json", "files/athlete.aside")
        adb("shell", "run-as", PKG, "rm", "-f", "files/athlete.json.bak", "files/session.json", "files/session.json.bak", "files/draft.json", "files/draft.json.bak")
        try:
            start()
            enter_name("Kai")
            tap("Continue")
            shot("walk_register_hero")
            tap("Create my athlete")
            tap("Age up")
            tap("Weight up")
            shot("walk_register_body")
            expect("25 years")
            start()  # closed by Android on the same page
            expect("Kai")
            tap("Continue")
            tap("Create my athlete")
            expect("25 years")
            expect("70 kg")
            tap("Next")
            expect("Start my test")
        finally:
            stop()
            adb("shell", "run-as", PKG, "rm", "-f", "files/draft.json", "files/draft.json.bak")
            adb("shell", "run-as", PKG, "mv", "files/athlete.aside", "files/athlete.json")
            start()  # check() wants the app running, now with the usual athlete

    def body():
        open_route("avatar_edit")
        shot("walk_body_empty")
        tap("Age up")
        expect("25 years")
        tap("Height up")
        tap("Weight up")
        x, y = next((x, y) for t, x, y in nodes() if t == "Weight up")
        adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "2500")  # held: the number runs up by itself
        time.sleep(1)
        shot("walk_body")
        kg = next((int(t.split()[0]) for t in texts() if re.fullmatch(r"\d+ kg", t)), 0)
        if kg < 80:
            raise Missing(f"holding + did not repeat: {kg} kg")
        stop()  # without "Done": what was entered must still be there
        saved = json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json"))["body"]
        if not saved or saved.get("heightCm") != 175 or saved.get("weightKg") != kg:
            raise Missing(f"the body numbers were not kept: {saved}")
        open_route("avatar_edit")
        expect("25 years")
        tap("ft · lb")
        expect("5 ft 9 in")
        for tab in ("Look", "Clothes"):
            tap(tab)
            shot(f"walk_editor_{tab.lower()}")
        tap("Done")

    def wardrobe():
        """A ready-made athlete, a surprise taken back, and a hoodie that is still there afterwards."""
        def look():
            return json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json"))["prefs"].get("look") or {}

        open_route("avatar_edit")
        tap("Look")
        tap("Realistic")
        tap("Ready-made athlete 2")
        shot("walk_look")
        time.sleep(1)
        chosen = look()
        if not chosen.get("face"):
            raise Missing(f"the ready-made athlete was not kept: {chosen}")
        tap("Surprise me")
        time.sleep(1)
        if look() == chosen:
            raise Missing("Surprise me changed nothing")
        tap("Undo")
        time.sleep(1)
        if look() != chosen:
            raise Missing(f"Undo did not bring the athlete back: {look()}")
        tap("Clothes")
        tap("Sleeveless hoodie")
        shot("walk_clothes")
        tap("Done")
        if look().get("top") != "SLEEVELESS_HOODIE":
            raise Missing(f"the hoodie was not kept: {look()}")

    def pause():
        """Ill for days with the app closed: the pause keeps the streak, and the first workout day after it goes on."""
        today = int(time.time() // 86_400)
        before = adb("shell", "run-as", PKG, "cat", "files/athlete.json").decode()

        def pauses():
            return json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json")).get("pauses", [])

        stop()
        seed("athlete.json", json.dumps({**json.loads(before), "streakDays": 6, "lastWorkoutEpochDay": today - 5}))
        try:
            open_route("hub_settings")
            for _ in range(2):
                adb("shell", "input", "swipe", "540", "1700", "540", "700", "300")
            tap("Sore, injured or ill")
            shot("walk_pause")
            tap("I'm ill")
            tap("5 days ago")
            tap("Start my pause")
            expect("Getting well")
            shot("walk_paused")
            open_route("home_no_athlete")
            expect("Your training is paused")
            shot("walk_paused_home")
            open_route("hub_quest")
            expect("Easy quest")
            open_route("hub_pause")
            tap("I'm ready to train again")
            time.sleep(1)
            saved = pauses()
            if len(saved) != 1 or saved[0]["reason"] != "ILLNESS" or saved[0].get("untilDay") != today:
                raise Missing(f"the pause was not kept: {saved}")
        finally:
            stop()
            seed("athlete.json", before)
            open_route("hub")  # check() wants the app running, now with the usual athlete

    def sore_joint():
        """A sore shoulder: chosen from Home, seen in the workout and the quest, no Elo at stake, and gone with one tap."""
        before = adb("shell", "run-as", PKG, "cat", "files/athlete.json").decode()

        def saved(key):
            return json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json")).get(key)

        try:
            open_route("home_no_athlete")
            tap("Sore, injured or ill?")
            shot("walk_sore")
            tap("Shoulder")
            expect("Going easy on your shoulder")
            shot("walk_sore_chosen")
            if list(saved("sore") or {}) != ["SHOULDER"]:
                raise Missing(f"the sore joint was not kept: {saved('sore')}")
            back()
            expect("Going easy on your shoulder. Better now?")
            shot("walk_sore_home")
            open_route("train_plan")
            expect("Going easy on your shoulder.")
            expect("Unrated")
            for _ in range(8):
                if any(t.startswith("Ring row") for t in texts()):
                    break
                swipe(0.71, 0.375)
                time.sleep(1.5)
            shot("walk_sore_plan")
            expect("Ring row")
            open_route("hub_quest")
            expect("Incline push-ups")
            expect("Reverse lunges")
            shot("walk_sore_quest")
            rating, count = saved("rating"), len(saved("workouts"))
            open_route("train_result")
            time.sleep(4)
            workouts = saved("workouts")
            loading = {"pullup", "bar_dip", "chinup"} & {i["exerciseId"] for i in workouts[0]["items"]}
            if len(workouts) != count + 1 or not workouts[0].get("custom") or loading or saved("rating") != rating:
                raise Missing(f"the workout did not go easy: {workouts[0]}, Elo {rating} then {saved('rating')}")
            open_route("hub_pause")
            tap("Shoulder")
            expect("Tap a joint")
            if saved("sore"):
                raise Missing(f"the joint is still sore: {saved('sore')}")
        finally:
            stop()
            seed("athlete.json", before)
            open_route("hub")  # check() wants the app running, now with the usual athlete

    def training_days():
        """Two training days a week, one of them missed: Home moves it with one tap, and the choice stays on the phone."""
        today = int(time.time() // 86_400)
        weekday = (today + 3) % 7  # 0 is Monday
        before = adb("shell", "run-as", PKG, "cat", "files/athlete.json").decode()

        def saved(key):
            return json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json")).get(key, [])

        try:
            open_route("hub_days")
            tap("3 days: Mon, Wed, Fri")
            tap("Tuesday")
            shot("walk_days")
            if not saved("plans") or sorted(saved("plans")[-1]["days"]) != [0, 1, 2, 4]:
                raise Missing(f"the training days were not kept: {saved('plans')}")
            tap("Done")
            stop()
            kai = json.loads(before)
            last = {**kai["workouts"][0], "id": "w9", "atMillis": (today - 2) * 86_400_000 + 1000}
            seed("athlete.json", json.dumps({**kai, "workouts": [last, *kai["workouts"]], "streakDays": 4, "lastWorkoutEpochDay": today - 2, "movedDays": [],
                                             "plans": [{"days": sorted([(weekday - 1) % 7, weekday]), "sinceDay": today - 14}]}))
            open_route("home_no_athlete")
            shot("walk_missed_day")
            if weekday > 0:  # on a Monday, yesterday is in the week before
                names = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"]
                missed = f"{names[weekday - 1]}: not trained"  # also when a freeze covered it
                down = 0
                while down < 6 and not any(t.startswith(missed) for t in texts()):  # the week is under the cards of today
                    swipe(0.71, 0.4, 1200)
                    time.sleep(1.2)
                    down += 1
                expect(missed)
                for _ in range(down):
                    swipe(0.4, 0.71, 1200)
                    time.sleep(1.2)
            tap("You missed yesterday. Move it to tomorrow")
            shot("walk_moved_day")
            if saved("movedDays") != [{"from": today - 1, "to": today + 1}]:
                raise Missing(f"the missed day was not moved: {saved('movedDays')}")
            expect("Not today? Move it to ")
            open_route("home_no_athlete")  # opened again, with the moved day
            swipe(0.71, 0.375)
            expect("Change your training days")
            shot("walk_week_of_days")
        finally:
            stop()
            seed("athlete.json", before)
            open_route("hub")  # check() wants the app running, now with the usual athlete

    def home_tab():
        """The Home tab opens Home, also after a page that was opened from Home."""
        open_route("home_no_athlete")
        swipe(0.71, 0.375)
        time.sleep(1.5)
        for tabs in (["Train", "Home"], ["Home"]):
            tap("Choose your training days →")
            expect("Choose the days you want to train")
            for tab in tabs:
                tap(tab)
            expect("Choose your training days")

    def train_first():
        """A new athlete who trains before the level test: three answers, then the workout, and the test waits on Home."""
        stop()
        adb("shell", "run-as", PKG, "mv", "files/athlete.json", "files/athlete.aside")
        adb("shell", "run-as", PKG, "rm", "-f", "files/athlete.json.bak", "files/session.json", "files/session.json.bak", "files/draft.json", "files/draft.json.bak")
        try:
            adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--ez", "plain_athletes", "true")
            time.sleep(9)
            enter_name("Kai")
            for label in ("Continue", "Create my athlete", "Next", "Start my test", "Train first: 2 minutes", "6 to 15", "1 to 4", "20 to 60 s"):
                tap(label)
            shot("walk_first_questions")
            tap("Start my first workout", wait=6)
            shot("walk_first_workout")
            expect("SESSION IN PROGRESS")
            guess = json.loads(adb("shell", "run-as", PKG, "cat", "files/athlete.json"))
            if guess["verified"] or not guess["assessment"].get("estimated"):
                raise Missing(f"a guess was kept as a tested level: {guess['assessment']}")
            back()
            tap("Abandon")
            open_route("home_no_athlete")
            for _ in range(4):
                if find("Find your real level"):
                    break
                swipe(0.71, 0.375)
                time.sleep(1.5)
            shot("walk_first_home")
            expect("Find your real level")
        finally:
            stop()
            adb("shell", "run-as", PKG, "rm", "-f", "files/session.json", "files/session.json.bak", "files/draft.json", "files/draft.json.bak")
            adb("shell", "run-as", PKG, "mv", "files/athlete.aside", "files/athlete.json")
            open_route("hub")  # check() wants the app running, now with the usual athlete

    def moving():
        """The only check with the phone's animations on. Films the way through the tabs, and taps faster than the pages move."""
        open_route("home_no_athlete")
        bar = {}
        for label in TABS:
            hit = find(label)
            if not hit:
                raise Missing(f"no tab {label}")
            bar[label] = hit[1:]

        def quick(label, wait):
            adb("shell", "input", "tap", str(bar[label][0]), str(bar[label][1]))
            time.sleep(wait)

        film = None
        try:
            adb("shell", "settings", "put", "global", "animator_duration_scale", "1")
            open_route("home_no_athlete")
            film = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "40", "--size", "540x1200", "--bit-rate", "6000000", "/sdcard/moving.mp4"])
            time.sleep(2)
            for label in ["Train", "Skills", "Hub", "Compete"]:
                quick(label, 2.0)
            tap("Events")
            tap("World")
            quick("Hub", 2.0)
            shot("walk_moving_hub")
            tap("Open profile")
            back()
            for _ in range(3):
                for label in TABS:
                    quick(label, 0.05)
            quick("Home", 3)
            expect("Good morning, ", "Good afternoon, ", "Good evening, ", "Today's training is done")
            film.wait(timeout=60)
            subprocess.run(["adb", "pull", "/sdcard/moving.mp4", "smoke/walk_moving.mp4"], capture_output=True, timeout=60)
        finally:
            if film and film.poll() is None:
                film.kill()
            adb("shell", "settings", "put", "global", "animator_duration_scale", "0")
        open_route("hub")

    def fitted_workout():
        open_route("avatar_edit")
        tap("No jumps", tries=20)
        tap("Done")
        open_route("train_plan")
        tap("Hybrid")
        shot("walk_fitted_plan")
        expect("FITTED TO YOUR BODY")
        for _ in range(3):
            swipe(0.71, 0.29)
        time.sleep(1)
        shot("walk_fitted_plan_2")

    if not second:
        check("Registration with age and weight, when Android closes the app", register)
        check("Age, height and weight", body)
        check("Look and clothes", wardrobe)
        check("Animations between the pages", moving)
        check("Workout fitted to the body", fitted_workout)
        check("Pause for an illness", pause)
        check("Going easy on a sore shoulder", sore_joint)
        check("Training days and a missed day", training_days)
        check("Home tab after a page opened from Home", home_tab)
        check("First workout before the level test", train_first)
        check("Back button during a workout", back_in_workout)
        check("Verification when Android closes the app", killed_in_verification)
        check("Workout when Android closes the app", killed_in_workout)
        check("Workout from the pill and the lock screen", outside_the_app)
        check("Home screen widget", widget)
        check("Backup and coming back on a new phone", backup)
        check("Duel", duel)
        check("Event match", event)
        check("Back button in an event", event_back)
        check("World records and the back button", world)
        check("Own events", own_events)
        check("Sponsors, accounts and live video of an event", sponsors)
        check("The athlete's file for a sponsor", athlete_file)
        check("Judge of an event", event_judge)
        check("Match with a judge", match)
        check("Free, Pro, Ultra and an unlock code", plans)
        return
    check("Near you", near_you)
    check("World map", world_map)
    check("Club, its board as a link", club)
    check("Friends, their news as a link", friends)
    check("Real people in Compete", real_people)
    check("Signed links: another phone, a changed link, another organizer", signed_links)
    check("Turning the phone during the weekly challenge", weekly)
    check("Record a video without the camera permission", record_video)
    check("Back button on the big timer", big_timer)
    check("Exercise library and the back button", library)
    check("Own circuit", own_circuit)
    check("Kairo after a filmed set", kairo_form)
    check("Counting with the phone in the pocket", pocket_count)
    check("Counting an exercise by its rhythm", rhythm_count)
    check("Free Flow", free_flow)
    check("Gates and their opponents", gates)
    check("How well the phone counts", accuracy)
    check("A place for feedback", feedback)
    check("Next Move", next_move)
    check("Doc Kairo", kairo)
    check("One exercise at a time", one_at_a_time)
    check("How an exercise of the plan is done", look_in_the_plan)
    check("Athlete passport and the welcome", passport)
    check("One achievement as a card", achievements)
    check("Arc, ten seconds, chapter, comebacks, inside, yard", saga)
    check("Own photo on the passport and the profile", own_photo)
    check("Equipment and added weight", equipment)
    check("Flexibility and mobility", opening)


ROUTES = ["avatar_edit", "hub", "hub_quest", "hub_case", "hub_gates", "hub_squad", "hub_my_case", "hub_profile", "hub_passport", "hub_photo", "hub_levels", "hub_season", "hub_shop",
          "hub_crew", "hub_arena", "hub_report", "hub_near", "hub_map", "hub_weekly", "hub_kairo", "hub_next_move", "hub_muscles", "hub_record", "hub_settings", "hub_accuracy", "hub_feedback", "hub_pause", "hub_days", "hub_arc", "hub_ten", "hub_chapter", "hub_comebacks", "hub_inside", "hub_yard", "train_plan", "train_session", "train_result", "skills_path", "skills_all",
          "compete", "home_no_athlete"]


def spoken(node):
    return " ".join(filter(None, [n.get("text") or n.get("content-desc") for n in node.iter("node")])).strip()


def unlabelled(route):
    """Buttons a screen reader can't name, and touch targets under 48 dp (126 px on this phone)."""
    root = tree()
    for n in root.iter("node") if root is not None else []:
        box = bounds(n)
        if n.get("clickable") != "true" or n.get("package") != PKG or not box or box[3] > 2090 or box[1] < 260 or box[2] > 1075:
            continue  # another app, or cut off at the edge of the list
        w, h = box[2] - box[0], box[3] - box[1]
        if not spoken(n):
            problems.append(f"{route}: a button at {box} has no name for a screen reader")
        elif h < 110 or w < 110:
            print(f"small   {route}: '{spoken(n)[:40]}' is {w * 160 // 420} x {h * 160 // 420} dp")


def looks():
    day = '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="mode">{}</string></map>'

    def screens(prefix, audit=False):
        for route in ROUTES:
            def steps():
                open_route(route, wait=7)
                for _ in range(12):  # the first page of a new emulator can take longer: only the tabs are there
                    if set(texts()) - set(TABS):
                        break
                    time.sleep(2)
                    print(f"        {route} is still empty", flush=True)
                else:
                    raise Missing(f"nothing on the page: {texts()}")
                shot(f"{prefix}_{route}")
                if audit:
                    time.sleep(1)
                    unlabelled(route)
                swipe(0.79, 0.21, 400)
                time.sleep(2)
                shot(f"{prefix}_{route}_2")
            check(f"{prefix} {route}", steps)
        for tab in ("Events", "World"):
            def steps():
                open_route("compete", wait=7)
                tap(tab)
                shot(f"{prefix}_{tab.lower()}")
            check(f"{prefix} {tab}", steps)

    stop()
    seed("esf_theme.xml", day.format("LIGHT"), "shared_prefs")
    screens("day", audit=True)
    stop()
    seed("esf_theme.xml", day.format("DARK"), "shared_prefs")
    adb("shell", "settings", "put", "system", "font_scale", "1.8")
    screens("large")
    adb("shell", "settings", "put", "system", "font_scale", "1.0")
    tablets()


def tablets():
    """The screens for the store on a small tablet held upright and a big one on its side. They are a little taller than the
    9:16 and 16:9 Google Play asks for: store-pictures.py cuts off Android's bar with other apps' icons at the bottom."""
    stop()
    seed("esf_theme.xml", '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="mode">DARK</string><string name="colors">MYSTERY</string></map>', "shared_prefs")
    adb("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
    for size, width, height, density in (("7", 1080, 1920 + 120, 280), ("10", 1920, 1080 + 100, 240)):
        stop()
        adb("shell", "wm", "size", f"{width}x{height}")
        adb("shell", "wm", "density", str(density))
        time.sleep(4)
        for command in ("enter", "clock -e hhmm 0941", "notifications -e visible false", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4 -e fully true -e mobile hide"):
            adb("shell", f"am broadcast -a com.android.systemui.demo -e command {command}")
        for route in ("train_plan", "train_session", "skills_path", "hub_passport", "hub", "hub_gates", "hub_next_move", "compete"):
            def steps():
                open_route(route, wait=7)
                shot(f"tablet_{size}_{route}")
                with open(f"smoke/tablet_{size}_{route}.png", "rb") as f:
                    head = f.read(24)
                got = int.from_bytes(head[16:20], "big"), int.from_bytes(head[20:24], "big")
                if got != (width, height):
                    raise Missing(f"the picture is {got}, not {width}x{height}")
            check(f"tablet {size} {route}", steps)
    adb("shell", "wm", "size", "reset")
    adb("shell", "wm", "density", "reset")


# Name, width and height in dp, size of the text.
PHONES = [("small", 320, 568, 1.0), ("small_big_text", 320, 568, 1.3), ("redmi", 393, 851, 1.0), ("fold_closed", 344, 882, 1.0),
          ("fold_open", 690, 829, 1.0), ("sideways", 851, 393, 1.0), ("tablet", 800, 1280, 1.0)]
PHONE_ROUTES = ["home_no_athlete", "train_plan", "train_session", "skills", "compete", "compete_people", "compete_events", "compete_world", "hub",
                "hub_profile", "hub_quest", "hub_near", "hub_map", "hub_season", "hub_settings", "hub_accuracy", "hub_feedback", "hub_days", "hub_pause", "hub_flow", "hub_arena", "hub_kairo", "hub_next_move", "hub_muscles",
                "hub_friends", "hub_gates", "hub_achievements", "hub_project", "hub_arc", "hub_ten", "hub_chapter", "hub_inside"]


def squeezed(name, density):
    """Buttons that are off the screen or too thin to hit, and words written one letter under the other."""
    width, height = screen()
    dp = density / 160
    root = tree()
    for n in root.iter("node") if root is not None else []:
        box = bounds(n)
        if n.get("package") != PKG or not box or box[1] < 30 * dp:
            continue
        w, h = (box[2] - box[0]) / dp, (box[3] - box[1]) / dp
        text = n.get("text") or ""
        if len(text) > 3 and w < 24 and h > 3 * w:
            problems.append(f"{name}: '{text[:40]}' is squeezed to {w:.0f} x {h:.0f} dp")
        # What touches an edge is only cut off by the list it is in.
        if n.get("clickable") == "true" and w < 24 and box[0] > 2 and box[2] < width - 24 * dp and h > 24:
            problems.append(f"{name}: the button '{spoken(n)[:40]}' is only {w:.0f} dp wide")


def register_here(name):
    """The first pages of a new athlete, with the keyboard open: the way on must stay in reach."""
    adb("shell", "run-as", PKG, "mv", "files/athlete.json", "files/athlete.aside")
    adb("shell", "run-as", PKG, "rm", "-f", "files/athlete.json.bak", "files/session.json", "files/session.json.bak", "files/draft.json", "files/draft.json.bak")
    try:
        stop()
        adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--ez", "plain_athletes", "true")
        time.sleep(9)
        enter_name("Kai")
        shot(f"phone_{name}_register")
        tap("Continue", tries=4)
        tap("Create my athlete", tries=4)
        shot(f"phone_{name}_register_body")
        tap("Next", tries=4)
        expect("Start my test")
        shot(f"phone_{name}_register_ready")
        tap("Start my test", tries=4)
        shot(f"phone_{name}_test_intro")
        tap("Train first: 2 minutes", tries=8)
        shot(f"phone_{name}_quick")
        expect("Three quick questions")
    except Missing:
        shot(f"phone_{name}_register_stuck")  # check() takes its picture later, when the usual athlete is back
        raise
    finally:
        stop()
        adb("shell", "run-as", PKG, "rm", "-f", "files/draft.json", "files/draft.json.bak")
        adb("shell", "run-as", PKG, "mv", "files/athlete.aside", "files/athlete.json")
        open_route("hub", wait=5)  # check() wants the app running, now with the usual athlete


def workout_here(name):
    """Today's workout from Home, one exercise, and out again. On a phone on its side the tabs stand at the left, without names."""
    open_route("home_no_athlete", wait=7)
    missing = [t for t in TABS if not find(t)]
    if missing:
        raise Missing(f"these tabs are not on the screen: {missing}")
    tap("Train today", "Train again")
    tap("Start session", tries=20)
    expect("SESSION IN PROGRESS")
    # Its name depends on the first block. The steps of a move can begin with "Start" too, so no search for that word alone.
    tap("Start Main lifts", "Start Engine circuit", "Start the minute clock", "Start 12:00 countdown")
    shot(f"phone_{name}_round")
    tap("More", tries=10)  # the + next to the number of reps
    back()
    tap("Abandon")


def phones():
    for name, width, height, text in PHONES:
        density = 320 if width < 800 else 240
        adb("shell", "wm", "size", f"{width * density // 160}x{height * density // 160}")
        adb("shell", "wm", "density", str(density))
        adb("shell", "settings", "put", "system", "font_scale", str(text))
        time.sleep(4)
        for route in PHONE_ROUTES:
            def steps():
                open_route(route, wait=5)
                shot(f"phone_{name}_{route}")
                squeezed(f"{name} {route}", density)
            check(f"{name} {route}", steps)
        check(f"{name}: registration", lambda: register_here(name))
        check(f"{name}: a workout", lambda: workout_here(name))


def versions():
    api = adb("shell", "getprop", "ro.build.version.sdk").decode().strip()
    for route in PHONE_ROUTES:
        def steps():
            open_route(route, wait=7)
            shot(f"android{api}_{route}")
        check(f"Android API {api}: {route}", steps)
    check(f"Android API {api}: registration", lambda: register_here(f"android{api}"))
    check(f"Android API {api}: a workout", lambda: workout_here(f"android{api}"))


os.makedirs("smoke", exist_ok=True)
part = sys.argv[1]
adb("install", "-r", glob.glob("apk/*.apk")[0], timeout=300)
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(12)
stop()
athlete = open(".github/fixtures/athlete.json").read() if part != "looks" else subprocess.run(
    [sys.executable, ".github/scripts/elite-athlete.py"], capture_output=True, text=True, check=True).stdout
seed("athlete.json", athlete)
seed("growth.json", json.dumps({"gems": 200}))
adb("shell", "settings", "put", "secure", "show_ime_with_hard_keyboard", "1")  # the checks close the keyboard with Back
{"features": features, "features2": lambda: features(second=True), "looks": looks, "phones": phones, "versions": versions}[part]()
print(f"\n{len(problems)} problems" + "".join(f"\n- {p}" for p in problems))
sys.exit(1 if problems else 0)
