## Audio

```
Audio(data)
Audio(data, "type")
Audio(data, SampleRate -> r)
Audio(snd)
```

> gives an audio object of the samples `data`, a list of samples for one channel or a list of channels, or of the sound `snd`; the samples of a sound of notes are filled with silence to whole blocks of 64 samples and two more blocks, a sound of rests alone has no audio object. The samples of the type `"Real32"` (the default) or `"Real64"` are reals in `-1 ... 1`, those of `"SignedInteger8"`, `"SignedInteger16"` and `"SignedInteger32"` the integers of the type. The sample rate is 44100 by default. An audio object evaluates to the form `Audio(data, SampleRate -> r)`, with the type behind the data if it is not `"Real32"`.

### Examples

```
>> Audio({{0.25,0.5},{0.75,1}},SampleRate->100)
Audio({{0.25,0.5},{0.75,1.0}},SampleRate->100)
```

### Related terms
[AudioData](AudioData.md), [AudioQ](AudioQ.md), [Sound](Sound.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Audio](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L119)
