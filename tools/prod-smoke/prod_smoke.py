#!/usr/bin/env python3
"""Runs a release jar on a real (production) dedicated server together with a real storage mod.

1. installs the loader's server, adds the release jar, the storage mods (Modrinth) and Fabric API if needed
2. places the mods' blocks, fills them through hoppers, marks the mods as leaving and runs "pack loaded"
3. counts the items in the barrels with vanilla commands, not with Moving Day's own report
4. stops the server, REMOVES the storage mods, starts it again and counts once more

  prod_smoke.py --mc 1.21.1 --loader neoforge --loader-version 21.1.268 --jar path/to/movingday.jar --mods iron-chests

Meant for CI (.github/workflows/prod-smoke.yml). It downloads server files and writes eula=true into its work folder,
so running it means you accept the Minecraft EULA. Exit code 0 when every check passed.
"""
import argparse, json, re, secrets, shutil, socket, struct, subprocess, sys, time, urllib.parse, urllib.request, zipfile
from pathlib import Path

UA = {"User-Agent": "moving-day-ci"}
# Blocks to try per mod (mods not listed here: up to four chest-like blocks read from the jar); ids that do not exist in a version are skipped, but each mod needs at least one that works.
BLOCKS = {
    # no mod at all: marks two vanilla blocks as leaving (for loader versions the storage mods do not support)
    "vanilla": ["minecraft:trapped_chest", "minecraft:dispenser"],
    "iron-chests": ["ironchest:iron_chest", "ironchest:gold_chest", "ironchest:diamond_chest"],
    "storagedrawers": ["storagedrawers:oak_full_drawers_1", "storagedrawers:oak_full_drawers_2"],
    "sophisticated-storage": ["sophisticatedstorage:chest", "sophisticatedstorage:barrel"],
    "mekanism": ["mekanism:basic_bin", "mekanism:personal_chest", "mekanism:basic_fluid_tank", "mekanism:basic_energy_cube",
                 "mekanism:enrichment_chamber"],
    "create": ["create:item_vault", "create:depot", "create:fluid_tank", "create:creative_motor"],
    "create-fabric": ["create:item_vault", "create:depot", "create:fluid_tank", "create:creative_motor"],
    "travelersbackpack": ["travelersbackpack:standard"],
    "ae2": ["ae2:sky_stone_chest", "ae2:smooth_sky_stone_chest"],
    "functional-storage": ["functionalstorage:oak_1", "functionalstorage:oak_2"],
    "sophisticated-backpacks": ["sophisticatedbackpacks:backpack"],
}
BLOCKS["vanilla"] += ["minecraft:furnace"]


def lists(item, count):
    """An item list in the spellings different versions and mods use."""
    return [f'[{{Slot:0b,id:"minecraft:{item}",count:{count}}}]', f'[{{Slot:0b,id:"minecraft:{item}",Count:{count}b}}]']


# Blocks a hopper cannot fill: block data to merge (the first spelling that sticks wins), then either the items that must
# come out ("items") or the text that must be kept inside the block parcel ("keep": fluids, energy, locked machine slots).
FILL = {
    "mekanism:basic_fluid_tank": {"keep": ["minecraft:lava", "4321"], "data": [
        '{fluid_tanks:[{tank:0b,stored:{id:"minecraft:lava",amount:4321}}]}',
        '{FluidTanks:[{Tank:0b,stored:{FluidName:"minecraft:lava",Amount:4321}}]}']},
    "mekanism:basic_energy_cube": {"keep": ["123457"], "data": [
        '{energy_containers:[{container:0b,stored:123457L}]}', '{EnergyContainers:[{Container:0b,stored:"123457"}]}']},
    "mekanism:enrichment_chamber": {"keep": ["minecraft:diamond", "7"], "data": [
        '{items:[{slot:0b,item:{id:"minecraft:diamond",count:7}}]}', '{Items:[{Slot:0b,Item:{id:"minecraft:diamond",Count:7b}}]}']},
    "create:fluid_tank": {"keep": ["minecraft:water", "3210"], "data": [
        '{TankContent:{Fluid:{id:"minecraft:water",amount:3210}}}', '{TankContent:{FluidName:"minecraft:water",Amount:3210}}',
        '{TankContent:{Variant:{fluid:"minecraft:water"},Amount:3210L}}', '{TankContent:{variant:{fluid:"minecraft:water"},amount:3210L}}']},
    "create:creative_motor": {"keep": ["create:"], "data": ["{}"]},
    "create:depot": {"items": ("emerald", 12), "data": [
        '{HeldItem:{Item:{id:"minecraft:emerald",count:12}}}', '{HeldItem:{Item:{id:"minecraft:emerald",Count:12b}}}']},
    "travelersbackpack:standard": {"items": ("coal", 30), "data": [
        '{Backpack:{id:"travelersbackpack:standard",count:1,components:{"travelersbackpack:backpack_container":[{slot:0,item:{id:"minecraft:coal",count:30}}]}}}']
        + ['{Backpack:{tag:{Inventory:{Size:27,Items:[{Slot:0,id:"minecraft:coal",Count:30b}]}}}}',   # 1.20.1
           '{Inventory:{Size:39,Items:[{Slot:0,id:"minecraft:coal",Count:30b}]}}']},                   # 1.19.2 Forge
}
# Known limit: a placed Sophisticated Backpack has no block item, so it must be left exactly where it is.
LEFT = {"sophisticatedbackpacks:backpack"}
ITEMS = ["diamond", "emerald", "iron_ingot", "gold_ingot", "coal", "redstone", "lapis_lazuli", "bone", "string",
         "wheat", "paper", "leather"]
