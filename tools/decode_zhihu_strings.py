#!/usr/bin/env python3
# Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
# Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU Affero General Public License as published by
# the Free Software Foundation (version 3 only).
#
# This program is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
# GNU Affero General Public License for more details.
#
# You should have received a copy of the GNU Affero General Public License
# along with this program. If not, see <https://www.gnu.org/licenses/>.

"""离线还原知乎 11.17.0（41712）ARM64 APK 中 H.d 的合法字符串常量。

依据 libDexHelper.so：解码函数 RVA 0xF69C，基础密钥 RVA 0x75060。
库 SHA-256：2161f1357bcc7467264c42abe117ecf1035fe3416b08d8c4c38432d2b6b3a126。
原生函数逐字节执行 hexPair[i] XOR BASE_KEY[i % 16] XOR marker，
再经 NewStringUTF / String.intern 返回。工具不执行 APK、读取账号或联网。
密钥属于该样本，不保证适用于其他版本；拒绝原生函数未校验的畸形输入。

用法：python -I tools/decode_zhihu_strings.py G6486C609BE37AE
自检：python -I tools/decode_zhihu_strings.py --self-test
"""

import argparse
import re

BASE_KEY = bytes.fromhex("4ea4f23d98178c0ec129b76fd5c2e4f0")
TOKEN_PATTERN = re.compile(r"[!-~][0-9A-F]*\Z")


def decode_bytes(token: str) -> bytes:
    """首字符参与密钥派生，其余字符必须是完整的大写十六进制字节对。"""
    if not TOKEN_PATTERN.fullmatch(token) or (len(token) - 1) % 2:
        raise ValueError("需要一个可打印 ASCII 首字符及完整的大写十六进制字节对")
    marker = ord(token[0])
    return bytes(value ^ BASE_KEY[i % 16] ^ marker for i, value in enumerate(bytes.fromhex(token[1:])))


def decode(token: str) -> str:
    """按 JNI modified UTF-8 解码，保留编码后的 NUL 并合并代理对。"""
    raw = decode_bytes(token).split(b"\0", 1)[0].replace(b"\xc0\x80", b"\0")
    text = raw.decode("utf-8", errors="surrogatepass")
    return text.encode("utf-16-le", errors="surrogatepass").decode("utf-16-le", errors="surrogatepass")


def self_test() -> None:
    known = {
        "G6197C10AAC6AE466E71E9906E8EDCADF7CCDD615B2": "https://api.zhihu.com",
        "G6486C609BE37AE": "message",
        "G6A82DB19BA3C": "cancel",
        "G608DD3158033A425EA0B935C": "info_collect",
    }
    for token, expected in known.items():
        assert decode(token) == expected
    # 与原始 ARM64 函数对照的边界：首字符、16 字节循环、中文和 JNI 编码。
    samples = (
        (b"", ""),
        (b"0123456789abcdef" * 3, "0123456789abcdef" * 3),
        ("撤回私信".encode(), "撤回私信"),
        (b"a\xc0\x80b", "a\0b"),
        (b"\xed\xa0\xbd\xed\xb8\x80", "😀"),
        (b"a\0b", "a"),
    )
    for marker in ("A", "G", "Z"):
        for raw, expected in samples:
            ciphertext = bytes(value ^ BASE_KEY[i % 16] ^ ord(marker) for i, value in enumerate(raw))
            token = marker + ciphertext.hex().upper()
            assert decode_bytes(token) == raw
            assert decode(token) == expected
    for invalid in ("", "G0", "Gzz", "G00 01", "Ｇ00", "G00\n"):
        try:
            decode_bytes(invalid)
        except ValueError:
            pass
        else:
            raise AssertionError(f"误接收畸形输入：{invalid!r}")
    print("22 组常量／编码用例与输入校验通过")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tokens", nargs="*", help="H.d 的完整字符串字面量（含首字符）")
    parser.add_argument("--self-test", action="store_true", help="运行合成与已知常量自检，不读取 APK")
    args = parser.parse_args()
    if args.self_test:
        self_test()
    if not args.tokens and not args.self_test:
        parser.error("请提供至少一个字符串或 --self-test")
    for token in args.tokens:
        try:
            print(decode(token))
        except (ValueError, UnicodeError) as error:
            parser.error(str(error))


if __name__ == "__main__":
    main()
