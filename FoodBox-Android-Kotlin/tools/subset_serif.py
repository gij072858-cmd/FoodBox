"""
裁剪思源宋体 SemiBold，只保留 App 会用到的字。

字集：GB2312 一级字 3755 + 种子数据里出现过的全部字符 + ASCII + 常用中文标点。
用法（在项目根目录）：
    python tools/subset_serif.py build/fonts/NotoSerifSC-SemiBold.otf app/src/main/res/font/foodbox_serif_semibold.otf
源字体：notofonts/noto-cjk Serif/SubsetOTF/SC，SIL Open Font License 1.1。
"""

import json
import sys
from pathlib import Path

from fontTools import subset

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "app" / "src" / "main" / "assets" / "data"
SEED_FILES = ["recipes.json", "food_items.json", "alias_map.json", "starter_packs.json", "glossary.json"]

# 界面文案常用标点与符号：中点、en dash、全角标点、引号
EXTRA = "·–—…、。《》「」『』【】！（），：；？“”‘’～"


def gb2312_level1() -> set[str]:
    """GB2312 一级字：区位 16–55 区，每区 94 位（55 区只到 89 位）"""
    out = set()
    for row in range(16, 56):
        last = 89 if row == 55 else 94
        for col in range(1, last + 1):
            b = bytes([row + 0xA0, col + 0xA0])
            out.add(b.decode("gb2312"))
    return out


def seed_chars() -> set[str]:
    out = set()
    for name in SEED_FILES:
        path = DATA / name
        if not path.exists():
            continue
        text = path.read_text(encoding="utf-8")
        # 解析一遍确认是合法 JSON，再取全文字符（键名里的字也收）
        json.loads(text)
        out.update(text)
    return out


def main() -> None:
    if len(sys.argv) != 3:
        sys.exit("usage: subset_serif.py <source.otf> <out.otf>")
    src, dst = sys.argv[1], sys.argv[2]
    chars = gb2312_level1() | seed_chars() | set(EXTRA)
    chars |= {chr(c) for c in range(0x20, 0x7F)}
    chars = {c for c in chars if c.isprintable() and not c.isspace() or c == " "}
    unicodes = sorted(ord(c) for c in chars)

    opts = subset.Options()
    opts.layout_features = ["*"]
    opts.name_IDs = ["*"]
    opts.name_languages = ["*"]
    opts.notdef_outline = True
    opts.hinting = False
    opts.desubroutinize = False

    font = subset.load_font(src, opts)
    sub = subset.Subsetter(opts)
    sub.populate(unicodes=unicodes)
    sub.subset(font)
    Path(dst).parent.mkdir(parents=True, exist_ok=True)
    subset.save_font(font, dst, opts)

    kept = len(font.getBestCmap())
    size = Path(dst).stat().st_size
    print(f"requested={len(unicodes)} kept={kept} size={size} bytes ({size / 1024 / 1024:.2f} MB)")


if __name__ == "__main__":
    main()
