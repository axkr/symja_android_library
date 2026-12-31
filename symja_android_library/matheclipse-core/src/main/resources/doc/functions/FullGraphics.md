## FullGraphics

```
FullGraphics(Graphics(primitives, options))
```

> gives the picture with its axes, frame, ticks and their labels written out as `Line` and `Text` primitives.

The result has no options: everything they drew is in its primitives. `AxesOrigin`, `AxesLabel` and `FrameLabel` are taken into account; the value where the axes or the frame edges meet gets no label.

### Examples

```
>> FullGraphics(17)
FullGraphics(17)
```

```
>> Cases(FullGraphics(Graphics(Line({{0, 0}, {3, 2}}), Axes -> True)), Text(s_String, __) :> s, Infinity)
{0.5,1,1.5,2,2.5,3,0.5,1,1.5,2}
```

### Related terms 
[Graphics](Graphics.md), `Axes`, `Frame`, `Ticks`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FullGraphics](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GraphicsDirectiveFunctions.java#L293)
