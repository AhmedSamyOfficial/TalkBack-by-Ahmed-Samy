"""Compare the tensor a minimal ONNX Runtime produced against the golden reference.

Usage: check_golden.py <got.f32> <reference.f32> <charset.txt>

The model emits logits in visual order (left to right on screen). Reversing the decoded sequence
gives reading order, which is what the reference text in the engine track's golden.json shows.
"""

import sys

import numpy as np

TOLERANCE = 1e-3


def decode(tensor, charset):
    idx = tensor.reshape(-1, len(charset)).argmax(axis=1)
    out = []
    prev = -1
    for k in idx:
        if k != prev and k != 0:
            out.append(" " if charset[k] == "<space>" else charset[k])
        prev = k
    return "".join(reversed(out))


def main():
    got_path, ref_path, charset_path = sys.argv[1:4]
    got = np.fromfile(got_path, dtype=np.float32)
    ref = np.fromfile(ref_path, dtype=np.float32)
    if got.size != ref.size:
        raise SystemExit(f"tensor size mismatch: got {got.size}, reference {ref.size}")
    with open(charset_path, encoding="utf-8") as f:
        charset = [line for line in f.read().split("\n") if line]
    diff = float(np.abs(got - ref).max())
    print(f"elements {got.size} max_abs_diff {diff:.3e} tolerance {TOLERANCE:g}")
    print("decoded_got " + decode(got, charset))
    print("decoded_ref " + decode(ref, charset))
    if diff > TOLERANCE:
        raise SystemExit(f"max_abs_diff {diff} is above the tolerance")
    if decode(got, charset) != decode(ref, charset):
        raise SystemExit("decoded text differs")
    print("GOLDEN CHECK PASSED")


if __name__ == "__main__":
    main()
