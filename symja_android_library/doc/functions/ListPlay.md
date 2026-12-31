## ListPlay

```
ListPlay(data)
```

> gives the sound of the samples `data`, a list of samples or a list of channels, at the sample rate `SampleRate` (8000 by default). The play range `PlayRange` is scaled to `-1 ... 0.99999`, its middle to `0`; samples beyond it are clipped and equal samples become `0`. `PlayRange -> All` is the range of the samples of each channel; the default `PlayRange -> Automatic` leaves the far outliers of a channel out (see [PlayRange](PlayRange.md)). The options `Epilog` and `Prolog` are accepted and do nothing. The result is `Sound(SampledSoundList(data, r))`.

### Examples

```
>> ListPlay({2,-2,0,6,-6},PlayRange->{-4,4})[[1,1]]
{0.5,-0.5,0.0,0.99999,-1.0}

>> ListPlay({{0,1},{2,3}})[[1,1]]
{{-1.0,0.99999},{-1.0,0.99999}}
```

### Related terms
[Play](Play.md), [PlayRange](PlayRange.md), [Sound](Sound.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ListPlay](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/SoundFunctions.java#L283)