PER_BLOCK = 48
problems = []


def fail(msg):
    problems.append(msg)
    print("FAIL:", msg, flush=True)


def fetch(url, dest):
    for attempt in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
                Path(dest).write_bytes(r.read())
            return Path(dest)
        except Exception as e:
            if attempt == 3:
                raise
            print("retry", url, e)
            time.sleep(5)


def modrinth(slug, loader, mc, version=None):
    q = urllib.parse.urlencode({"loaders": json.dumps([loader]), "game_versions": json.dumps([mc])})
    for attempt in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(
                    f"https://api.modrinth.com/v2/project/{slug}/version?{q}", headers=UA), timeout=60) as r:
                found = json.load(r)
            break
        except Exception:
            if attempt == 3:
                raise
            time.sleep(5)
    if version:
        found = [v for v in found if v["version_number"] == version]
    if not found:
        raise SystemExit(f"no {slug} {version or ''} for {loader} {mc}")
    return found[0]


def curse(spec, mods):
    """slug=project:file, a file that is only on CurseForge."""
    slug, ids = spec.split("=")
    project, file = ids.split(":")
    print("mod", slug, "CurseForge file", file)
    fetch(f"https://www.cursemaven.com/curse/maven/{slug}-{project}/{file}/{slug}-{project}-{file}.jar", mods / f"{slug}-{file}.jar")
    return slug


def add_mod(slug, args, mods, seen, version=None):
    v = modrinth(slug, args.loader, args.mc, version)
    if v["project_id"] in seen:
        return
    seen.add(v["project_id"])
    f = next((f for f in v["files"] if f["primary"]), v["files"][0])
    print("mod", slug, v["version_number"], f["filename"])
    fetch(f["url"], mods / f["filename"])
    if slug not in BLOCKS:
        with zipfile.ZipFile(mods / f["filename"]) as z:
            ids = [m.groups() for m in (re.fullmatch(r"assets/([a-z0-9_.-]+)/blockstates/([a-z0-9_/.-]+)\.json", n)
                                        for n in z.namelist()) if m]
        BLOCKS[slug] = [f"{ns}:{name}" for ns, name in ids if re.search("chest|barrel|crate|drawer", name)][:4]
    for d in v["dependencies"]:
        if d["dependency_type"] == "required" and d.get("project_id"):
            add_mod(d["project_id"], args, mods, seen)


