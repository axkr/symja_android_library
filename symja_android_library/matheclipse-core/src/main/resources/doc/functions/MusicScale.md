## MusicScale

```
MusicScale(name)
MusicScale(spec, props)
```

> is the scale of a name like `"Major"`, `"Minor"`, `"HarmonicMinor"`, `"MelodicMinor"` or a church mode like `"Dorian"`, with a tonic like `"CMajor"`. `scale["PitchList"]` gives its pitches from the tonic in octave 4 to the octave above, spelled on successive letters, and `scale["IntervalList"]` the steps between them. A second argument must be an association of properties; anything else gives the message `passc`.

### Examples

```
>> MusicScale("GMajor")["PitchList"][[7]]
MusicPitch(<|Accidental->1,Octave->5,Key->F|>)
```

### Related terms
[MusicChord](MusicChord.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicScale](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L483)
