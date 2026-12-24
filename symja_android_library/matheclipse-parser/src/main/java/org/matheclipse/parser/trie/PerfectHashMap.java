/*
 * NOTICE OF LICENSE
 *
 * This source file is subject to the Open Software License (OSL 3.0) that is bundled with this
 * package in the file LICENSE.txt. It is also available through the world-wide-web at
 * http://opensource.org/licenses/osl-3.0.php If you did not receive a copy of the license and are
 * unable to obtain it through the world-wide-web, please send an email to magnos.software@gmail.com
 * so we can send you a copy immediately. If you use any of this software please notify me via our
 * website or email, your feedback is much appreciated.
 *
 * @copyright Copyright (c) 2011 Magnos Software (http://www.magnos.org)
 *
 * @license http://opensource.org/licenses/osl-3.0.php Open Software License (OSL 3.0)
 */

package org.matheclipse.parser.trie;

import java.io.Serializable;
import java.util.Arrays;

/**
 * A map with integer keys, which keeps its entries in the order of the keys. As long as the keys are
 * near to each other they are direct indices into a table of the values. If the range of the keys is
 * much larger than the number of entries, the entries are stored one behind the other together with
 * their sorted keys, so that the memory and an iteration depend on the number of entries only.
 *
 * @author Philip Diffenderfer
 * @param <T> The value type.
 */
@SuppressWarnings("unchecked")
public class PerfectHashMap<T> implements Serializable {

  /** */
  private static final long serialVersionUID = 2L;

  /** A table with at most this capacity is always indexed directly. */
  private static final int MIN_DIRECT_CAPACITY = 16;

  /** The largest capacity of a directly indexed table for each of its entries. */
  private static final int MAX_CAPACITY_PER_ENTRY = 8;

  /** The smallest key of a directly indexed table. */
  private int min;

  /** The number of entries in this map. */
  private int size;

  /** The used length of {@link #values}. */
  private int length;

  /** The sorted keys of the values, or <code>null</code> for a directly indexed table. */
  private int[] keys;

  /** The values in this map; only the first {@link #length} elements are used. */
  private T[] values;

  /** Instantiates an Empty PerfectHashMap. */
  public PerfectHashMap() {
    clear();
  }

  /**
   * Instantiates a PerfectHashMap with a single entry.
   *
   * @param firstKey The key of the first entry.
   * @param firstValue The value of the first entry.
   */
  public PerfectHashMap(int firstKey, T firstValue) {
    putFirst(firstKey, firstValue);
  }

  /**
   * Determines whether a value exists in this map with the given key.
   *
   * @param key The key of the value to search for.
   * @return True if a non-null value exists for the given key.
   */
  public boolean exists(int key) {
    return get(key) != null;
  }

  /**
   * Returns the value associated with the given key.
   *
   * @param key The key of the value to return.
   * @return The value associated with the key, or null if non exists.
   */
  public T get(int key) {
    final int i = indexOf(key);

    return i < 0 ? null : values[i];
  }

  /**
   * The index of the key in {@link #values}.
   *
   * @return a negative value if there is no place for the key in the table
   */
  private int indexOf(int key) {
    if (keys != null) {
      return Arrays.binarySearch(keys, 0, length, key);
    }
    // in long arithmetic: the difference of two keys may exceed the int range
    final long i = (long) key - min;

    return i < 0 || i >= length ? -1 : (int) i;
  }

  /**
   * Puts the key and associated value in this map.
   *
   * @param key The key to use that determines placement of the value.
   * @param value The value to add to the map.
   * @return The previous value with the same key, or null if non existed.
   */
  public T put(int key, T value) {
    if (size == 0) {
      putFirst(key, value);

      return null;
    }

    int i = indexOf(key);
    if (i >= 0) {
      final T previousValue = values[i];

      if (previousValue == null) {
        size++;
      }

      values[i] = value;

      return previousValue;
    }

    final long first = Math.min(key, getMin());
    final long range = Math.max(key, getMax()) - first + 1;
    final boolean direct =
        range <= Math.max(MIN_DIRECT_CAPACITY, (long) MAX_CAPACITY_PER_ENTRY * (size + 1));

    if (direct) {
      if (keys != null) {
        toDirect((int) first, (int) range);
      } else if (key < min) {
        insert(0, min - key);
        min = key;
      } else {
        insert(length, (int) range - length);
      }
      values[key - min] = value;
    } else {
      if (keys == null) {
        toSorted();
      }
      i = -Arrays.binarySearch(keys, 0, length, key) - 1;
      insert(i, 1);
      keys[i] = key;
      values[i] = value;
    }
    size++;

    return null;
  }

