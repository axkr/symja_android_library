## EmitSound

```
EmitSound(snd)
```

> plays the sound `snd`; a session without a sound device plays nothing. The result is `Null`.

### Examples

```
>> EmitSound(Sound(SoundNote(5)))
```

### Related terms
[Sound](Sound.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of EmitSound](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/SoundFunctions.java#L316)
