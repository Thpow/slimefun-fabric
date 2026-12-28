"""Budget enforcement (art direction section 5.3). Fails the run when a
budget is exceeded."""
import json
import os


def check(out, verbose=True):
    errors = []
    total_bytes = 0
    total_files = 0
    for dirpath, _, files in os.walk(out):
        for name in files:
            total_files += 1
            total_bytes += os.path.getsize(os.path.join(dirpath, name))

    font_file = os.path.join(out, "assets/slimefun/font/gui.json")
    providers = 0
    if os.path.exists(font_file):
        with open(font_file) as f:
            providers = len(json.load(f)["providers"])
        if providers >= 400:
            errors.append("font providers %d >= 400" % providers)

    textures = os.path.join(out, "assets/slimefun/textures")
    if os.path.isdir(textures):
        from PIL import Image
        for dirpath, _, files in os.walk(textures):
            for name in files:
                if not name.endswith(".png"):
                    continue
                with Image.open(os.path.join(dirpath, name)) as img:
                    if img.width > 176:
                        errors.append("texture %s wider than 176px (%d)"
                                      % (name, img.width))

    if verbose:
        print("budget: %d files, %.1f KiB generated, %d font providers"
              % (total_files, total_bytes / 1024, providers))
    if errors:
        raise SystemExit("budget exceeded:\n" + "\n".join(errors))