class Server:
    def __init__(self, args, work):
        self.args, self.work, self.n = args, work, 0
        self.password = secrets.token_hex(12)

    def install(self):
        a, w = self.args, self.work
        if a.loader == "fabric":
            fetch(f"https://meta.fabricmc.net/v2/versions/loader/{a.mc}/{a.loader_version}/1.1.0/server/jar", w / "server.jar")
            self.cmd = ["java", "-Xmx3G", "-jar", "server.jar", "nogui"]
        else:
            if a.loader == "forge":
                v = f"{a.mc}-{a.loader_version}"
                url = f"https://maven.minecraftforge.net/net/minecraftforge/forge/{v}/forge-{v}-installer.jar"
            else:
                v = a.loader_version
                url = f"https://maven.neoforged.net/releases/net/neoforged/neoforge/{v}/neoforge-{v}-installer.jar"
            fetch(url, w / "installer.jar")
            subprocess.run(["java", "-jar", "installer.jar", "--installServer"], cwd=w, check=True, stdout=subprocess.DEVNULL)
            argfile = next(w.glob("libraries/net/*/*/*/unix_args.txt"))
            # fml.queryResult: Forge asks before loading a world with a removed mod; a server owner answers "confirm".
            self.cmd = ["java", "-Xmx3G", "-Dfml.queryResult=confirm", f"@{argfile.relative_to(w).as_posix()}", "nogui"]
        (w / "eula.txt").write_text("eula=true\n")
        (w / "server.properties").write_text("\n".join([
            "enable-rcon=true", "rcon.port=25575", f"rcon.password={self.password}", "broadcast-rcon-to-ops=false",
            "online-mode=false", "level-type=minecraft\\:flat", "generate-structures=false", "spawn-monsters=false",
            "difficulty=peaceful", "view-distance=4", "simulation-distance=4", "pause-when-empty-seconds=0",
            "max-tick-time=-1", "sync-chunk-writes=false"]) + "\n")

    def start(self):
        self.n += 1
        self.log = self.work / f"console-{self.n}.log"
        self.proc = subprocess.Popen(self.cmd, cwd=self.work, stdout=open(self.log, "wb"), stderr=subprocess.STDOUT,
                                     stdin=subprocess.DEVNULL)
        end = time.time() + 420
        while time.time() < end:
            if self.proc.poll() is not None:
                raise RuntimeError(f"server start {self.n} exited with code {self.proc.returncode}")
            if "RCON running" in self.text():
                print(f"server start {self.n}: up", flush=True)
                return
            time.sleep(1)
        raise RuntimeError(f"server start {self.n} timed out")

    def text(self):
        return self.log.read_text("utf-8", "replace") if self.log.exists() else ""

    def rcon(self, command, quiet=False):
        def packet(i, t, body):
            b = struct.pack("<ii", i, t) + body.encode() + b"\0\0"
            return struct.pack("<i", len(b)) + b

        def read(s):
            def exactly(n):
                out = b""
                while len(out) < n:
                    part = s.recv(n - len(out))
                    if not part:
                        raise IOError("rcon closed")
                    out += part
                return out
            body = exactly(struct.unpack("<i", exactly(4))[0])
            return struct.unpack("<i", body[:4])[0], body[8:-2].decode("utf-8", "replace")
        with socket.create_connection(("127.0.0.1", 25575), 30) as s:
            s.settimeout(120)
            s.sendall(packet(1, 3, self.password))
            if read(s)[0] == -1:
                raise IOError("rcon login failed")
            s.sendall(packet(2, 2, command))
            out = read(s)[1]
            if len(out) >= 4096 or command.startswith("data get"):  # long answers come in several packets
                s.settimeout(1)
                try:
                    while True:
                        out += read(s)[1]
                except (socket.timeout, IOError):
                    pass
        if not quiet:
            print(f"> {command}\n  {out.strip()[:700]}", flush=True)
        return out

    def stop(self):
        self.rcon("save-all flush", True)
        self.rcon("stop", True)
        code = self.proc.wait(180)
        print("server stopped, exit code", code)

    def check_log(self):
        text = self.text()
        for bad in ("Mixin apply failed", "NoSuchMethodError", "NoSuchFieldError", "NoClassDefFoundError", "AbstractMethodError"):
            for line in text.splitlines():
                if bad in line and "io.netty" not in line:  # netty's native probing on NeoForge 26.x, harmless
                    fail(f"start {self.n}: {line[:300]}")
                    break
        for line in text.splitlines():
            if re.search(r"(ERROR|FATAL).*moving ?day|moving ?day.*(ERROR|FATAL)", line, re.I):
                fail(f"start {self.n}: {line[:300]}")
        for r in self.work.glob("crash-reports/*"):
            fail("crash report: " + r.name)


def stacks(snbt):
    """The top-level entries of an SNBT list, with everything nested deeper cut out (so parcel contents do not count)."""
    out, depth, cur = [], 0, ""
    for c in snbt[snbt.find("["):] if "[" in snbt else "":
        if c in "{[":
            depth += 1
        if depth <= 2:
            cur += c
        if c in "}]":
            depth -= 1
            if depth == 1:
                out.append(cur)
                cur = ""
            if depth == 0:
                break
    return out


