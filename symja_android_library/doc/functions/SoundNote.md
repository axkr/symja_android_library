## SoundNote

```
SoundNote(pitch)
SoundNote(pitch, dur)
```

> is a note of the semitone `pitch` above middle C, or of the pitch named like `"C4"`, `"F#3"` or `"Bb"`; a list of pitches is a chord, `None` or `"Rest"` silence. The note lasts `dur` seconds, 1 by default, and is synthesized in two equal channels at 44100 samples per second.

`SoundNote` has no evaluation of its own.

### Examples

```
>> Duration(Sound({SoundNote("D"),SoundNote("F#3",0.5)}))
Quantity(1.5,"Seconds")
```

### Related terms
[Sound](Sound.md)
