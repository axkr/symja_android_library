## DatePattern

```
DatePattern({element1, element2, ...})
```

> is a string pattern for a date with the given elements, separated by one of `/ - . :`.

```
DatePattern({...}, sep)
```

> uses the string pattern `sep` as separator.

The elements are `"Year"`, `"Month"`, `"Day"`, `"Hour"`, `"Hour12"`, `"Hour24"`, `"Minute"`, `"Second"`, `"DayName"` and `"MonthName"`. Any other string in the list matches literally and isn't joined by a separator.

`DatePattern` has no evaluation of its own.

### Examples

```
>> StringCases("due 2026-11-27 or 1999/01/05", DatePattern({"Year", "Month", "Day"}))
{2026-11-27,1999/01/05}

>> StringMatchQ("12:30", DatePattern({"Hour", "Minute"}, ":"))
True
```

### Related terms 
[StringMatchQ](StringMatchQ.md), [StringCases](StringCases.md), [DigitCharacter](DigitCharacter.md), [LetterCharacter](LetterCharacter.md), [PunctuationCharacter](PunctuationCharacter.md), [HexadecimalCharacter](HexadecimalCharacter.md), [DateString](DateString.md)
