#!/usr/bin/env python3
"""Wiring audit: every `implements ModInitializer` class in main/java must be
reachable — in fabric.mod.json entrypoints, or `new X().onInitialize()` /
referenced from another wired class. Exits nonzero listing dead classes."""
import json, os, re, sys

root = os.path.join(os.path.dirname(__file__), '..')
main_java = os.path.join(root, 'src/main/java/com/slimefun/fabric')
modjava = open(os.path.join(main_java, 'SlimefunMod.java')).read()
eps = json.load(open(os.path.join(root, 'src/main/resources/fabric.mod.json')))['entrypoints']['main']

candidates = []
for dirpath, _, files in os.walk(main_java):
    for f in files:
        if not f.endswith('.java'):
            continue
        path = os.path.join(dirpath, f)
        src = open(path).read()
        if 'implements ModInitializer' in src:
            rel = os.path.relpath(path, os.path.join(root, 'src/main/java')).replace(os.sep, '/')[:-5].replace('/', '.')
            candidates.append((rel, f[:-5], src))

def referenced(cls_name, exclude_file):
    # referenced anywhere in main java outside its own file, or in entrypoints
    for dirpath, _, files in os.walk(main_java):
        for f in files:
            if not f.endswith('.java') or f[:-5] == exclude_file:
                continue
            if cls_name in open(os.path.join(dirpath, f)).read():
                return True
    return False

dead = []
for rel, name, src in candidates:
    if rel in eps:
        continue
    if 'new ' + name + '()' in modjava:
        continue
    if referenced(name, name):
        continue
    dead.append(rel)

if dead:
    print('DEAD mechanics classes (never wired):')
    for d in dead:
        print(' -', d)
    sys.exit(1)
print('wiring audit clean:', len(candidates), 'ModInitializer classes reachable')
