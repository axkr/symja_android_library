## TreeSelect

```
TreeSelect(tree, crit)
```

> gives the subtrees `s` of `tree` for which `crit(s)` is `True`.

```
TreeSelect(tree, crit, n)
```

> gives the first `n` of them.

```
TreeSelect(tree, crit, levelspec, n)
```

> selects only from the given levels.

```
TreeSelect(crit)
```

> is the operator form.

The subtrees are visited in post-order: the children from left to right before their parent.

A level specification `n` means the levels `1` to `n`, `{n}` the level `n` only, and `{n1, n2}` the levels `n1` to `n2`. The root is on level `0`; a negative level counts from the bottom, the leaves are on level `-1`.

### Examples

```
>> TreeSelect(Tree(1, {2, Tree(3, {4, 5})}), EvenQ(TreeData(#)) &)
{Tree(2,None),Tree(4,None)}
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeSelect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L484)
