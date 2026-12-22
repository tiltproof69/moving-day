#!/usr/bin/env python3
"""Plays Moving Day in a real singleplayer game (client with its integrated server) and counts the items afterwards.

1. a dedicated server with the release jar makes a world with filled vanilla containers that a plan marks as leaving
2. the game client opens that world; a data pack scans, packs everything and opens a block parcel in the player's hand
3. the client is closed like a player would (window close), so the world is saved by the integrated server
4. the dedicated server opens the world again and the items are counted with vanilla commands

  singleplayer_smoke.py --mc 1.21.1 --build 1.21.1 --loader neoforge --loader-version 21.1.268 --jar path/to/movingday.jar

Needs a display (CI: xvfb), openbox and wmctrl. Running it means you accept the Minecraft EULA. Exit code 0 when all checks passed.
"""
import argparse, gzip, json, os, shutil, struct, subprocess, sys, time
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
import prod_smoke as ps

CHESTS = [(2, "minecraft:trapped_chest", "diamond", 48), (6, "minecraft:dispenser", "emerald", 40),
          (10, "minecraft:trapped_chest", "coal", 64), (14, "minecraft:furnace", "iron_ingot", 33)]
PLAN = {"formatVersion": 1, "pack": {"name": "Smoke", "version": "1.0"}, "leaving": [
    {"match": "block:" + b, "removedIn": "2.0", "blocks": "pack", "items": "parcel"}
    for b in sorted({c[1] for c in CHESTS})] + [{"match": "item:minecraft:nether_star", "removedIn": "2.0", "items": "parcel"}]}
# --mods: blocks whose contents can only travel inside the parcel. Opened in game, the item must still hold them.
MODDED = [(18, "mekanism:basic_fluid_tank", '{fluid_tanks:[{tank:0b,stored:{id:"minecraft:lava",amount:4321}}]}', b"amount", 4321, ">i"),
          (22, "mekanism:basic_energy_cube", "{energy_containers:[{container:0b,stored:123457L}]}", b"stored", 123457, ">q"),
          (26, "create:fluid_tank", '{TankContent:{Fluid:{id:"minecraft:water",amount:3210}}}', b"amount", 3210, ">i")]
LOAD = ["scoreboard objectives add smoke dummy", "scoreboard players set t smoke 0"]
CHESTS_DONE = [c[0] for c in CHESTS]
STEPS = {
    60: ["give @a minecraft:nether_star 3", "execute as @a at @s run movingday"],
    100: ["execute as @a at @s run movingday scan me", "execute as @a at @s run movingday scan here 16"],
    140: ["movingday scan loaded", "say SMOKE scanned"],
    200: ["movingday pack loaded"],
    260: ["movingday pack loaded confirm i-have-a-backup", "say SMOKE pack started"],
    # 1000: only reached once every block is a barrel (see tick)
    1000: ["item replace entity @a weapon.offhand from block 2 100 8 container.1",
           "item replace entity @a hotbar.1 from block 6 100 8 container.1"],
    1020: ["execute as @a at @s run movingday unpack me"],
    1040: ["execute as @a at @s run movingday report", "save-all"],
    1060: ["say SMOKE DONE"],
}


def datapack(world):
    root = world / "datapacks" / "smoke"
    # both folder spellings (1.21 renamed them) and every pack format
    for functions, tags in (("functions", "tags/functions"), ("function", "tags/function")):
        d = root / "data" / "smoke" / functions
        d.mkdir(parents=True)
        (d / "load.mcfunction").write_text("\n".join(LOAD) + "\n")
        tick = ["execute if entity @a if score t smoke matches ..299 run scoreboard players add t smoke 1",
                "execute if score t smoke matches 1000.. run scoreboard players add t smoke 1"]
        tick.append("execute if score t smoke matches 300 " + " ".join(
            f"if block {x} 100 8 minecraft:barrel" for x in CHESTS_DONE) + " run scoreboard players set t smoke 999")
        tick.append("execute if score t smoke matches 999 run scoreboard players set t smoke 1000")
        for n, commands in STEPS.items():
            (d / f"s{n}.mcfunction").write_text("\n".join(c for c in commands if c != "save-all") + "\n")
            tick.append(f"execute if score t smoke matches {n} run function smoke:s{n}")
        (d / "tick.mcfunction").write_text("\n".join(tick) + "\n")
        t = root / "data" / "minecraft" / tags
        t.mkdir(parents=True)
        for name in ("load", "tick"):
            (t / f"{name}.json").write_text(json.dumps({"values": [f"smoke:{name}"]}))
    return root


