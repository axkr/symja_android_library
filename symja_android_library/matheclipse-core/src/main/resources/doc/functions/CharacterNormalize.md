## CharacterNormalize

```
CharacterNormalize(s, form)
```

> gives the Unicode normalization of the string `s` or of a list of strings. `form` is `"NFC"`, `"NFD"`, `"NFKC"`, `"NFKD"` or `"NFKCCasefold"`.

### Examples

```
>> CharacterNormalize("\[CapitalAAcute]", "NFD") // ToCharacterCode
{65,769}

>> CharacterNormalize("STRASSE", "NFKCCasefold")
strasse
```

### Related terms 
[RemoveDiacritics](RemoveDiacritics.md), [ToLowerCase](ToLowerCase.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CharacterNormalize](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringUtilityFunctions.java#L211)
