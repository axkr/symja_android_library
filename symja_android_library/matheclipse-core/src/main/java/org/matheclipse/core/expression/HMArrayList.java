/*
 * Licensed to the Apache Software Foundation (ASF) under one or more contributor license
 * agreements. See the NOTICE file distributed with this work for additional information regarding
 * copyright ownership. The ASF licenses this file to You under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance with the License. You may obtain a
 * copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */

package org.matheclipse.core.expression;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.RandomAccess;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.generic.ObjIntPredicate;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * HMArrayList is an implementation of a list, backed by an array. All optional operations adding,
 * removing, and replacing are supported. The elements can be any objects.
 */
public abstract class HMArrayList extends AbstractAST
    implements IASTAppendable, Serializable, RandomAccess {

  private static final long serialVersionUID = 8683452581122892189L;

  /** The largest array length every Java virtual machine can allocate. */
  private static final int MAX_ARRAY_LENGTH = Integer.MAX_VALUE - 8;

  protected int uniformTypeFlags = UniformFlags.UNKNOWN;

  protected transient IExpr[] array;

  transient int firstIndex;

  protected transient int lastIndex;

  /** @see #getStampedVariables() */
  private transient ISymbol[] stampedVariables = null;

  /** Constructs a new instance of list with capacity <code>10</code>. */
  /* package protected */ HMArrayList() {
    this(10);
  }

  /**
   * Constructs a new list containing the elements of the specified collection. The initial size of
   * the {@code ArrayList} will be 10% higher than the size of the specified collection.
   *
   * @param collection the collection of elements to add.
   */
  /* package protected */ HMArrayList(Collection<? extends IExpr> collection) {
    firstIndex = hashValue = 0;
    Object[] objects = collection.toArray();
    int size = objects.length;
    ASTElementLimitExceeded.checkSize(size);
    // the reserve must not refuse a collection which is within the limit
    final long capacity = Math.min(size + size / 10L, Config.MAX_AST_SIZE + 1L);
    array = newElementArray((int) Math.max(size, Math.min(capacity, MAX_ARRAY_LENGTH)));
    System.arraycopy(objects, 0, array, 0, size);
    lastIndex = size;
  }

  /**
   * Constructs a new list by allocating <code>1 + arguments.length</code> new elements for the
   * list. The list contains the <code>headExpr</code> as element at offset <code>0</code> and the
   * arguments at offset <code>1 .. arguments.length</code> in the list.
   *
   * @param headExpr the header expression
   * @param arguments the argument expressions
   */
  /* package protected */ HMArrayList(IExpr headExpr, IExpr... arguments) {
    firstIndex = hashValue = 0;
    lastIndex = arguments.length + 1;
    switch (lastIndex) {
      case 1:
        array = new IExpr[] {headExpr};
        break;
      case 2:
        array = new IExpr[] {headExpr, arguments[0]};
        break;
      case 3:
        array = new IExpr[] {headExpr, arguments[0], arguments[1]};
        break;
      case 4:
        array = new IExpr[] {headExpr, arguments[0], arguments[1], arguments[2]};
        break;
      case 5:
        array = new IExpr[] {headExpr, arguments[0], arguments[1], arguments[2], arguments[3]};
        break;
      case 6:
        array = new IExpr[] {headExpr, arguments[0], arguments[1], arguments[2], arguments[3],
            arguments[4]};
        break;
      case 7:
        array = new IExpr[] {headExpr, arguments[0], arguments[1], arguments[2], arguments[3],
            arguments[4], arguments[5]};
        break;
      case 8:
        array = new IExpr[] {headExpr, arguments[0], arguments[1], arguments[2], arguments[3],
            arguments[4], arguments[5], arguments[6]};
        break;
      case 9:
        array = new IExpr[] {headExpr, arguments[0], arguments[1], arguments[2], arguments[3],
            arguments[4], arguments[5], arguments[6], arguments[7]};
        break;
      default:
        array = newElementArray(lastIndex);
        array[0] = headExpr;
        System.arraycopy(arguments, 0, array, 1, lastIndex - 1);
    }
    // exact fit with no slack at all, so the first append on the result always reallocates
    AstAllocationStats.createdExact(lastIndex);
  }

  /**
   * Constructs a new list assigning the given <code>array</code> to this lists array. No new memory
   * is allocated for the list. The list contains the arrays elements form offset <code>0</code> to
   * offset <code>array.length-1</code> in the list.
   *
   * @param array the array which will be used to store this lists elements.
   */
  protected HMArrayList(IExpr[] array) {
    this.array = array;
    this.firstIndex = this.hashValue = 0;
    this.lastIndex = array.length;
  }

  /**
   * Constructs a new instance of {@code HMArrayList} with the specified capacity.
   *
   * @param capacity the initial capacity of this {@code ArrayList}.
   */
  public HMArrayList(int capacity) throws IllegalArgumentException {
    if (capacity < 0) {
      throw new IllegalArgumentException();
    }
    firstIndex = lastIndex = hashValue = 0;
    if (capacity > 0) {
      array = newElementArray(capacity);
    }
    // the single point every array backed argument list with a capacity passes through, so this
    // counts the callers which reach AST.newInstance without going through F.ast as well
    AstAllocationStats.created(capacity, false);
  }

  /**
   * Adds the specified object at the end of this {@code ArrayList}.
   *
   * @param object the object to add.
   * @return always true
   */
  @Override
  public boolean append(IExpr expr) {
    argumentsChanged();
    if (size() > 0) {
      if (size() == 1) {
        // first argument
        uniformTypeFlags = expr.uniformFlags();
      } else if (uniformTypeFlags != UniformFlags.UNKNOWN) {
        // example: (Integer | Rational) & (Fraction | Rational) = Rational
        uniformTypeFlags &= expr.uniformFlags();
      }
      // else: stay UNKNOWN, the flags are computed in uniformTypeFlags()
    }
    if (lastIndex == array.length) {
      growAtEnd(1);
    }
    array[lastIndex++] = expr;
    return true;
  }

  /**
   * Inserts the specified object into this {@code ArrayList} at the specified location. The object
   * is inserted before any previous element at the specified location. If the location is equal to
   * the size of this {@code ArrayList}, the object is added at the end.
   *
   * @param location the index at which to insert the object.
   * @param expr the object to add.
   * @throws IndexOutOfBoundsException when {@code location < 0 || > size()}
   */
  @Override
  public final void append(int location, IExpr expr) {
    argumentsChanged();
    int size = lastIndex - firstIndex;
    if (location == 0) {
      if (size == 0) {
        // expr becomes the header element, the list contains no arguments
        uniformTypeFlags = UniformFlags.NONE;
      } else {
        // expr becomes the header element, the old header element becomes the first argument
        mergeUniformTypeFlags(array[firstIndex].uniformFlags(), size);
      }
    } else if (location > 0 && location <= size) {
      // expr becomes an argument
      mergeUniformTypeFlags(expr.uniformFlags(), size);
    }
    if (0 < location && location < size) {
      if (firstIndex == 0 && lastIndex == array.length) {
        growForInsert(location, 1);
      } else if ((location < size / 2 && firstIndex > 0) || lastIndex == array.length) {
        System.arraycopy(array, firstIndex, array, --firstIndex, location);
      } else {
        int index = location + firstIndex;
        System.arraycopy(array, index, array, index + 1, size - location);
        lastIndex++;
      }
      array[location + firstIndex] = expr;
    } else if (location == 0) {
      if (firstIndex == 0) {
        growAtFront(1);
      }
      array[--firstIndex] = expr;
    } else if (location == size) {
      if (lastIndex == array.length) {
        growAtEnd(1);
      }
      array[lastIndex++] = expr;
    } else {
      throw new IndexOutOfBoundsException("Index: " + Integer.valueOf(location) + ", Size: "
          + Integer.valueOf(lastIndex - firstIndex));
    }
  }

  /**
   * Adds the objects in the specified collection to this {@code ArrayList}.
   *
   * @param collection the collection of objects.
   * @return {@code true} if this {@code ArrayList} is modified, {@code false} otherwise.
   */
  @Override
  public boolean appendAll(Collection<? extends IExpr> collection) {
    Object[] dumpArray = collection.toArray();
    if (dumpArray.length == 0) {
      return false;
    }
    argumentsChanged();
    uniformTypeFlags = UniformFlags.UNKNOWN;
    if (dumpArray.length > array.length - lastIndex) {
      growAtEnd(dumpArray.length);
    }
    System.arraycopy(dumpArray, 0, this.array, lastIndex, dumpArray.length);
    lastIndex += dumpArray.length;
    return true;
  }

  @Override
  public boolean appendAll(Map<? extends IExpr, ? extends IExpr> map) {
    // append() maintains uniformTypeFlags, an empty map must not reset them
    for (Map.Entry<? extends IExpr, ? extends IExpr> entry : map.entrySet()) {
      append(F.Rule(entry.getKey(), entry.getValue()));
    }
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public boolean appendAll(IAST ast, int startPosition, int endPosition) {
    if (ast.size() > 0 && startPosition < endPosition) {
      argumentsChanged();
      if (startPosition >= 1) {
        // a subset of the arguments of a uniform list is uniform as well
        mergeUniformTypeFlags(argumentTypeFlags(ast), size());
      } else {
        // the header element of ast is appended as an argument
        uniformTypeFlags = UniformFlags.UNKNOWN;
      }

      int length = endPosition - startPosition;
      if (length > array.length - lastIndex) {
        growAtEnd(length);
      }
      for (int i = startPosition; i < endPosition; i++) {
        array[lastIndex++] = ast.get(i);
      }
      return true;

      // ensureCapacity(size() + (endPosition - startPosition));
      // for (int i = startPosition; i < endPosition; i++) {
      // append(ast.get(i));
      // }
      // return true;
    }
    return false;

  }

  /**
   * Inserts the objects in the specified collection at the specified location in this List. The
   * objects are added in the order they are returned from the collection's iterator.
   *
   * @param location the index at which to insert.
   * @param collection the collection of objects.
   * @return {@code true} if this {@code ArrayList} is modified, {@code false} otherwise.
   * @throws IndexOutOfBoundsException when {@code location < 0 || > size()}
   */
  @Override
  public boolean appendAll(int location, Collection<? extends IExpr> collection) {
    argumentsChanged();
    uniformTypeFlags = UniformFlags.UNKNOWN;
    int size = lastIndex - firstIndex;
    if (location < 0 || location > size) {
      throw new IndexOutOfBoundsException(
          "Index: " + location + ", Size: " + Integer.valueOf(lastIndex - firstIndex));
    }
    Object[] dumparray = collection.toArray();
    int growSize = dumparray.length;
    if (growSize == 0) {
      return false;
    }

    if (0 < location && location < size) {
      if (array.length - size < growSize) {
        growForInsert(location, growSize);
      } else if ((location < size / 2 && firstIndex > 0) || lastIndex > array.length - growSize) {
        int newFirst = firstIndex - growSize;
        if (newFirst < 0) {
          int index = location + firstIndex;
          System.arraycopy(array, index, array, index - newFirst, size - location);
          lastIndex -= newFirst;
          newFirst = 0;
        }
        System.arraycopy(array, firstIndex, array, newFirst, location);
        firstIndex = newFirst;
      } else {
        int index = location + firstIndex;
        System.arraycopy(array, index, array, index + growSize, size - location);
        lastIndex += growSize;
      }
    } else if (location == 0) {
      growAtFront(growSize);
      firstIndex -= growSize;
    } else if (location == size) {
      if (lastIndex > array.length - growSize) {
        growAtEnd(growSize);
      }
      lastIndex += growSize;
    }

    System.arraycopy(dumparray, 0, this.array, location + firstIndex, growSize);
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public boolean appendAll(List<? extends IExpr> list, int startPosition, int endPosition) {
    if (list.size() > 0 && startPosition < endPosition) {
      argumentsChanged();
      uniformTypeFlags = UniformFlags.UNKNOWN;
      int length = endPosition - startPosition;
      if (length > array.length - lastIndex) {
        growAtEnd(length);
      }
      for (int i = startPosition; i < endPosition; i++) {
        array[lastIndex++] = list.get(i);
      }
      return true;

      // ensureCapacity(size() + (endPosition - startPosition));
      // for (int i = startPosition; i < endPosition; i++) {
      // append(ast.get(i));
      // }
      // return true;
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean appendAll(IExpr[] args, int startPosition, int endPosition) {
    if (args.length > 0 && startPosition < endPosition) {
      argumentsChanged();
      uniformTypeFlags = UniformFlags.UNKNOWN;
      int length = endPosition - startPosition;
      if (length > array.length - lastIndex) {
        growAtEnd(length);
      }
      for (int i = startPosition; i < endPosition; i++) {
        array[lastIndex++] = args[i];
      }
      return true;
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public void forEach(int startOffset, int endOffset, Consumer<? super IExpr> action) {
    int index = firstIndex + startOffset;
    if (index < lastIndex) {
      for (int i = startOffset; i < endOffset; i++) {
        action.accept(array[index++]);
      }
    }
  }

  /** {@inheritDoc} */
  @Override
  public void forEach(int startOffset, int endOffset, ObjIntConsumer<? super IExpr> action) {
    int index = firstIndex + startOffset;
    if (index < lastIndex) {
      for (int i = startOffset; i < endOffset; i++) {
        action.accept(array[index++], i);
      }
    }
  }

  /** {@inheritDoc} */
  @Override
  public final boolean appendArgs(IAST ast) {
    return appendArgs(ast, ast.size());
  }

  /** {@inheritDoc} */
  @Override
  public final boolean appendArgs(IAST ast, int untilPosition) {
    if (untilPosition > 1) {
      argumentsChanged();
      // only arguments of ast are appended here; a subset of the arguments of a uniform list is
      // uniform as well
      mergeUniformTypeFlags(argumentTypeFlags(ast), size());
      int length = untilPosition - 1;
      if (length > array.length - lastIndex) {
        growAtEnd(length);
      }
      for (int i = 1; i < untilPosition; i++) {
        array[lastIndex++] = ast.get(i);
      }
      return true;
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public IASTAppendable appendArgs(final int start, final int end, IntFunction<IExpr> function) {
    if (start >= end) {
      return this;
    }
    argumentsChanged();
    uniformTypeFlags = UniformFlags.UNKNOWN;
    int length = end - start;
    if (length > array.length - lastIndex) {
      growAtEnd(length);
    }
    for (int i = start; i < end; i++) {
      IExpr temp = function.apply(i);
      if (temp.isPresent()) {
        array[lastIndex++] = temp;
        continue;
      }
      break;
    }
    return this;
  }

  /**
   * Get the first argument (i.e. the second element of the underlying list structure) of the <code>
   * AST</code> function (i.e. get(1) ).
   * <p>
   * <b>Example:</b> for the AST representing the expression <code>Sin(x)</code>, <code>arg1()
   * </code> returns <code>x</code>.
   *
   * @return the first argument of the function represented by this <code>AST</code>.
   * @see IExpr#head()
   */
  @Override
  public IExpr arg1() {
    return array[firstIndex + 1];
  }

  /**
   * Get the second argument (i.e. the third element of the underlying list structure) of the <code>
   * AST</code> function (i.e. get(2) ). <br>
   * <b>Example:</b> for the AST representing the expression <code>x^y</code> (i.e. <code>
   * Power(x, y)</code>), <code>arg2()</code> returns <code>y</code>.
   *
   * @return the second argument of the function represented by this <code>AST</code>.
   * @see IExpr#head()
   */
  @Override
  public IExpr arg2() {
    return array[firstIndex + 2];
  }

  /**
   * Get the third argument (i.e. the fourth element of the underlying list structure) of the <code>
   * AST</code> function (i.e. get(3) ).<br>
   * <b>Example:</b> for the AST representing the expression <code>f(a, b, c)</code>, <code>arg3()
   * </code> returns <code>c</code>.
   *
   * @return the third argument of the function represented by this <code>AST</code>.
   * @see IExpr#head()
   */
  @Override
  public IExpr arg3() {
    return array[firstIndex + 3];
  }

  /**
   * Get the fourth argument (i.e. the fifth element of the underlying list structure) of the <code>
   * AST</code> function (i.e. get(4) ).<br>
   * <b>Example:</b> for the AST representing the expression <code>f(a, b ,c, d)</code>, <code>
   * arg4()</code> returns <code>d</code>.
   *
   * @return the fourth argument of the function represented by this <code>AST</code>.
   * @see IExpr#head()
   */
  @Override
  public IExpr arg4() {
    return array[firstIndex + 4];
  }

  /**
   * Get the fifth argument (i.e. the sixth element of the underlying list structure) of the <code>
   * AST</code> function (i.e. get(5) ).<br>
   * <b>Example:</b> for the AST representing the expression <code>f(a, b ,c, d, e)</code>, <code>
   * arg5()</code> returns <code>e</code> .
   *
   * @return the fifth argument of the function represented by this <code>AST</code>.
   * @see IExpr#head()
   */
  @Override
  public IExpr arg5() {
    return array[firstIndex + 5];
  }

  @Override
  public IExpr arg6() {
    return array[firstIndex + 6];
  }

  /** {@inheritDoc} */
  @Override
  public final int argSize() {
    return lastIndex - firstIndex - 1;
  }

  @Override
  public SortedSet<IExpr> asSortedSet(Comparator<? super IExpr> comparator) {
    int size = size();
    SortedSet<IExpr> set = new TreeSet<>(comparator);
    for (int i = 1; i < size; i++) {
      set.add(array[firstIndex + i]);
    }
    return set;
  }

  /**
   * Removes all elements from this {@code ArrayList}, leaving it empty.
   *
   * @see #isEmpty
   * @see #size
   */
  @Override
  public void clear() {
    if (firstIndex != lastIndex) {
      Arrays.fill(array, firstIndex, lastIndex, null);
      firstIndex = lastIndex = 0;
    }
    hashValue = 0;
    clearEvalEpoch();
  }

  /**
   * Ensures that after this operation the {@code ArrayList} can hold the specified number of
   * elements without further growing.
   *
   * @param minimumCapacity the minimum capacity asked for.
   */
  public void ensureCapacity(int minimumCapacity) {
    if (array.length < minimumCapacity) {
      if (firstIndex > 0) {
        growAtFront(minimumCapacity - size());
      } else {
        growAtEnd(minimumCapacity - size());
      }
    }
  }

  @Override
  public boolean equals(final Object obj) {
    if (obj == this) {
      return true;
    }
    if (obj == null) {
      return false;
    }
    if (hashCode() != obj.hashCode()) {
      return false;
    }
    if (obj instanceof AbstractAST) {
      final IAST ast = (AbstractAST) obj;
      final int size = lastIndex - firstIndex;
      if (size != ast.size()) {
        return false;
      }
      final IExpr head = array[firstIndex];
      if (head instanceof ISymbol) {
        if (head != ast.head()) {
          // compared with ISymbol object identity
          return false;
        }
      } else if (!head.equals(ast.head())) {
        return false;
      }
      return forAll((x, i) -> x.equals(ast.getRule(i)), 1);
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean exists(Predicate<? super IExpr> predicate, int startOffset) {
    int i = firstIndex + startOffset;
    while (i < lastIndex) {
      if (predicate.test(array[i++])) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean existsLeft(BiPredicate<IExpr, IExpr> stopPredicate) {
    int i = firstIndex + 2;
    while (i < lastIndex) {
      if (stopPredicate.test(array[i - 1], array[i])) {
        return true;
      }
      i++;
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean exists(ObjIntPredicate<? super IExpr> predicate, int startOffset) {
    int i = firstIndex + startOffset;
    int j = startOffset;
    while (i < lastIndex) {
      if (predicate.test(array[i++], j++)) {
        return true;
      }
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public final IAST filter(IASTAppendable filterAST, IASTAppendable restAST,
      Predicate<? super IExpr> predicate) {
    for (int i = firstIndex + 1; i < lastIndex; i++) {
      final IExpr temp = array[i];
      if (predicate.test(temp)) {
        filterAST.append(temp);
      } else {
        restAST.append(temp);
      }
    }
    return filterAST;
  }

  /** {@inheritDoc} */
  @Override
  public final IAST filterFunction(IASTAppendable filterAST, IASTAppendable restAST,
      final Function<IExpr, IExpr> function) {
    for (int i = firstIndex + 1; i < lastIndex; i++) {
      IExpr temp = array[i];
      IExpr expr = function.apply(temp);
      if (expr.isPresent()) {
        filterAST.append(expr);
      } else {
        restAST.append(temp);
      }
    }
    return filterAST;
  }

  /** {@inheritDoc} */
  @Override
  public boolean forAll(Predicate<? super IExpr> predicate, int startOffset) {
    int i = firstIndex + startOffset;
    while (i < lastIndex) {
      if (!predicate.test(array[i++])) {
        return false;
      }
    }
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public boolean forAll(ObjIntPredicate<? super IExpr> predicate, int startOffset) {
    int i = firstIndex + startOffset;
    int j = startOffset;
    while (i < lastIndex) {
      if (!predicate.test(array[i++], j++)) {
        return false;
      }
    }
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public void forEach(Consumer<? super IExpr> action, int startOffset) {
    int i = firstIndex + startOffset;
    while (i < lastIndex) {
      action.accept(array[i++]);
    }
  }

  /** {@inheritDoc} */
  @Override
  public int indexOf(final IExpr expr) {
    int index = 1;
    int i = firstIndex + 1;
    if (isUniform(UniformFlags.SYMBOL)) {
      if (!expr.isSymbol()) {
        return -1;
      }
      while (i < lastIndex) {
        if (array[i++] == expr) {
          return index;
        }
        index++;
      }
      return -1;
    }
    while (i < lastIndex) {
      if (array[i++].equals(expr)) {
        return index;
      }
      index++;
    }
    return -1;
  }

  @Override
  public IExpr replaceAll(ISymbol x, IExpr y) {
    IASTMutable result = F.NIL;
    IExpr head = array[firstIndex];
    if (x == head) {
      result = setAtCopy(0, y);
    } else if (head.isASTOrAssociation()) {
      IExpr replaced = head.replaceAll(x, y);
      if (replaced.isPresent()) {
        result = setAtCopy(0, replaced);
      }
    }
    if (isUniform(UniformFlags.SYMBOL)) {
      int i = firstIndex + 1;
      int j = 1;
      while (i < lastIndex) {
        IExpr arg = array[i];
        if (x == arg) {
          if (result.isNIL()) {
            result = setAtCopy(j, y);
          } else {
            result.set(j, y);
          }
        }
        i++;
        j++;
      }
      return result;
    }
    if (isUniformAny(UniformFlags.NUMBER | UniformFlags.STRING)) {
      return result;
    }
    int i = firstIndex + 1;
    int j = 1;
    while (i < lastIndex) {
      IExpr arg = array[i];
      if (x == arg) {
        if (result.isNIL()) {
          result = setAtCopy(j, y);
        } else {
          result.set(j, y);
        }
      } else if (arg.isASTOrAssociation()) {
        IExpr replaced = arg.replaceAll(x, y);
        if (replaced.isPresent()) {
          if (result.isNIL()) {
            result = setAtCopy(j, replaced);
          } else {
            result.set(j, replaced);
          }
        }
      }
      i++;
      j++;
    }
    return result;
  }

  /** {@inheritDoc} */
  @Override
  public int indexOf(Predicate<? super IExpr> predicate, int fromIndex) {
    int index = fromIndex;
    int i = firstIndex + index;
    while (i < lastIndex) {
      if (predicate.test(array[i++])) {
        return index;
      }
      index++;
    }
    return -1;
  }

  /**
   * Get the accumulated type flags of the arguments of this list. If they were not determined yet
   * ({@link UniformFlags#UNKNOWN}) they are computed by iterating over the arguments and cached.
   * <p>
   * The iteration stops at the first argument which has no type flags (for example a nested
   * {@link IAST}), so the common non-uniform case costs a single step.
   *
   * @return {@link UniformFlags#NONE} if the arguments have no uniform type
   */
  @Override
  int uniformTypeFlags() {
    int flags = uniformTypeFlags;
    if (flags == UniformFlags.UNKNOWN) {
      int i = firstIndex + 1;
      if (i >= lastIndex) {
        // this list contains no arguments
        flags = UniformFlags.NONE;
      } else {
        flags = UniformFlags.ALL;
        do {
          IExpr arg = array[i++];
          if (arg == null) {
            // this list is still under construction, don't cache an intermediate result
            return UniformFlags.NONE;
          }
          // example: (Integer | Rational) & (Fraction | Rational) = Rational
          flags &= arg.uniformFlags();
        } while (i < lastIndex && flags != UniformFlags.NONE);
      }
      uniformTypeFlags = flags;
    }
    return flags;
  }

  /**
   * Merge the accumulated type flags of appended arguments into {@link #uniformTypeFlags}.
   *
   * @param argFlags the accumulated type flags of the appended arguments or
   *        {@link UniformFlags#UNKNOWN} if they were not determined
   * @param sizeBefore the {@link #size()} of this list before the arguments were appended
   */
  private void mergeUniformTypeFlags(int argFlags, int sizeBefore) {
    uniformTypeFlags = UniformFlags.merge(uniformTypeFlags, argFlags, sizeBefore);
  }

  /**
   * Get the accumulated type flags of the arguments of <code>ast</code>.
   *
   * @return {@link UniformFlags#UNKNOWN} if <code>ast</code> doesn't cache type flags
   */
  static int argumentTypeFlags(IAST ast) {
    if (ast instanceof HMArrayList) {
      return ((HMArrayList) ast).uniformTypeFlags();
    }
    if (ast instanceof ASTRRBTree) {
      return ((ASTRRBTree) ast).uniformTypeFlags();
    }
    return UniformFlags.UNKNOWN;
  }

  /** {@inheritDoc} */
  @Override
  public final IExpr findFirst(Function<IExpr, IExpr> function) {
    int i = firstIndex + 1;
    while (i < lastIndex) {
      IExpr temp = function.apply(array[i++]);
      if (temp.isPresent()) {
        return temp;
      }
    }
    return F.NIL;
  }

  @Override
  public IExpr get(int location) {
    if (Config.FUZZ_TESTING) {
      int index;
      if ((index = firstIndex + location) < lastIndex) {
        return array[index];
      }
      throw new IndexOutOfBoundsException(
          "Index: " + location + ", Size: " + (lastIndex - firstIndex));
    }
    return array[firstIndex + location];
  }

  /**
   * The number of slots to add when <code>required</code> more elements don't fit: half of the
   * current size, but at least 12 and at least <code>required</code>. The limit
   * {@link Config#MAX_AST_SIZE} applies to the elements which are needed. The reserve is cut off at
   * the limit, it never refuses a list which is within it.
   *
   * @param size the number of elements in the list
   * @param required the number of elements which are added
   */
  private static int growIncrement(int size, int required) {
    final long needed = (long) size + required;
    ASTElementLimitExceeded.checkSize(needed);
    if (needed > MAX_ARRAY_LENGTH) {
      ASTElementLimitExceeded.throwIt(needed);
    }
    final long capacity = size + (long) Math.max(12, Math.max(required, size / 2));
    final long limit = Math.min(MAX_ARRAY_LENGTH, Config.MAX_AST_SIZE + 1L);
    // a small array may already be longer than a very low limit, the needed elements always fit
    return (int) (Math.max(needed, Math.min(capacity, limit)) - size);
  }

  private void growAtEnd(int required) {
    int size = lastIndex - firstIndex;
    // strictly more room than required, so that the next append doesn't slide the window again
    if (firstIndex > required - (array.length - lastIndex)) {
      // there is room in front of the used window: slide it left instead of allocating
      AstAllocationStats.compaction(AstAllocationStats.AT_END);
      int newLast = lastIndex - firstIndex;
      if (size > 0) {
        System.arraycopy(array, firstIndex, array, 0, size);
        int start = newLast < firstIndex ? firstIndex : newLast;
        Arrays.fill(array, start, array.length, null);
      }
      firstIndex = 0;
      lastIndex = newLast;
    } else {
      final int increment = growIncrement(size, required);
      // the list outgrew its initial capacity - the only growth a better hint could have avoided
      AstAllocationStats.reallocation(AstAllocationStats.AT_END, size + increment, size);
      IExpr[] newArray = newElementArray(size + increment);
      if (size > 0) {
        System.arraycopy(array, firstIndex, newArray, 0, size);
        firstIndex = 0;
        lastIndex = size;
      }
      array = newArray;
    }
  }

  private void growAtFront(int required) {
    int size = lastIndex - firstIndex;
    if (array.length - lastIndex + firstIndex >= required) {
      AstAllocationStats.compaction(AstAllocationStats.AT_FRONT);
      int newFirst = array.length - size;
      if (size > 0) {
        System.arraycopy(array, firstIndex, array, newFirst, size);
        int length = firstIndex + size > newFirst ? newFirst : firstIndex + size;
        Arrays.fill(array, firstIndex, length, null);
      }
      firstIndex = newFirst;
      lastIndex = array.length;
    } else {
      final int increment = growIncrement(size, required);
      AstAllocationStats.reallocation(AstAllocationStats.AT_FRONT, size + increment, size);
      IExpr[] newArray = newElementArray(size + increment);
      if (size > 0) {
        System.arraycopy(array, firstIndex, newArray, newArray.length - size, size);
      }
      firstIndex = newArray.length - size;
      lastIndex = newArray.length;
      array = newArray;
    }
  }

  private void growForInsert(int location, int required) {
    int size = lastIndex - firstIndex;
    final int increment = growIncrement(size, required);
    // unlike growAtEnd/growAtFront this path has no compaction branch, it always allocates
    AstAllocationStats.reallocation(AstAllocationStats.FOR_INSERT, size + increment, size);
    IExpr[] newArray = newElementArray(size + increment);
    int newFirst = increment - required;
    // Copy elements after location to the new array skipping inserted
    // elements
    System.arraycopy(array, location + firstIndex, newArray, newFirst + location + required,
        size - location);
    // Copy elements before location to the new array from firstIndex
    System.arraycopy(array, firstIndex, newArray, newFirst, location);
    firstIndex = newFirst;
    lastIndex = size + increment;

    array = newArray;
  }

  /**
   * {@inheritDoc}
   *
   * <p>
   * Same function as {@link AbstractAST#hashCode()}, reading the backing array directly.
   */
  @Override
  public int hashCode() {
    if (hashValue == 0) {
      final int size = size();
      int hash = (0x811c9dc5 * 16777619) ^ size; // decimal 2166136261;
      final int end = size < HASH_ELEMENTS ? lastIndex : firstIndex + HASH_ELEMENTS;
      for (int i = firstIndex; i < end; i++) {
        hash = (hash * 16777619) ^ array[i].hashCode();
      }
      hashValue = hash;
    }
    return hashValue;
  }

  @Override
  public final IExpr head() {
    return array[firstIndex];
  }

  /**
   * Constructs a new list assigning the given <code>array</code> to this lists array. No new memory
   * is allocated for the list. The list contains the arrays elements from offset <code>0</code> to
   * offset <code>array.length-1</code> in the list.
   *
   * @param array the array which will be used to store this lists elements.
   */
  protected final void init(IExpr[] array) {
    this.array = array;
    this.firstIndex = this.hashValue = 0;
    this.lastIndex = array.length;
  }

  @Override
  public IAST mapReverse(final Function<IExpr, IExpr> function) {
    IASTMutable result = F.NIL;
    int i = firstIndex + 1;
    int j = lastIndex - 1;
    while (i < lastIndex) {
      IExpr temp = function.apply(array[i++]);
      if (temp.isPresent()) {
        // something was evaluated - return a new IAST:
        result = copy();
        result.set(j--, temp);
        break;
      }
      j--;
    }
    if (result.isPresent()) {
      while (i < lastIndex) {
        IExpr temp = function.apply(array[i++]);
        if (temp.isPresent()) {
          result.set(j, temp);
        }
        j--;
      }
      return result;
    }
    return this;
  }

  /** {@inheritDoc} */
  @Override
  public final IAST map(final IASTMutable clonedResultAST, final Function<IExpr, IExpr> function) {
    int j = 1;
    for (int i = firstIndex + 1; i < lastIndex; i++) {
      IExpr temp = function.apply(array[i]);
      if (temp != null) {
        clonedResultAST.set(j, temp);
      }
      j++;
    }
    return clonedResultAST;
  }

  /** {@inheritDoc} */
  @Override
  public final IASTAppendable mapThreadEvaled(EvalEngine engine, IASTAppendable appendAST,
      final IAST replacement, int position) {
    // final Function<IExpr, IExpr> function = Functors.replaceArg(replacement,
    // position);
    final Function<IExpr, IExpr> function = x -> replacement.setAtCopy(position, x).eval(engine);
    IExpr temp;
    for (int i = firstIndex + 1; i < lastIndex; i++) {
      temp = function.apply(array[i]);
      if (temp != null) {
        appendAST.append(temp);
      }
    }
    return appendAST;
  }

  private static IExpr[] newElementArray(int size) {
    ASTElementLimitExceeded.checkSize(size);
    return new IExpr[size];
  }

  private void readObject(ObjectInputStream stream) throws IOException, ClassNotFoundException {
    ObjectInputStream.GetField fields = stream.readFields();
    lastIndex = fields.get("size", 0); // $NON-NLS-1$
    array = newElementArray(lastIndex);
    for (int i = 0; i < lastIndex; i++) {
      array[i] = (IExpr) stream.readObject();
    }
  }

  /**
   * Removes the object at the specified location from this list.
   *
   * @param location the index of the object to remove.
   * @return the removed object.
   * @throws IndexOutOfBoundsException when {@code location < 0 || >= size()}
   */
  @Override
  public IExpr remove(int location) {
    if (Config.FUZZ_TESTING && hasFlag(Flag.BUILT_IN_EVALED)) {
      throw new NullPointerException("Index: " + location);
    }
    hashValue = 0;
    clearEvalEpoch();
    IExpr result;
    final int size = lastIndex - firstIndex;
    if (0 <= location && location < size) {
      uniformTypeFlags = UniformFlags.remove(size - 1);
      if (location == size - 1) {
        result = array[--lastIndex];
        array[lastIndex] = null;
      } else if (location == 0) {
        result = array[firstIndex];
        array[firstIndex++] = null;
      } else {
        int elementIndex = firstIndex + location;
        result = array[elementIndex];
        if (location < size / 2) {
          System.arraycopy(array, firstIndex, array, firstIndex + 1, location);
          array[firstIndex++] = null;
        } else {
          System.arraycopy(array, elementIndex + 1, array, elementIndex, size - location - 1);
          array[--lastIndex] = null;
        }
      }
      if (firstIndex == lastIndex) {
        firstIndex = lastIndex = 0;
      }
    } else {
      throw new IndexOutOfBoundsException("Index: " + Integer.valueOf(location) + ", Size: "
          + Integer.valueOf(lastIndex - firstIndex));
    }

    return result;
  }

  /**
   * Removes the objects in the specified range from the start to the end, but not including the end
   * index.
   *
   * @param start the index at which to start removing.
   * @param end the index one after the end of the range to remove.
   * @throws IndexOutOfBoundsException when {@code start < 0, start > end} or {@code end > size()}
   */
  @Override
  public void removeRange(int start, int end) {
    hashValue = 0;
    clearEvalEpoch();
    if (start >= 0 && start <= end && end <= (lastIndex - firstIndex)) {
      if (start == end) {
        return;
      }
      int size = lastIndex - firstIndex;
      if (end == size) {
        Arrays.fill(array, firstIndex + start, lastIndex, null);
        lastIndex = firstIndex + start;
      } else if (start == 0) {
        Arrays.fill(array, firstIndex, firstIndex + end, null);
        firstIndex += end;
      } else {
        System.arraycopy(array, firstIndex + end, array, firstIndex + start, size - end);
        int newLast = lastIndex + start - end;
        Arrays.fill(array, newLast, lastIndex, null);
        lastIndex = newLast;
      }
      uniformTypeFlags = UniformFlags.remove(lastIndex - firstIndex);
    } else {
      throw new IndexOutOfBoundsException("Index: " + (lastIndex - firstIndex - end));
    }
  }

  @Override
  public IASTAppendable reverse(IASTAppendable resultList) {
    if (resultList instanceof HMArrayList) {
      HMArrayList list = ((HMArrayList) resultList);
      final int length = argSize();
      if (length > list.array.length - list.lastIndex) {
        list.growAtEnd(length);
      }
      IExpr[] resultArray = list.array;
      int i = firstIndex + argSize();
      while (i > firstIndex) {
        resultArray[list.lastIndex++] = array[i--];
      }
      return list;
    } else if (resultList.isNIL()) {
      resultList = F.ListAlloc(argSize());
    }

    int i = firstIndex + argSize();
    while (i > firstIndex) {
      resultList.append(array[i--]);
    }
    return resultList;
  }

  /**
   * Replaces the element at the specified location in this {@code ArrayList} with the specified
   * object. Internally the <code>hashValue</code> will be reset to <code>0</code>.
   *
   * @param location the index at which to put the specified object.
   * @param expr the object to add.
   * @return the previous element at the index.
   * @throws IndexOutOfBoundsException when {@code location < 0 || >= size()}
   */
  @Override
  public IExpr set(int location, IExpr expr) {
    if (Config.FUZZ_TESTING && hasFlag(Flag.BUILT_IN_EVALED)) {
      throw new NullPointerException("Index: " + location + ", Size: " + (lastIndex - firstIndex));
    }
    argumentsChanged();
    if (location != 0) {
      uniformTypeFlags = UniformFlags.replace(uniformTypeFlags, expr.uniformFlags());
    }
    // if (0 <= location && location < (lastIndex - firstIndex)) {
    IExpr result = array[firstIndex + location];
    array[firstIndex + location] = expr;
    return result;
    // }
    // throw new IndexOutOfBoundsException(
    // "Index: " + Integer.valueOf(location) + ", Size: " + Integer.valueOf(lastIndex -
    // firstIndex));
  }

  /** {@inheritDoc} */
  @Override
  public final int size() {
    return lastIndex - firstIndex;
  }

  @Override
  public void sortInplace(Comparator<IExpr> comparator) {
    if (size() > 1) {
      // the hash code depends on the order of the arguments
      hashValue = 0;
      clearEvalEpoch();
      if (Config.FUZZ_TESTING) {
        try {
          Arrays.sort(array, firstIndex + 1, lastIndex, comparator);
        } catch (java.lang.IllegalArgumentException iae) {
          // java.util.TimSort.mergeHi(TimSort.java:899) - Comparison method violates its general
          // contract!
          throw iae;
        }
      } else {
        Arrays.sort(array, firstIndex + 1, lastIndex, comparator);
      }
    }
  }

  @Override
  public Stream<IExpr> stream() {
    return Arrays.stream(array, firstIndex + 1, lastIndex);
  }

  @Override
  public Stream<IExpr> stream(int startInclusive, int endExclusive) {
    return Arrays.stream(toArray(), firstIndex + startInclusive, firstIndex + endExclusive);
  }

  /**
   * Returns a new array containing all elements contained in this {@code ArrayList}.
   *
   * @return an array of the elements from this {@code ArrayList}
   */
  @Override
  public IExpr[] toArray() {
    int size = lastIndex - firstIndex;
    IExpr[] result = new IExpr[size];
    System.arraycopy(array, firstIndex, result, 0, size);
    return result;
  }

  /**
   * Sets the capacity of this {@code ArrayList} to be the same as the current size.
   *
   * @see #size
   */
  public void trimToSize() {
    int size = lastIndex - firstIndex;
    IExpr[] newArray = newElementArray(size);
    System.arraycopy(array, firstIndex, newArray, 0, size);
    array = newArray;
    firstIndex = 0;
    lastIndex = array.length;
  }

  private void writeObject(ObjectOutputStream stream) throws IOException {
    ObjectOutputStream.PutField fields = stream.putFields();
    int size = lastIndex - firstIndex;
    fields.put("size", size); // $NON-NLS-1$
    stream.writeFields();
    // don't use an iterator here!
    for (int i = 0; i < size; i++) {
      stream.writeObject(get(i));
    }
  }

  @Override
  public ISymbol[] getStampedVariables() {
    return stampedVariables;
  }

  @Override
  public void setStampedVariables(ISymbol[] variables) {
    stampedVariables = variables;
  }
}
