import os
import shutil
import subprocess
import time
import urllib.request
import re
import threading

# Configuration
MC_VERSION = "1.21.1"
FABRIC_LOADER_VERSION = "0.16.10"
FABRIC_INSTALLER_VERSION = "1.0.1"

# Mod URLs
CHUNKY_URL = "https://cdn.modrinth.com/data/fALzjamp/versions/RVFHfo1D/Chunky-Fabric-1.4.23.jar"
FABRIC_API_URL = "https://cdn.modrinth.com/data/P7dR8mSH/versions/yGAe1owa/fabric-api-0.116.9%2B1.21.1.jar"

# Absolute paths to your local JARs
C2ME_JAR_PATH = r"c:\Users\hebat\Downloads\c2me-fabric-mc1.21.1-0.3.0+alpha.0.362.jar"
ATLAS_JAR_PATH = r"c:\Users\hebat\Downloads\atlas-0.1.0-alpha (1).jar"

if not os.path.exists(C2ME_JAR_PATH):
    raise FileNotFoundError(f"C2ME jar not found at {C2ME_JAR_PATH}")

if not os.path.exists(ATLAS_JAR_PATH):
    raise FileNotFoundError(f"Atlas jar not found at {ATLAS_JAR_PATH}")

ENVIRONMENTS = {
    "Vanilla": {
        "dir": "benchmark/vanilla",
        "mods": [("chunky.jar", CHUNKY_URL), ("fabric-api.jar", FABRIC_API_URL)],
    },
    "C2ME": {
        "dir": "benchmark/c2me",
        "mods": [
            ("chunky.jar", CHUNKY_URL),
            ("fabric-api.jar", FABRIC_API_URL),
            ("c2me.jar", C2ME_JAR_PATH),
        ],
    },
    "ATLAS": {
        "dir": "benchmark/atlas",
        "mods": [
            ("chunky.jar", CHUNKY_URL),
            ("fabric-api.jar", FABRIC_API_URL),
            ("atlas.jar", ATLAS_JAR_PATH),
        ],
    },
}


def download_file(url, dest):
    if not os.path.exists(dest):
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req) as response, open(dest, "wb") as out_file:
            shutil.copyfileobj(response, out_file)


def setup_environments():
    print("Setting up dependencies...")
    fabric_server_url = (
        f"https://meta.fabricmc.net/v2/versions/loader/"
        f"{MC_VERSION}/{FABRIC_LOADER_VERSION}/{FABRIC_INSTALLER_VERSION}/server/jar"
    )
    download_file(fabric_server_url, "fabric-server.jar")

    os.makedirs("cache", exist_ok=True)
    download_file(CHUNKY_URL, "cache/chunky.jar")
    download_file(FABRIC_API_URL, "cache/fabric-api.jar")

    for name, config in ENVIRONMENTS.items():
        env_dir = config["dir"]
        if os.path.exists(env_dir):
            shutil.rmtree(env_dir)

        os.makedirs(os.path.join(env_dir, "mods"), exist_ok=True)
        shutil.copy("fabric-server.jar", os.path.join(env_dir, "server.jar"))

        with open(os.path.join(env_dir, "eula.txt"), "w", encoding="utf-8") as f:
            f.write("eula=true\n")

        with open(
            os.path.join(env_dir, "server.properties"), "w", encoding="utf-8"
        ) as f:
            f.write("sync-chunk-writes=false\n")
            f.write("online-mode=false\n")
            f.write("level-type=flat\n")
            f.write("view-distance=32\n")
            f.write("spawn-protection=0\n")
            f.write("generate-structures=false\n")

        for mod_name, mod_src in config["mods"]:
            dest_path = os.path.join(env_dir, "mods", mod_name)
            if isinstance(mod_src, str) and mod_src.startswith("http"):
                shutil.copy(f"cache/{mod_name}", dest_path)
            else:
                shutil.copy(mod_src, dest_path)


def run_test(name, config):
    env_dir = config["dir"]
    print(f"\n--- Running benchmark for {name} ---")

    results = {
        "Boot Time (s)": "N/A",
        "Total Time": "N/A",
        "CPS": "N/A",
        "Status": "Failed",
    }

    cmd = ["java", "-Xmx4G", "-Xms4G", "-jar", "server.jar", "nogui"]
    process = subprocess.Popen(
        cmd,
        cwd=env_dir,
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        bufsize=1,
    )

    server_ready = False
    chunky_finished = False

    def log_reader():
        nonlocal server_ready, chunky_finished
        boot_pattern = re.compile(r"Done \((.*?)s\)!")
        chunky_finish_pattern = re.compile(
            r"Task finished.*Total time:\s*([0-9:]+\.?[0-9]*)\.?"
        )

        try:
            for line in process.stdout:
                line = line.strip()
                print(f"[{name}] {line}")

                if not server_ready:
                    boot_match = boot_pattern.search(line)
                    if boot_match:
                        results["Boot Time (s)"] = boot_match.group(1)
                        server_ready = True

                if "Task finished" in line and "Chunky" in line:
                    match = chunky_finish_pattern.search(line)
                    if match:
                        results["Total Time"] = match.group(1).strip()
                        cps_match = re.search(
                            r"Average speed:\s*([\d.]+)\s*cps", line
                        )
                        if cps_match:
                            results["CPS"] = cps_match.group(1)
                        else:
                            results["CPS"] = "Calculated"

                        chunky_finished = True
                        results["Status"] = "Success"
                        process.stdin.write("stop\n")
                        process.stdin.flush()
        except Exception:
            pass

    reader_thread = threading.Thread(target=log_reader)
    reader_thread.daemon = True
    reader_thread.start()

    start_wait = time.time()
    while not server_ready and time.time() - start_wait < 300:
        time.sleep(1)

    if not server_ready:
        process.terminate()
        return results

    commands = [
        "chunky world world\n",
        "chunky shape circle\n",
        "chunky center 0 0\n",
        "chunky radius 1000\n",
        "chunky start\n",
        "chunky confirm\n",
    ]

    try:
        for cmd in commands:
            process.stdin.write(cmd)
            process.stdin.flush()
            time.sleep(2)
    except Exception:
        process.terminate()
        return results

    gen_start = time.time()
    while not chunky_finished and time.time() - gen_start < 1800:
        time.sleep(5)

    if not chunky_finished:
        process.terminate()

    try:
        process.wait(timeout=60)
    except subprocess.TimeoutExpired:
        process.kill()

    return results


def generate_report(results):
    with open("results.md", "w", encoding="utf-8") as f:
        f.write("# Chunk Generation Benchmark Results\n\n")
        f.write(
            "| Environment | Status | Boot Time (s) | Total Generation Time | CPS |\n"
        )
        f.write("|-------------|--------|---------------|-----------------------|-----|\n")
        for name in ["Vanilla", "C2ME", "ATLAS"]:
            res = results.get(name, {})
            f.write(
                f"| {name} | {res.get('Status', 'N/A')} | "
                f"{res.get('Boot Time (s)', 'N/A')} | "
                f"{res.get('Total Time', 'N/A')} | {res.get('CPS', 'N/A')} |\n"
            )


if __name__ == "__main__":
    setup_environments()
    all_results = {}
    for name, config in ENVIRONMENTS.items():
        all_results[name] = run_test(name, config)
    generate_report(all_results)
    print("\nBenchmark Complete. See results.md")