  /**
   * Makes room for <code>count</code> elements in front of the element at <code>index</code>. The
   * capacity grows by a factor, so that appending one entry after the other takes linear time.
   */
  private void insert(int index, int count) {
    final int newLength = length + count;
    final int tail = length - index;

    if (newLength > values.length) {
      final int capacity = Math.max(newLength, length + (length >> 1));
      final T[] newValues = (T[]) new Object[capacity];
      System.arraycopy(values, 0, newValues, 0, index);
      System.arraycopy(values, index, newValues, index + count, tail);
      values = newValues;
      if (keys != null) {
        final int[] newKeys = new int[capacity];
        System.arraycopy(keys, 0, newKeys, 0, index);
        System.arraycopy(keys, index, newKeys, index + count, tail);
        keys = newKeys;
      }
    } else {
      System.arraycopy(values, index, values, index + count, tail);
      Arrays.fill(values, index, index + count, null);
      if (keys != null) {
        System.arraycopy(keys, index, keys, index + count, tail);
      }
    }
    length = newLength;
  }

  /** Changes to a table which is indexed directly and starts with the key <code>first</code>. */
  private void toDirect(int first, int capacity) {
    final T[] newValues = (T[]) new Object[capacity];
    for (int i = 0; i < length; i++) {
      newValues[keys[i] - first] = values[i];
    }
    values = newValues;
    keys = null;
    min = first;
    length = capacity;
  }

  /** Changes to a table with sorted keys. */
  private void toSorted() {
    final int[] newKeys = new int[size + 1];
    final T[] newValues = (T[]) new Object[size + 1];
    int count = 0;
    for (int i = 0; i < length; i++) {
      if (values[i] != null) {
        newKeys[count] = min + i;
        newValues[count++] = values[i];
      }
    }
    keys = newKeys;
    values = newValues;
    length = count;
  }

  /**
   * Puts the first key/value entry into the map.
   *
   * @param firstKey The key of the first entry.
   * @param firstValue The value of the first entry.
   */
  private void putFirst(int firstKey, T firstValue) {
    min = firstKey;
    keys = null;
    values = (T[]) new Object[1];
    values[0] = firstValue;
    size = 1;
    length = 1;
  }

  /** Removes all keys and values from the map. */
  public void clear() {
    min = 0;
    keys = null;
    values = (T[]) new Object[0];
    size = 0;
    length = 0;
  }

  /**
   * Removes the value with the given key.
   *
   * @param key The key of the value to remove.
   * @return True if a value was found with the given key, otherwise false.
   */
  public boolean remove(int key) {
    final int i = indexOf(key);

    if (i < 0 || values[i] == null) {
      return false;
    }

    if (size == 1) {
      clear();

      return true;
    }

    size--;
    if (keys != null) {
      System.arraycopy(keys, i + 1, keys, i, length - i - 1);
      System.arraycopy(values, i + 1, values, i, length - i - 1);
      values[--length] = null;
    } else {
      values[i] = null;
      if (i == 0) {
        // the first element is always the one of the smallest key
        int first = 1;
        while (values[first] == null) {
          first++;
        }
        values = Arrays.copyOfRange(values, first, length);
        length -= first;
        min += first;
      } else {
        while (values[length - 1] == null) {
          length--;
        }
      }
    }

    return true;
  }

  /**
   * Returns the smallest key in the map.
   *
   * @return The smallest key stored in this map.
   */
  public int getMin() {
    return keys != null ? keys[0] : min;
  }

  /**
   * Returns the largest key in the map.
   *
   * @return The largest key stored in this map.
   */
  public int getMax() {
    return keys != null ? keys[length - 1] : min + length - 1;
  }

  /**
   * Determines whether there are any entries in this map.
   *
   * @return True if there are no key/values, otherwise false.
   */
  public boolean isEmpty() {
    return (size == 0);
  }

  /**
   * Returns the number of entries in this map.
   *
   * @return The number of entries in this map.
   */
  public int size() {
    return size;
  }

  /**
   * The used capacity of the underlying table: the number of indices for {@link #valueAt(int)}.
   *
   * @return The current capacity of the map.
   */
  public int capacity() {
    return length;
  }

  /**
   * Returns the value at the given index. The indices are in the order of the keys.
   *
   * @param index 0 for the first entry in the map, {@link #capacity()} - 1 for the last entry in
   *        the map. Entries in between these may be null, meaning a value has not been added for
   *        the key {@link #keyAt(int)}.
   * @return The value with the key {@link #keyAt(int)} or null if that value/key doesn't exist.
   */
  public T valueAt(int index) {
    return values[index];
  }

  /**
   * Returns the key at the given index of {@link #valueAt(int)}.
   *
   * @param index an index from 0 to {@link #capacity()} - 1
   */
  public int keyAt(int index) {
    return keys != null ? keys[index] : min + index;
  }

  /**
   * The index of the first entry whose key is greater than <code>key</code>. An iteration which
   * remembers the key of the last entry instead of its index isn't disturbed, if entries are
   * removed.
   *
   * @return {@link #capacity()} if there is no such entry
   */
  public int indexAfter(int key) {
    int i;
    if (keys != null) {
      i = Arrays.binarySearch(keys, 0, length, key);
      return i >= 0 ? i + 1 : -i - 1;
    }
    i = (int) Math.min(length, Math.max(0L, (long) key - min + 1));
    while (i < length && values[i] == null) {
      i++;
    }
    return i;
  }
}
