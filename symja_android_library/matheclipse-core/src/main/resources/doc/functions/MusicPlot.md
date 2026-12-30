## MusicPlot

```
MusicPlot(obj)
```

> draws a note, a chord, a measure, a voice or a score as a piano roll: a rounded bar from the start to the end of each tone, in whole notes, at the height of its MIDI number, with a color for each voice. Options are passed on to `Graphics`; a music object without notes gives the message `music`.

### Examples

```
>> {AspectRatio,PlotRange,AxesOrigin}/.Rest(List@@MusicPlot(MusicNote("D5")))
{1/4,{Full,{70.5,77.5}},{Automatic,70.5}}
```

### Related terms
[MusicScore](MusicScore.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L559)
