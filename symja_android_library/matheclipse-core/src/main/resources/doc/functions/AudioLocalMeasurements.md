## AudioLocalMeasurements

```
AudioLocalMeasurements(audio, "prop")
AudioLocalMeasurements(audio, {props})
AudioLocalMeasurements(audio, props, "List")
AudioLocalMeasurements(audio, props, "Association")
AudioLocalMeasurements(audio, props, "RuleList")
```

> gives the measurement of `AudioMeasurements` in windows as a time series over the times `0, h, 2*h, ...` up to the end; for a list of properties the association of the time series, or the time series in the form `"List"`, `"Association"` or `"RuleList"`. A window is 2048 samples at 44100 Hertz scaled to the sample rate and rounded up, at most as long as the audio object; `h` is half a window rounded up, the window at the time `k*h` starts at `(k-1)*h`, and samples beyond the audio object are 0.

### Examples

```
>> Normal(AudioLocalMeasurements(Audio(Range(10)/10.,SampleRate->200),"Max"))
{{0.0,0.5},{0.025,1.0},{0.05,1.0}}
```

### Related terms
[AudioMeasurements](AudioMeasurements.md), [AudioIntervals](AudioIntervals.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioLocalMeasurements](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioAnalysisFunctions.java#L297)