def count(server, x, item):
    """Items of one kind in every container of the column above the platform (vanilla /data only)."""
    total = 0
    for y in range(100, 106):
        for stack in stacks(server.rcon(f"data get block {x} {y} 8 Items", True)):
            if re.search(r'id: "minecraft:' + item + '"', stack):
                m = re.search(r"\bcount: (\d+)|\bCount: (\d+)b", stack)
                total += int(m.group(1) or m.group(2)) if m else 1
    return total


def main():
    p = argparse.ArgumentParser()
    for n in ("mc", "loader", "loader-version", "jar", "mods"):
        p.add_argument("--" + n, required=True)
    p.add_argument("--fabric-api")
    p.add_argument("--work", default="prod-smoke-work")
    args = p.parse_args()
    work = Path(args.work)
    if work.exists():
        raise SystemExit(f"{work} already exists")
    preset = {}
    mods = work / "mods"
    mods.mkdir(parents=True)
    shutil.copy(args.jar, mods)
    seen = set()
    if args.loader == "fabric":
        add_mod("fabric-api", args, mods, seen, args.fabric_api)
    keep = {f.name for f in mods.iterdir()}
    slugs = args.mods.split(",")
    for slug in slugs:
        if "=" in slug:
            curse(slug, mods)
        elif slug != "vanilla":
            add_mod(slug, args, mods, seen)
    slugs = [s.split("=")[0] for s in slugs]
    if "vanilla" in slugs:
        config = work / "config" / "movingday"
        config.mkdir(parents=True)
        (config / "plan.json").write_text(json.dumps({"formatVersion": 1, "pack": {"name": "Smoke", "version": "1.0"},
            "leaving": [{"match": "block:" + b, "removedIn": "2.0", "blocks": "pack", "items": "parcel"}
                        for b in BLOCKS["vanilla"]]}))
    server = Server(args, work)
    server.install()
    server.start()

    server.rcon("forceload add 0 0 207 15")
    server.rcon("fill 0 99 6 207 99 10 minecraft:stone")
    placed, kept, stay, x, item_no = [], [], [], 2, 0
    for slug in slugs:
        ok = 0
        for block in BLOCKS[slug]:
            out = server.rcon(f"setblock {x} 100 8 {block}")
            if "Changed the block" not in out:
                continue
            if block in LEFT:
                stay.append((block, x))
                ok += 1
                x += 4
                continue
            if block in FILL:
                fill = FILL[block]
                tokens = fill.get("keep") or ["minecraft:" + fill["items"][0]]
                for data in fill["data"]:
                    server.rcon(f"data merge block {x} 100 8 {data}", True)
                    now = server.rcon(f"data get block {x} 100 8", True)
                    if all(tok in now for tok in tokens):
                        break
                else:
                    print(f"{block} data: {now[:1500]}")
                    fail(f"{block}: could not be filled for the test")
                    server.rcon(f"setblock {x} 100 8 minecraft:air", True)
                    continue
                if "keep" in fill:
                    kept.append((block, x, tokens))
                    print(f"{block}: filled, must keep {tokens}")
                else:
                    placed.append((slug, block, x, fill["items"][0]))
                    preset[x] = fill["items"][1]
                ok += 1
                x += 4
                continue
            item = ITEMS[item_no % len(ITEMS)]
            item_no += 1
            server.rcon(f'setblock {x} 101 8 minecraft:hopper{{Items:[{{Slot:0b,id:"minecraft:{item}",Count:{PER_BLOCK}b,count:{PER_BLOCK}}}]}}')
            placed.append((slug, block, x, item))
            ok += 1
            x += 4
        if not ok:
            fail(f"{slug}: none of its blocks could be placed")
    end = time.time() + 90
    while time.time() < end and any(hopper_left(server, px, it) for _, _, px, it in placed if px not in preset):
        time.sleep(2)
    expected = dict(preset)
    for slug, block, px, item in placed:
        if px in preset:
            print(f"{block}: {preset[px]} {item} inside")
            continue
        left = hopper_left(server, px, item)
        expected[px] = PER_BLOCK - left
        server.rcon(f"data merge block {px} 101 8 {{Items:[]}}", True)
        server.rcon(f"setblock {px} 101 8 minecraft:air", True)
        print(f"{block}: {expected[px]} {item} inside")
    server.rcon("kill @e[type=item]", True)
    for slug in slugs:
        if not any(s == slug and expected[px] for s, _, px, _ in placed) \
                and not any(b in BLOCKS[slug] for b, *_ in kept + stay):
            fail(f"{slug}: none of its blocks took any items, nothing was tested")

    if kept or preset:
        # /data only changes the saved form; some mods keep a live copy that is read when the block loads
        server.stop()
        server.start()
        time.sleep(3)
        for block, px, tokens in kept + [(b, px, ["minecraft:" + it]) for _, b, px, it in placed if px in preset]:
            now = server.rcon(f"data get block {px} 100 8", True)
            if not all(tok in now for tok in tokens):
                fail(f"{block}: lost its test contents in a normal restart: {now[:900]}")

    for ns in sorted({b.split(":")[0] for b in [p[1] for p in placed] + [k[0] for k in kept] + [e[0] for e in stay]} - {"minecraft"}):
        if "ERROR" in server.rcon(f"movingday plan add mod {ns}").upper():
            fail("plan add failed for " + ns)
    server.rcon("movingday plan validate")
    server.rcon("movingday scan loaded")
    time.sleep(5)
    server.rcon("movingday pack loaded")
    end = time.time() + 120
    while "Packing started" not in server.rcon("movingday pack loaded confirm i-have-a-backup", True):
        if time.time() > end:
            fail("pack loaded never started")
            break
        time.sleep(1)
    end = time.time() + 180
    while "No jobs are running" not in server.rcon("movingday jobs", True):
        if time.time() > end:
            fail("the pack job did not finish")
            break
        time.sleep(1)
    print(server.rcon("movingday report"))

    def verify(when):
        for slug, block, px, item in placed:
            got = count(server, px, item)
            mark = "ok" if got == expected[px] else "WRONG"
            print(f"{when}: {block}: {got}/{expected[px]} {item} in vanilla barrels - {mark}")
            if got != expected[px]:
                server.rcon(f"data get block {px} 100 8")
                fail(f"{when}: {block} has {got} of {expected[px]} {item}")
            if "successful" not in server.rcon(f"execute if block {px} 100 8 minecraft:barrel", True).lower() \
                    and "passed" not in server.rcon(f"execute if block {px} 100 8 minecraft:barrel", True).lower():
                fail(f"{when}: {block} did not become a barrel")
        for block, px, tokens in kept:
            inside = server.rcon(f"data get block {px} 100 8 Items", True)
            ok = "movingday:parcel" in inside and all(tok in inside for tok in tokens)
            print(f"{when}: {block}: {tokens} kept in the block parcel - {'ok' if ok else 'WRONG'}")
            if not ok:
                fail(f"{when}: {block} parcel does not hold {tokens}: {inside[:900]}")
        if when == "after packing":
            for block, px in stay:
                if not re.search("successful|passed", server.rcon(f"execute if block {px} 100 8 {block}", True), re.I):
                    fail(f"{block} should have been left in place")
                print(f"{block}: left in place (known limit)")
    verify("after packing")
    server.stop()
    server.check_log()

    removed = [f for f in mods.iterdir() if f.name not in keep]
    away = work / "mods-removed"
    away.mkdir()
    for f in removed:
        shutil.move(f, away / f.name)
    print("removed from the server:", ", ".join(f.name for f in removed))
    server.start()
    server.rcon("forceload query", True)
    time.sleep(3)
    verify("after removing the mod")
    server.rcon("movingday plan validate")
    server.stop()
    server.check_log()

    if removed:
        for f in list(away.iterdir()):
            shutil.move(f, mods / f.name)
        server.start()
        time.sleep(3)
        verify("after installing the mod again")
        server.stop()
        server.check_log()


def hopper_left(server, x, item):
    out = server.rcon(f"data get block {x} 101 8 Items", True)
    m = re.search(r"\bcount: (\d+)|\bCount: (\d+)b", out)
    return int(m.group(1) or m.group(2)) if m else 0


if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        fail(f"{type(e).__name__}: {e}")
        for log in sorted(Path(".").glob("prod-smoke-work/console-*.log")):
            print("==== tail of", log)
            print("\n".join(log.read_text("utf-8", "replace").splitlines()[-60:]))
    print("\nRESULT:", "PASS" if not problems else "FAIL\n - " + "\n - ".join(problems))
    sys.exit(1 if problems else 0)
