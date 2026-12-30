## CharacterName

```
CharacterName(c)
```

> names the character `c`. An integer `c` stands for the character with this code.

```
CharacterName("string")
```

> gives the list of the names of the characters of a longer string.

### Examples

```
>> CharacterName("q")
LatinSmallLetterQ

>> CharacterName("B7")
{LatinCapitalLetterB,DigitSeven}

>> CharacterName(945)
Alpha
```

### Related terms 
[FromCharacterCode](FromCharacterCode.md), [ToCharacterCode](ToCharacterCode.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CharacterName](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringUtilityFunctions.java#L117)
