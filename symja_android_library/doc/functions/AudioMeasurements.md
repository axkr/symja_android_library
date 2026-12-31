## AudioMeasurements

```
AudioMeasurements(audio, "prop")
AudioMeasurements(audio, {props})
```

> gives a measurement of the samples of `audio`, of the mean of the channels for several channels, or the association of the measurements `props`: `"Max"`, `"Min"`, `"MaxAbs"`, `"MinAbs"`, `"MinMax"`, `"Mean"`, `"Median"`, `"Total"`, `"Power"` (the mean square), `"Energy"` (the sum of squares), `"RMSAmplitude"`, `"StandardDeviation"`, `"CrestFactor"` (the largest sample over the root mean square), `"PeakToAveragePowerRatio"` (the square of the largest sample over the power), `"ZeroCrossings"` (the sign changes between neighbouring samples; a change through zero is none), `"ZeroCrossingRate"` (per second), `"TemporalCentroid"` (the mean position in `0 ... 1` weighted by the squares of the samples), `"Loudness"` (the power to the exponent `0.67`) and `"Duration"` (in seconds).

### Examples

```
>> AudioMeasurements(Audio({0.5,-0.25,0.75,-1.0}),{"Power","Energy","RMSAmplitude","CrestFactor","ZeroCrossings"})
<|Power->0.46875,Energy->1.875,RMSAmplitude->0.684653,CrestFactor->1.09545,ZeroCrossings->3.0|>

>> AudioMeasurements(Audio({{0.2,0.4},{0.6,0.}}),"Mean")
0.3
```

### Related terms
[AudioLocalMeasurements](AudioLocalMeasurements.md), [AudioIntervals](AudioIntervals.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioMeasurements](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioAnalysisFunctions.java#L190)