def main():
    p = argparse.ArgumentParser()
    for n in ("mc", "build", "loader", "loader-version", "jar"):
        p.add_argument("--" + n, required=True)
    p.add_argument("--data-format", required=True)
    p.add_argument("--fabric-api")
    p.add_argument("--work", default="prod-smoke-work")
    p.add_argument("--gradle-java", default=os.environ.get("GRADLE_JAVA_HOME", ""))
    p.add_argument("--mods", default="", help="NeoForge 1.21.1 only: mekanism,create")
    args = p.parse_args()
    modded = MODDED if args.mods else []
    if modded:
        PLAN["leaving"] += [{"match": "mod:" + m, "removedIn": "2.0", "blocks": "pack", "items": "parcel"} for m in args.mods.split(",")]
        STEPS[1000] += [f"item replace entity @a hotbar.{4 + i} from block {b[0]} 100 8 container.1" for i, b in enumerate(modded)]
        CHESTS_DONE.extend(b[0] for b in modded)
    work = Path(args.work).absolute()
    mods = work / "mods"
    mods.mkdir(parents=True)
    shutil.copy(args.jar, mods)
    if args.loader == "fabric":
        ps.add_mod("fabric-api", args, mods, set(), args.fabric_api)
    for m in filter(None, args.mods.split(",")):
        ps.add_mod(m, args, mods, set())
    (work / "config" / "movingday").mkdir(parents=True)
    (work / "config" / "movingday" / "plan.json").write_text(json.dumps(PLAN))
    s = ps.Server(args, work)
    s.install()
    s.start()
    s.rcon("forceload add 0 0 31 15")
    s.rcon("fill 0 99 0 31 99 15 minecraft:stone")
    s.rcon("setworldspawn 8 100 12")
    for x, block, item, n in CHESTS:
        s.rcon(f"setblock {x} 100 8 {block}")
        for items in ps.lists(item, n):
            s.rcon(f"data merge block {x} 100 8 {{Items:{items}}}", True)
            if ps.count(s, x, item) == n:
                break
        else:
            ps.fail(f"could not fill {block} at {x}")
    for x, block, data, *_ in modded:
        s.rcon(f"setblock {x} 100 8 {block}")
        s.rcon(f"data merge block {x} 100 8 {data}")
    s.stop()

    world = work / "world"
    root = datapack(world)
    major = int(args.data_format.split(".")[0])
    (root / "pack.mcmeta").write_text(json.dumps({"pack": {"description": "smoke", "pack_format": major,
        **({"min_format": major, "max_format": major} if major >= 82 else {})}}))
    game = Path("mc") / args.build / args.loader / "runs" / "client"
    shutil.rmtree(game, ignore_errors=True)   # CI checkout only: never exists before
    (game / "saves").mkdir(parents=True)
    shutil.copytree(world, game / "saves" / "smoke")
    shutil.copytree(work / "config" / "movingday", game / "config" / "movingday")
    if modded:
        shutil.copytree(mods, game / "mods", ignore=shutil.ignore_patterns("movingday-*"))
    (game / "options.txt").write_text("\n".join(["pauseOnLostFocus:false", "onboardAccessibility:false", "tutorialStep:none",
        "narrator:0", "renderDistance:3", "simulationDistance:5", "maxFps:20", "skipMultiplayerWarning:true",
        "joinedFirstServer:true", "graphicsMode:0", "soundCategory_master:0.0"]) + "\n")
    if args.loader == "neoforge":   # the loader's splash window needs a real graphics driver, the game itself does not
        (game / "config" / "fml.toml").write_text("earlyWindowControl = false\n")
    env = dict(os.environ, MOVINGDAY_OPEN_WORLD="smoke")
    env["JAVA_TOOL_OPTIONS"] = "-Drenderpearl.vulkan.allowcpudevice=true"   # Minecraft 26.4 skips software graphics without it
    if args.loader == "fabric":
        env.pop("CI", None)   # with CI set, Fabric Loom starts the game on a virtual screen of its own
    if args.gradle_java:
        env["JAVA_HOME"] = args.gradle_java
    wm = subprocess.Popen(["openbox"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)   # closes windows like a desktop does
    log = work / "console-client.log"
    for attempt in range(4):   # downloading the game assets sometimes fails on CI
        client = subprocess.Popen(["./gradlew", f":{args.loader}:runClient", "-PopenWorld=smoke", "--no-daemon", "--console=plain"],
                                  cwd=Path("mc") / args.build, env=env, stdout=open(log, "wb"), stderr=subprocess.STDOUT)
        start_by = time.time() + 900
        while client.poll() is None and time.time() < start_by and "Setting user" not in log.read_text("utf-8", "replace"):
            time.sleep(1)
        if client.poll() is None or "ownload" not in log.read_text("utf-8", "replace"):
            break
        print("the game did not start (failed download), trying again", flush=True)
        time.sleep(30)
    end = time.time() + 900
    done = False
    while time.time() < end and client.poll() is None:
        if "SMOKE DONE" in log.read_text("utf-8", "replace"):
            done = True
            break
        time.sleep(2)
    subprocess.run(["import", "-window", "root", str(work / "client.png")], check=False)
    if not done:
        ps.fail("the singleplayer game never finished the test steps")
        print("\n".join(log.read_text("utf-8", "replace").splitlines()[-90:]))
    time.sleep(3)
    for attempt in range(10):   # ask politely, like clicking the X, until the game starts to stop
        if "Stopping" in log.read_text("utf-8", "replace") or client.poll() is not None:
            break
        windows = subprocess.run(["wmctrl", "-l"], capture_output=True, text=True)
        print("open windows:", windows.stdout.strip() or windows.stderr.strip(), flush=True)
        for line in windows.stdout.splitlines():
            if "Minecraft" in line:
                subprocess.run(["wmctrl", "-i", "-c", line.split()[0]], check=False)
        time.sleep(6)
    try:
        client.wait(180)
    except subprocess.TimeoutExpired:
        client.kill()
        ps.fail("the client did not close")
    wm.terminate()
    text = log.read_text("utf-8", "replace")
    print("\n".join(l for l in text.splitlines() if "SMOKE" in l or "oving Day" in l)[:6000])
    if "Stopping singleplayer server" not in text and "Stopping server" not in text:
        ps.fail("the integrated server was not stopped cleanly")
    for bad in ("Mixin apply failed", "NoSuchMethodError", "NoClassDefFoundError: com/marvv", "---- Minecraft Crash Report"):
        if bad in text:
            ps.fail("client log: " + bad)
    if done:
        shutil.move(world, work / "world-before")
        shutil.copytree(game / "saves" / "smoke", world)
        shutil.rmtree(world / "datapacks" / "smoke")
        s.start()
        time.sleep(3)
        for x, block, item, n in CHESTS:
            got = ps.count(s, x, item)
            print(f"after singleplayer: {block}: {got}/{n} {item} in vanilla barrels")
            if got != n:
                ps.fail(f"{block} at {x} has {got} of {n} {item}")
                s.rcon(f"data get block {x} 100 8")
        s.stop()
        s.check_log()
        # the player's own inventory: both block parcels were opened back into the original blocks
        raw = b""
        for f in list(world.rglob("*.dat")):
            if "playerdata" in f.parts or "players" in f.parts:
                raw += gzip.decompress(f.read_bytes())
        for want in (b"minecraft:trapped_chest", b"minecraft:dispenser", b"minecraft:nether_star"):
            if want not in raw:
                ps.fail(f"the player's inventory has no {want.decode()} ({len(raw)} bytes of player data)")
        for x, block, data, key, value, fmt in modded:
            kept = block.encode() in raw and (key + struct.pack(fmt, value) in raw or struct.pack(fmt, value) in raw)
            print(f"opened parcel: {block} with {value} inside - {'ok' if kept else 'WRONG'}")
            if not kept:
                ps.fail(f"the opened {block} does not hold {value}")
        if b"movingday:parcel" in raw:
            ps.fail("a parcel in the player's inventory was not opened")
        print("player inventory checked,", len(raw), "bytes")


if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        ps.fail(f"{type(e).__name__}: {e}")
    print("\nRESULT:", "PASS" if not ps.problems else "FAIL\n - " + "\n - ".join(ps.problems))
    sys.exit(1 if ps.problems else 0)
