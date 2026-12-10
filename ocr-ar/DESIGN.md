# ocr-ar design notes

## The model emits frames in visual order (measured, not assumed)

The output order used to be described only in a comment. It is now measured against the real model,
so nobody has to guess, and nobody "fixes" it by reversing the wrong way later.

Fixture: the engine track's `ocr_ar_line` model (2,298,159 bytes, sha256
`bef3e4d9579f9ee8c0b64f5fc5142541487ee806bbb8966ba1ea90cda85649e8`), its golden input (sha256
`9fa234417393f3b4cab6bd5d0b125905f3dcdff9ef037ab9126eb6f578c08749`) and the reference text from
the same track's `golden.json`:

> ليس بالق [2] وي، قاله الدارقطني.

Running that input through the model and taking the greedy argmax over the 136-class output gives,
in frame order:

> .ينطقرادلا هلاق ،يو ]2[ قلاب سيل

which is the reference text reversed, character for character. The frames therefore run left to
right across the image (visual order), and reading order is that sequence reversed, then handled
per run by `RtlLayout` for digits, bidi isolation and mixed Arabic/Latin.

What follows from it, and why the code looks the way it does:

- `OcrContract.outputOrder` defaults to `VISUAL`, and `CtcDecoder` does not reverse on its own.
- `RtlLayout.visualToLogical` is the shipping reorder. It has to handle mixed Arabic/Latin/digit
  lines; a plain string reversal is not enough.
- Do not "fix" this by training or exporting in logical order. The same track measured logical
  targets at 70.5% CER against 15.99% CER for visual order at 1500 steps.

The golden check in CI (`ocr-ar/ort/check_golden.py` against the fixtures in `ocr-ar/testdata/`)
fails if a future model or a reduced runtime stops producing the same tensor, so this stays a
measured fact instead of folklore.
