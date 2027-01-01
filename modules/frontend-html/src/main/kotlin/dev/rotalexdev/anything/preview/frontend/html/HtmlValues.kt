package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import kotlin.math.roundToInt

// Parsers for CSS value syntax. Every parser returns null on a value it
// cannot read, so the converter can warn (`html.invalid-value`) and keep the
// raw declaration instead of failing the whole evaluation.
//
// Unit contract (declared, not hidden): CSS `px` is a logical unit and maps
// 1:1 to IR dp; `rem`/`em` resolve against a 16dp base (`em` against the
// element font size when known); `vw`/`vh` resolve against the request
// viewport; `%` stays a fraction for the layout pass. `calc()`/`min()`/
// `max()`/`clamp()` are outside the subset and return null.

