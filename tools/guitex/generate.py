"""Generates per-machine-family GUI textures + font definitions + machine
carrier art for the slimefun merged resource pack. Thin entry point: the
pipeline lives in the snh package (art direction section 5.1)."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from snh.pipeline import main

if __name__ == "__main__":
    main()
