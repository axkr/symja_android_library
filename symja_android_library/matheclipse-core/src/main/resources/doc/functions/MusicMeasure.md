## MusicMeasure

```
MusicMeasure({events})
MusicMeasure({events}, ts)
```

> is a measure of notes, chords, rests and pitches in the time signature `ts` (4/4 by default). Every event gets its beats; an event without duration lasts a beat, the last one to the end of the measure, and a last event with a duration is followed by a rest to the end. Events which don't fit give the message `measdur`.

### Examples

```
>> MusicMeasure({"G4",MusicNote("A4",1/4)},MusicTimeSignature(3,4))["NoteList"][[3]]
MusicRest(<|Duration->MusicDuration(<|Duration->1/4,BeatDuration->1/4,Beats->1|>)|>)
```

### Related terms
[MusicTimeSignature](MusicTimeSignature.md), [MusicVoice](MusicVoice.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicMeasure](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L356)
