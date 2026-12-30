## AudioPlot

```
AudioPlot(audio)
AudioPlot({audio1, ...})
```

> plots the waveform of every channel over the time in seconds with `ListLinePlot`. A long channel is drawn by the smallest and the largest sample of each of 2000 stretches.

### Examples

```
>> Head(AudioPlot(Audio({0.1,0.4,-0.2})))
Graphics
```

### Related terms
[ListLinePlot](ListLinePlot.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioAnalysisFunctions.java#L447)
