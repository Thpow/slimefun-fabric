import sys, os, json, re, time, subprocess, urllib.request

name, repo, taskfile, models, maxiters = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4].split(","), int(sys.argv[5])
API = "http://localhost:20128/v1/chat/completions"
LOG = open(os.path.join("C:/Users/thoma/omniworkers", name + ".log"), "a", encoding="utf-8", buffering=1)
cur = [0]

def log(m):
    LOG.write("[%s] %s\n" % (time.strftime("%H:%M:%S"), m))

def git(args, cwd):
    return subprocess.run(["git"] + args, cwd=cwd, capture_output=True, text=True, timeout=120)

def readfiles(paths):
    out = []
    for p in paths:
        fp = os.path.join(repo, p)
        if os.path.exists(fp):
            c = open(fp, encoding="utf-8", errors="replace").read()
            if len(c) > 5000:
                c = c[:5000] + "\n// ...TRUNCATED..."
            out.append("===CURRENT FILE: %s===\n" % p + c)
    return "\n\n".join(out)

def llm(prompt, retries=4):
    for attempt in range(retries):
        m = models[cur[0] % len(models)]
        try:
            body = {"model": m, "messages": [{"role": "user", "content": prompt}], "max_tokens": 12000, "temperature": 0.2}
            req = urllib.request.Request(API, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
            r = urllib.request.urlopen(req, timeout=240)
            d = json.loads(r.read().decode())
            msg = d["choices"][0]["message"]
            c = msg.get("content") or ""
            if not c.strip() and msg.get("reasoning"):
                c = msg["reasoning"]
            return c
        except Exception as e:
            log("llm err %d model=%s: %s" % (attempt, m, str(e)[:100]))
            cur[0] += 1
            time.sleep(15 * (attempt + 1))
    return None

def bad_new_resource(path):
    if path.startswith("src/main/resources/") and not os.path.exists(path):
        return True
    return False

def sane_java(path, content):
    if not path.endswith(".java"):
        return True
    if content.count("{") != content.count("}") or content.count("(") != content.count(")"):
        return False
    tail = content.rstrip()
    return tail.endswith("}") or tail.endswith(";")

def appliedits(text):
    parts = re.split(r"===FILE:\s*([^\n=]+?)===\n", text)
    written = []
    for i in range(1, len(parts) - 1, 2):
        path = parts[i].strip()
        content = parts[i + 1]
        content = re.sub(r"\n?===END FILE===\s*$", "", content)
        if not path or ".." in path:
            continue
        if not (path.startswith("src/") or path.startswith("tools/") or path.endswith(".md")
                or path.startswith("run/") is False and "/" not in path):
            if not path.startswith(("src/", "tools/")) and not path.endswith(".md"):
                log("REJECTED bad root: %s" % path)
                continue
        if not sane_java(path, content):
            log("REJECTED broken java: %s" % path)
            continue
        # mass-deletion guard: never let a worker rewrite shrink an existing file
        # below 60% of its size — small models truncate big JSON/Java when rewriting
        fp_check = os.path.join(repo, path.replace("/", os.sep))
        if os.path.exists(fp_check):
            old_size = os.path.getsize(fp_check)
            if old_size > 4000 and len(content) < old_size * 0.6:
                log("REJECTED shrink %d->%d: %s" % (old_size, len(content), path))
                continue
        fp_check2 = os.path.join(repo, path.replace("/", os.sep))
        if path.startswith("src/main/resources/") and not os.path.exists(fp_check2):
            log("REJECTED new resource (hallucinated path): %s" % path)
            continue
        fp = os.path.join(repo, path.replace("/", os.sep))
        os.makedirs(os.path.dirname(fp), exist_ok=True)
        open(fp, "w", encoding="utf-8", newline="\n").write(content)
        written.append(path)
    return written

def main():
    os.chdir(repo)
    task = open(taskfile, encoding="utf-8").read()
    log("start")
    for it in range(maxiters):
        ctxfiles = re.findall(r"^CTX:\s*(\S+)", task, re.M)
        ctx = readfiles(ctxfiles[:3])
        proto = ("REPO LAYOUT (exact): addon pack data files are src/main/resources/slimefun/addons/<pack>.json "
                 "- edit those IN PLACE, never create new json files. Java code goes in "
                 "src/main/java/com/slimefun/fabric/. Tests in src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java. "
                 "CRITICAL OUTPUT RULES: begin your response directly with ===FILE: relative/path=== "
                 "then the full file content then ===END FILE===. No preamble, no analysis, no tool XML, "
                 "no markdown fences. ONE file per response. When the whole task is fully implemented, append ===DONE===.\n\n")
        prompt = proto + "TASK:\n" + task + "\n\nCONTEXT FILES:\n" + ctx
        if len(prompt) > 26000:
            prompt = prompt[:26000] + "\n// CONTEXT TRUNCATED"
        resp = llm(prompt)
        if resp is None:
            log("iter %d: llm failed, backing off" % it)
            time.sleep(45)
            continue
        written = appliedits(resp)
        if written:
            log("iter %d: wrote %s" % (it, ",".join(written)))
            git(["add", "-A"], repo)
            git(["-c", "user.name=worker-" + name, "-c", "user.email=worker@local", "commit", "-m", "wip %s iter %d" % (name, it)], repo)
            br = git(["rev-parse", "--abbrev-ref", "HEAD"], repo).stdout.strip()
            git(["push", "-q", "origin", br], repo)
        else:
            log("iter %d: no files (%d chars): %s" % (it, len(resp), resp[:150].replace("\n", " ")))
        if "===DONE===" in resp and it >= 3:
            git(["add", "-A"], repo)
            git(["-c", "user.name=worker-" + name, "-c", "user.email=worker@local", "commit", "-m", "done %s" % name, "--allow-empty"], repo)
            br = git(["rev-parse", "--abbrev-ref", "HEAD"], repo).stdout.strip()
            git(["push", "-q", "origin", br], repo)
            log("DONE")
            break
        time.sleep(4)
    log("exit")

main()
