## TraceDepth

```
TraceDepth -> n
```

> is an option of `Trace`, `TracePrint` and `TraceScan`: only the steps in the first `n` levels of the trace are kept.

`TraceDepth` has no evaluation of its own.

### Examples

```
>> Trace(f1(1 + 2), TraceDepth -> 1)
{f1(3)}
```

### Related terms 
[Trace](Trace.md), [TracePrint](TracePrint.md), [TraceScan](TraceScan.md)
