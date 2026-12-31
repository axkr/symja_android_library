## AudioIntervals

```
AudioIntervals(audio)
AudioIntervals(audio, "Audible")
AudioIntervals(audio, crit)
```

> gives the intervals in seconds where `audio` is audible: the joined windows of 25 ms, 12.5 ms apart, whose root mean square amplitude is at least `10^-4` in a channel; or the joined windows for which `crit` applied to the association of the measurements of the window is `True`.

### Examples

```
>> AudioIntervals(Audio(Join(ConstantArray(0.,40),ConstantArray(0.3,60),ConstantArray(0.,40)),SampleRate->400))
{{0.0875,0.2625}}
```

### Related terms
[AudioLocalMeasurements](AudioLocalMeasurements.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioIntervals](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioAnalysisFunctions.java#L370)
