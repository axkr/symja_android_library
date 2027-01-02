/*
 * MIT License
 *
 * Copyright (c) 2002-2026 Mikko Tommila
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package org.matheclipse.external.apfloat.spi;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.PushbackReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.stream.Stream;
import static java.util.Comparator.comparing;

import org.apfloat.Apfloat;
import org.apfloat.ApfloatContext;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.InfiniteExpansionException;
import org.apfloat.OverflowException;
import org.apfloat.spi.ApfloatImpl;
import org.apfloat.spi.DataStorageBuilder;
import org.apfloat.spi.DataStorage;
import org.apfloat.spi.ArrayAccess;
import org.apfloat.spi.AdditionBuilder;
import org.apfloat.spi.AdditionStrategy;
import org.apfloat.spi.ConvolutionBuilder;
import org.apfloat.spi.ConvolutionStrategy;
import org.apfloat.spi.Util;
import org.apfloat.internal.ApfloatInternalException;
import org.apfloat.internal.ImplementationMismatchException;
import org.apfloat.internal.RadixMismatchException;
import static org.apfloat.spi.RadixConstants.*;
import static org.apfloat.internal.LongRadixConstants.*;

/**
 * The <code>LongApfloatImpl</code> of apfloat 1.16.0 with a second representation for numbers of up to
 * {@link #MAX_COMPACT_SIZE} words, which is about 540 decimal digits. Their mantissa is a plain
 * <code>long[]</code> and the basic operations are loops over arrays. The library always goes through
 * <code>DataStorage</code> objects and their iterators, which takes most of the time at the 20 to 100
 * digits of a typical evaluation.<p>
 *
 * Every operation has the words, the precision and the exponent of the library's operation: the sizes
 * of the intermediate results and the truncation are the same. Larger numbers run through the
 * unchanged algorithms of the library.<p>
 *
 * The class is selected by {@link CompactBuilderFactory}, which is set in the resource
 * <code>apfloat.properties</code>.
 *
 * @author Mikko Tommila (the algorithms and the representation of large numbers)
 */

public class CompactApfloatImpl
    implements ApfloatImpl
{
    // Implementation notes:
    // - The dataStorage must never contain leading zeros or trailing zeros
    // - If precision is reduced then the dataStorage can contain trailing zeros (physically in the middle)
    // - The dataStorage should not be unnecessarily subsequenced if precision is reduced e.g. to allow autoconvolution
    // - Precision is in digits but exponent is in base units
    private CompactApfloatImpl(int sign, long precision, long exponent, DataStorage dataStorage, int radix)
    {
        this.sign = sign;
        this.precision = precision;
        this.exponent = exponent;
        this.radix = radix;
        setStorage(dataStorage);
    }

    /** The words must not be changed afterwards. They have no zero in front and none at the end. */
    private CompactApfloatImpl(int sign, long precision, long exponent, long[] words, int radix)
    {
        this.sign = sign;
        this.precision = precision;
        this.exponent = exponent;
        this.words = words;
        this.radix = radix;
    }

    /** The same mantissa as another number. */
    private CompactApfloatImpl(int sign, long precision, CompactApfloatImpl mantissa)
    {
        this.sign = sign;
        this.precision = precision;
        this.exponent = mantissa.exponent;
        this.words = mantissa.words;
        this.dataStorage = mantissa.dataStorage;
        this.radix = mantissa.radix;
        this.initialDigits = mantissa.initialDigits;
    }

    private void setStorage(DataStorage dataStorage)
    {
        if (dataStorage != null && dataStorage.getSize() <= MAX_COMPACT_SIZE)
        {
            int size = (int) dataStorage.getSize();
            long[] data = new long[size];
            try (ArrayAccess arrayAccess = dataStorage.getArray(DataStorage.READ, 0, size))
            {
                System.arraycopy(arrayAccess.getLongData(), arrayAccess.getOffset(), data, 0, size);
            }
            this.words = data;
            this.dataStorage = null;
        }
        else
        {
            this.words = null;
            this.dataStorage = dataStorage;
        }
    }

    /** The mantissa as the library has it. */
    private DataStorage storage()
    {
        DataStorage dataStorage = this.dataStorage;
        if (dataStorage == null && this.words != null)
        {
            // Not synchronized; it's OK if multiple threads set this at the same time
            dataStorage = createDataStorage(this.words.length);
            dataStorage.setSize(this.words.length);
            try (ArrayAccess arrayAccess = dataStorage.getArray(DataStorage.WRITE, 0, this.words.length))
            {
                System.arraycopy(this.words, 0, arrayAccess.getData(), arrayAccess.getOffset(), this.words.length);
            }
            dataStorage.setReadOnly();
            this.dataStorage = dataStorage;
        }
        return dataStorage;
    }

    /** The number of words of the mantissa, without regard to the precision. */
    private long dataSize()
    {
        return (this.words != null ? this.words.length : this.dataStorage.getSize());
    }

    /**
     * Create a new <code>CompactApfloatImpl</code> instance from a String.
     *
     * @param value The string to be parsed to a number.
     * @param precision The precision of the number (in digits of the radix).
     * @param radix The radix in which the number is created.
     * @param isInteger Specifies if the number to be parsed from the string is to be treated as an integer or not.
     *
     * @exception NumberFormatException If the number is not valid.
     */

    public CompactApfloatImpl(String value, long precision, int radix, boolean isInteger)
        throws NumberFormatException, ApfloatRuntimeException
    {
        checkRadix(radix);

        assert (precision == Apfloat.DEFAULT || precision > 0);

        this.radix = radix;

        // Default sign if not specified
        this.sign = 1;

        int startIndex = -1,
            pointIndex = -1,
            expIndex = -1,
            leadingZeros = 0,
            trailingZeros = 0,
            digitSize = 0;

        // Scan through the string looking for various things
        for (int i = 0; i < value.length(); i++)
        {
            char c = value.charAt(i);
            int digit = Character.digit(c, radix);

            // Note that checking for a valid digit takes place before checking for e or E in the string
            if (digit == -1)
            {
                if (i == 0 && (c == '-' || c == '+'))
                {
                    // Get sign
                    this.sign = (c == '-' ? -1 : 1);
                }
                else if (!isInteger && c == '.' && pointIndex == -1)
                {
                    // Mark decimal point location
                    pointIndex = digitSize;
                }
                else if (!isInteger && (c == 'e' || c == 'E') && expIndex == -1)
                {
                    // Mark index after which the exponent is specified
                    expIndex = i;
                    break;
                }
                else
                {
                    throw new NumberFormatException("Invalid character: " + c + " at position " + i);
                }
            }
            else
            {
                if (leadingZeros == digitSize && digit == 0)
                {
                    // Increase number of leading zeros
                    leadingZeros++;
                }
                else if (startIndex == -1)
                {
                    // Mark index where the significant digits start
                    startIndex = i;
                }

                // Increase number of digits
                digitSize++;

                if (digit == 0)
                {
                    // Increase number of trailing zeros
                    trailingZeros++;
                }
                else
                {
                    // Reset number of trailing zeros
                    trailingZeros = 0;
                }
            }
        }

        // Check if no digits were specified
        if (digitSize == 0)
        {
            throw new NumberFormatException("No digits");
        }

        // Check if this number is zero
        if (startIndex == -1)
        {
            this.sign = 0;
            this.precision = Apfloat.INFINITE;
            this.exponent = 0;
            this.dataStorage = null;

            return;
        }

        // Default precision is number of significant digits, if not specified
        if (precision == Apfloat.DEFAULT)
        {
            assert (!isInteger);
            precision = digitSize - leadingZeros;
        }
        this.precision = precision;

        // Size of integer part
        int integerSize = (pointIndex >= 0 ? pointIndex : digitSize) - leadingZeros;

        // Read exponent as specified in string
        if (expIndex >= 0)
        {
            // Thanks to Charles Oliver Nutter for finding this bug
            String expString = value.substring(expIndex + 1);
            if (expString.startsWith("+"))
            {
                expString = expString.substring(1);
            }

            try
            {
                this.exponent = Long.parseLong(expString);
            }
            catch (NumberFormatException nfe)
            {
                throw new NumberFormatException("Invalid exponent: " + expString);
            }
        }
        else
        {
            this.exponent = 0;
        }

        // Do not allow the exponent to be too close to the limits (MIN_VALUE, MAX_VALUE), leave some slack
        int slack = BASE_DIGITS[radix];

        // Check for overflow in exponent, roughly
        if (integerSize >= -slack && this.exponent >= Long.MAX_VALUE - integerSize - slack)
        {
            throw new NumberFormatException("Exponent overflow");
        }
        else if (integerSize <= slack && this.exponent <= Long.MIN_VALUE - integerSize + slack)
        {
            // Underflow
            this.sign = 0;
            this.precision = Apfloat.INFINITE;
            this.exponent = 0;
            this.dataStorage = null;

            return;
        }

        // Adjust exponent by decimal point location
        this.exponent += integerSize;

        // Exponent rounded towards positive infinity to base unit
        long baseExp = (this.exponent + (this.exponent > 0 ? BASE_DIGITS[radix] - 1 : 0)) / BASE_DIGITS[radix];

        // Check for overflow in exponent as represented in base units
        if (baseExp > MAX_EXPONENT[this.radix])
        {
            throw new OverflowException("Overflow", "overflow");
        }
        else if (baseExp < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            this.sign = 0;
            this.precision = Apfloat.INFINITE;
            this.exponent = 0;
            this.dataStorage = null;

            return;
        }

        // Leading zeros in first base unit
        int digitsInBase = (int) (baseExp * BASE_DIGITS[radix] - this.exponent);

        // The stored exponent is really the one per base unit
        this.exponent = baseExp;

        // Remove leading and trailing zeros from size
        digitSize -= leadingZeros + trailingZeros;

        // Limit number of significant digits by specified precision
        digitSize = (int) Math.min(digitSize, precision);

        // Needed storage size in longs
        int size = (int) getBasePrecision(digitSize, BASE_DIGITS[radix] - digitsInBase);

        this.dataStorage = createDataStorage(size);
        this.dataStorage.setSize(size);

        // Base unit that is constructed and stored to an element of the data storage
        long word = 0;

        DataStorage.Iterator iterator = this.dataStorage.iterator(DataStorage.WRITE, 0, size);

        // Set the data
        for (int i = startIndex; digitSize > 0; i++)
        {
            char c = value.charAt(i);
            if (c == '.')
            {
                continue;
            }

            int digit = Character.digit(c, radix);
            word *= (long) radix;
            word += (long) digit;

            if (digitSize == 1)
            {
                // Last digit
                while (digitsInBase < BASE_DIGITS[radix] - 1)
                {
                    // Fill last word with trailing zeros
                    word *= (long) radix;
                    digitsInBase++;
                }
            }

            if (++digitsInBase == BASE_DIGITS[radix])
            {
                // Word is full, write word
                digitsInBase = 0;
                iterator.setLong(word);
                iterator.next();
                word = 0;
            }

            digitSize--;
        }

        assert (!iterator.hasNext());

        this.dataStorage.setReadOnly();
        setStorage(this.dataStorage);
    }

    /**
     * Create a new <code>CompactApfloatImpl</code> instance from a <code>long</code>.
     *
     * @param value The value of the number.
     * @param precision The precision of the number (in digits of the radix).
     * @param radix The radix in which the number is created.
     *
     * @exception NumberFormatException If the number is not valid.
     */

    public CompactApfloatImpl(long value, long precision, int radix)
        throws NumberFormatException, ApfloatRuntimeException
    {
        checkRadix(radix);

        assert (precision > 0);

        this.radix = radix;

        // Faster to set now than calculate later
        this.isOne = (value == 1 ? 1 : 0);

        if (value > 0)
        {
            this.sign = 1;
            value = -value;         // Calculate here as negative to handle 0x8000000000000000
        }
        else if (value < 0)
        {
            this.sign = -1;
        }
        else
        {
            this.sign = 0;
            this.precision = Apfloat.INFINITE;
            this.exponent = 0;
            this.dataStorage = null;

            return;
        }

        this.precision = precision;

        int size;
        long[] data = new long[MAX_LONG_SIZE];
        long longBase = (long) BASE[radix];

        if (-longBase < value)
        {
            size = 1;                               // Nonzero
            data[MAX_LONG_SIZE - 1] = (long) -value;
        }
        else
        {
            for (size = 0; value != 0; size++)
            {
                long newValue = value / longBase;
                data[MAX_LONG_SIZE - 1 - size] = (long) (newValue * longBase - value);   // Negated here
                value = newValue;
            }
        }

        this.exponent = size;

        this.initialDigits = getDigits(data[MAX_LONG_SIZE - size]);

        // Check if precision in longs is less than size; truncate size if so
        long basePrecision = getBasePrecision(precision, this.initialDigits);
        if (basePrecision < size)
        {
            size = (int) basePrecision;
        }

        // Remove trailing zeros from data
        while (data[MAX_LONG_SIZE - 1 - (int) this.exponent + size] == 0)
        {
            size--;
        }

        this.words = Arrays.copyOfRange(data, MAX_LONG_SIZE - (int) this.exponent, MAX_LONG_SIZE - (int) this.exponent + size);
    }

    /**
     * Create a new <code>CompactApfloatImpl</code> instance from a <code>double</code>.
     *
     * @param value The value of the number.
     * @param precision The precision of the number (in digits of the radix).
     * @param radix The radix in which the number is created.
     *
     * @exception NumberFormatException If the number is not valid.
     */

    public CompactApfloatImpl(double value, long precision, int radix)
        throws NumberFormatException, ApfloatRuntimeException
    {
        checkRadix(radix);

        if (Double.isInfinite(value) || Double.isNaN(value))
        {
            throw new NumberFormatException(value + " is not a valid number");
        }

        this.radix = radix;

        if (value > 0)
        {
            this.sign = 1;
        }
        else if (value < 0)
        {
            this.sign = -1;
            value = -value;
        }
        else
        {
            this.sign = 0;
            this.precision = Apfloat.INFINITE;
            this.exponent = 0;
            this.dataStorage = null;

            return;
        }

        this.precision = precision;

        int size;
        long[] data = new long[MAX_DOUBLE_SIZE];
        double doubleBase = (double) BASE[radix];

        this.exponent = (long) Math.floor(Math.log(value) / Math.log(doubleBase));
        // Avoid overflow in intermediate value
        if (this.exponent > 0)
        {
            value *= Math.pow(doubleBase, (double) -this.exponent);
        }
        else if (this.exponent < 0)
        {
            value *= Math.pow(doubleBase, (double) (-this.exponent - MAX_DOUBLE_SIZE));
            value *= Math.pow(doubleBase, (double) MAX_DOUBLE_SIZE);
        }
        this.exponent++;

        if (value < 1.0)
        {
            // Round-off error in case the input was very close but just under the base, e.g. 9.999999999999996E-10
            value = 1.0;
        }

        for (size = 0; size < MAX_DOUBLE_SIZE && value > 0.0; size++)
        {
            double tmp = Math.floor(value);

            assert (tmp <= doubleBase);

            if (tmp == doubleBase)
            {
                // Round-off error e.g. in case of the number being exactly 1/radix
                tmp -= 1.0;
            }

            data[size] = (long) tmp;
            value -= tmp;
            value *= doubleBase;
        }

        this.initialDigits = getDigits(data[0]);

        // Check if precision in longs is less than size; truncate size if so
        long basePrecision = getBasePrecision(precision, this.initialDigits);
        if (basePrecision < size)
        {
            size = (int) basePrecision;
        }

        // Remove trailing zeros from data
        while (data[size - 1] == 0)
        {
            size--;
        }

        this.words = Arrays.copyOfRange(data, 0, size);
    }

    private static long readExponent(PushbackReader in)
        throws IOException, NumberFormatException
    {
        StringBuilder buffer = new StringBuilder(20);
        int input;

        for (long i = 0; (input = in.read()) != -1; i++)
        {
            char c = (char) input;
            int digit = Character.digit(c, 10);         // Exponent is always in base 10

            if (i == 0 && c == '-' ||
                digit != -1)
            {
                buffer.append(c);
            }
            else
            {
                // Stop at first invalid character and put it back
                in.unread(input);
                break;
            }
        }

        return Long.parseLong(buffer.toString());
    }

    /**
     * Create a new <code>CompactApfloatImpl</code> instance reading from a stream.<p>
     *
     * Implementation note: this constructor calls the <code>in</code> stream's
     * single-character <code>read()</code> method. If the underlying stream doesn't
     * explicitly implement this method in some efficient way, but simply inherits it
     * from the <code>Reader</code> base class, performance will suffer as the default
     * <code>Reader</code> method creates a <code>new char[1]</code> on every call to
     * <code>read()</code>.
     *
     * @param in The stream to read from.
     * @param precision The precision of the number (in digits of the radix).
     * @param radix The radix in which the number is created.
     * @param isInteger Specifies if the number to be parsed from the stream is to be treated as an integer or not.
     *
     * @exception IOException If an I/O error occurs accessing the stream.
     * @exception NumberFormatException If the number is not valid.
     */

    public CompactApfloatImpl(PushbackReader in, long precision, int radix, boolean isInteger)
        throws IOException, NumberFormatException, ApfloatRuntimeException
    {
        this(in, precision, radix, getBlockSize(), isInteger);
    }

    /**
     * Create a new <code>CompactApfloatImpl</code> instance reading from a stream. A hint for the size of the number can be specified.<p>
     *
     * Implementation note: this constructor calls the <code>in</code> stream's
     * single-character <code>read()</code> method. If the underlying stream doesn't
     * explicitly implement this method in some efficient way, but simply inherits it
     * from the <code>Reader</code> base class, performance will suffer as the default
     * <code>Reader</code> method creates a <code>new char[1]</code> on every call to
     * <code>read()</code>.
     *
     * @param in The stream to read from.
     * @param precision The precision of the number (in digits of the radix).
     * @param radix The radix in which the number is created.
     * @param isInteger Specifies if the number to be parsed from the stream is to be treated as an integer or not.
     * @param initialSize The initially allocated size (in digits of the radix) for the number.
     *
     * @exception IOException If an I/O error occurs accessing the stream.
     * @exception NumberFormatException If the number is not valid.
     *
     * @since 1.16.0
     */

    public CompactApfloatImpl(PushbackReader in, long precision, int radix, boolean isInteger, long initialSize)
        throws IOException, NumberFormatException, ApfloatRuntimeException
    {
        // Needed initial storage size in longs (but only if the digits align on an element boundary)
        this(in, precision, radix, Long.divideUnsigned(initialSize + BASE_DIGITS[radix] - 1, BASE_DIGITS[radix]), isInteger);
    }

    private CompactApfloatImpl(PushbackReader in, long precision, int radix, long initialSize, boolean isInteger)
        throws IOException, NumberFormatException, ApfloatRuntimeException
    {
        checkRadix(radix);

        assert (precision == Apfloat.DEFAULT || precision > 0);
        assert (initialSize > 0);

        this.radix = radix;

        // Default sign if not specified
        this.sign = 1;

        // Allocate a reasonable memory block, since we don't know how much data to expect
        long previousAllocatedSize = 0,
             allocatedSize = initialSize;
        this.dataStorage = createDataStorage(initialSize);
        this.dataStorage.setSize(initialSize);

        // Base unit that is constructed and stored to an element of the data storage
        long word = 0;

        // Number of digits stored in word
        int digitsInBase = 0;

        DataStorage.Iterator iterator = this.dataStorage.iterator(DataStorage.WRITE, previousAllocatedSize, allocatedSize);

        int input;
        long actualSize = 0,
             startIndex = -1,
             pointIndex = -1,
             leadingZeros = 0,
             trailingZeros = 0,
             digitSize = 0;

        // Scan through the string looking for various things
        for (long i = 0; (input = in.read()) != -1; i++)
        {
            char c = (char) input;
            int digit = Character.digit(c, radix);

            // Note that checking for a valid digit takes place before checking for e or E in the string
            if (digit == -1)
            {
                if (i == 0 && (c == '-' || c == '+'))
                {
                    // Get sign
                    this.sign = (c == '-' ? -1 : 1);
                }
                else if (!isInteger && c == '.' && pointIndex == -1)
                {
                    // Mark decimal point location
                    pointIndex = digitSize;
                }
                else if (!isInteger && digitSize > 0 && (c == 'e' || c == 'E'))
                {
                    // Read the exponent and stop
                    this.exponent = readExponent(in);
                    break;
                }
                else
                {
                    // Stop at first invalid character and put it back
                    in.unread(input);
                    break;
                }
            }
            else
            {
                if (leadingZeros == digitSize && digit == 0)
                {
                    // Increase number of leading zeros
                    leadingZeros++;
                }
                else
                {
                    if (startIndex == -1)
                    {
                        // Mark index where the significant digits start
                        startIndex = i;
                    }

                    // Set the data
                    word *= (long) radix;
                    word += (long) digit;

                    // Reallocate storage if needed; done here to prepare storing last (partial) word
                    if (actualSize == allocatedSize)
                    {
                        if (actualSize == initialSize)
                        {
                            // Initial memory block size exceeded; prepare to allocate anything
                            DataStorage dataStorage = createDataStorage(Long.MAX_VALUE / Long.BYTES);
                            dataStorage.copyFrom(this.dataStorage, actualSize);
                            this.dataStorage = dataStorage;
                        }
                        previousAllocatedSize = allocatedSize;
                        allocatedSize += getBlockSize();
                        this.dataStorage.setSize(allocatedSize);
                        iterator.close();
                        iterator = this.dataStorage.iterator(DataStorage.WRITE, previousAllocatedSize, allocatedSize);
                    }

                    if (++digitsInBase == BASE_DIGITS[radix])
                    {
                        // Word is full, write word
                        digitsInBase = 0;
                        iterator.setLong(word);
                        iterator.next();
                        word = 0;
                        actualSize++;
                    }
                }

                // Increase number of digits
                digitSize++;

                if (digit == 0)
                {
                    // Increase number of trailing zeros
                    trailingZeros++;
                }
                else
                {
                    // Reset number of trailing zeros
                    trailingZeros = 0;
                }
            }
        }

        // Check if no digits were specified
        if (digitSize == 0)
        {
            throw new NumberFormatException("No digits");
        }

        // Check if this number is zero
        if (startIndex == -1)
        {
            this.sign = 0;
            this.precision = Apfloat.INFINITE;
            this.exponent = 0;
            this.dataStorage = null;

            return;
        }

        // Handle last word
        if (digitsInBase > 0 && word != 0)
        {
            // Last digit
            while (digitsInBase < BASE_DIGITS[radix])
            {
                // Fill last word with trailing zeros
                word *= (long) radix;
                digitsInBase++;
            }

            // Write word
            iterator.setLong(word);
            actualSize++;
        }

        iterator.close();

        // Default precision is number of significant digits, if not specified
        if (precision == Apfloat.DEFAULT)
        {
            assert (!isInteger);
            precision = digitSize - leadingZeros;
        }
        this.precision = precision;

        // Size of integer part
        long integerSize = (pointIndex >= 0 ? pointIndex : digitSize) - leadingZeros;

        // Do not allow the exponent to be too close to the limits (MIN_VALUE, MAX_VALUE), leave some slack
        int slack = BASE_DIGITS[radix];

        // Check for overflow in exponent, roughly
        if (integerSize >= -slack && this.exponent >= Long.MAX_VALUE - integerSize - slack)
        {
            throw new NumberFormatException("Exponent overflow");
        }
        else if (integerSize <= slack && this.exponent <= Long.MIN_VALUE - integerSize + slack)
        {
            // Underflow
            this.sign = 0;
            this.precision = Apfloat.INFINITE;
            this.exponent = 0;
            this.dataStorage = null;

            return;
        }

        // Adjust exponent by decimal point location
        this.exponent += integerSize;

        // Exponent rounded towards negative infinity to base unit
        long baseExp = (this.exponent - (this.exponent < 0 ? BASE_DIGITS[radix] - 1 : 0)) / BASE_DIGITS[radix];

        // Check for overflow in exponent as represented in base units
        if (baseExp > MAX_EXPONENT[this.radix])
        {
            throw new OverflowException("Overflow", "overflow");
        }
        else if (baseExp < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            this.sign = 0;
            this.precision = Apfloat.INFINITE;
            this.exponent = 0;
            this.dataStorage = null;

            return;
        }

        // How much the data needs to be shifted
        int bias = (int) (this.exponent - baseExp * BASE_DIGITS[radix]);

        // The stored exponent is really the one per base unit
        this.exponent = baseExp;

        // Remove leading and trailing zeros from size
        digitSize -= leadingZeros + trailingZeros;

        // Limit number of significant digits by specified precision
        digitSize = Math.min(digitSize, precision);

        // Needed storage size in longs
        actualSize = (digitSize + BASE_DIGITS[radix] - 1) / BASE_DIGITS[radix];

        // Truncate allocated space to actually used amount
        this.dataStorage.setSize(actualSize);

        this.dataStorage.setReadOnly();

        if (bias != 0)
        {
            // Shift by bias
            long factor = 1;

            for (int i = 0; i < bias; i++)
            {
                factor *= radix;
            }

            CompactApfloatImpl tmp = (CompactApfloatImpl) multiply(new CompactApfloatImpl(factor, Apfloat.INFINITE, radix));

            this.exponent = tmp.exponent;
            this.words = tmp.words;
            this.dataStorage = tmp.dataStorage;
            this.initialDigits = UNDEFINED;     // Needs to be reset
        }
        else
        {
            setStorage(this.dataStorage);
        }
    }

    // Returns number of trailing zeros before specified index
    private static long getTrailingZeros(DataStorage dataStorage, long index)
        throws ApfloatRuntimeException
    {
        long count = 0;

        try (DataStorage.Iterator iterator = dataStorage.iterator(DataStorage.READ, index, 0))
        {
            while (iterator.hasNext())
            {
                if (iterator.getLong() != 0)
                {
                    break;
                }

                iterator.next();
                count++;
            }
        }

        return count;
    }

    // Returns number of leading zeros starting from specified index
    private static long getLeadingZeros(DataStorage dataStorage, long index)
        throws ApfloatRuntimeException
    {
        long count = 0;

        try (DataStorage.Iterator iterator = dataStorage.iterator(DataStorage.READ, index, dataStorage.getSize()))
        {
            while (iterator.hasNext())
            {
                if (iterator.getLong() != 0)
                {
                    break;
                }

                iterator.next();
                count++;
            }
        }

        return count;
    }

    @Override
    public ApfloatImpl addOrSubtract(ApfloatImpl x, boolean subtract)
        throws ApfloatRuntimeException
    {
        if (!(x instanceof CompactApfloatImpl))
        {
            throw new ImplementationMismatchException("Wrong operand type: " + x.getClass().getName(), "type.mismatch", x.getClass().getName());
        }

        CompactApfloatImpl that = (CompactApfloatImpl) x;

        if (this.radix != that.radix)
        {
            throw new RadixMismatchException("Cannot use numbers with different radixes: " + this.radix + " and " + that.radix, "radix.mismatch", this.radix, that.radix);
        }

        assert (this.sign != 0);
        assert (that.sign != 0);

        if (this.words != null && that.words != null)
        {
            CompactApfloatImpl sum = compactAddOrSubtract(that, subtract);
            if (sum != null)
            {
                return sum;
            }
        }

        int realThatSign = (subtract ? -that.sign : that.sign);
        boolean reallySubtract = (this.sign != realThatSign);

        ApfloatContext ctx = ApfloatContext.getContext();
        AdditionBuilder<Long> additionBuilder = ctx.getBuilderFactory().getAdditionBuilder(Long.TYPE);
        AdditionStrategy<Long> additionStrategy = additionBuilder.createAddition(this.radix);

        int sign;
        long exponent,
             precision;
        DataStorage dataStorage;

        if (this == that)
        {
            if (reallySubtract)
            {
                // x - x = 0

                return zero();
            }
            else
            {
                // x + x = 2 * x

                sign = this.sign;
                exponent = this.exponent;
                precision = this.precision;
                long size = getSize() + 1;

                dataStorage = createDataStorage(size);
                dataStorage.setSize(size);

                long carry;

                DataStorage.Iterator src1 = storage().iterator(DataStorage.READ, size - 1, 0),
                                     src2 = storage().iterator(DataStorage.READ, size - 1, 0);   // Sub-optimal: could be the same
                try (DataStorage.Iterator dst = dataStorage.iterator(DataStorage.WRITE, size, 0))
                {
                    carry = additionStrategy.add(src1, src2, (long) 0, dst, size - 1);

                    dst.setLong(carry);
                }

                size -= getTrailingZeros(dataStorage, size);

                // Check if carry occurred
                int carrySize = (int) carry,
                    leadingZeros = 1 - carrySize;

                dataStorage = dataStorage.subsequence(leadingZeros, size - leadingZeros);
                exponent += carrySize;

                if (this.exponent == MAX_EXPONENT[this.radix] && carrySize > 0)
                {
                    throw new OverflowException("Overflow", "overflow");
                }

                if (precision != Apfloat.INFINITE &&
                    (carrySize > 0 || getInitialDigits(dataStorage) > getInitialDigits()))
                {
                    // Carry overflow for most significant digit; number of significant digits increases by one
                    precision++;
                }
            }
        }
        else
        {
            // Now this != that

            int comparison;
            if (scale() > that.scale())
            {
                comparison = 1;
            }
            else if (scale() < that.scale())
            {
                comparison = -1;
            }
            else if (reallySubtract)
            {
                comparison = compareMantissaTo(that);           // Might be sub-optimal, but a more efficient algorithm would be complicated
            }
            else
            {
                comparison = 1;                                 // Add equally big numbers; arbitrarily choose one
            }

            CompactApfloatImpl big,
                               small;

            if (comparison > 0)
            {
                big = this;
                small = that;
                sign = this.sign;
            }
            else if (comparison < 0)
            {
                big = that;
                small = this;
                sign = realThatSign;
            }
            else
            {
                // x - x = 0
                return zero();
            }

            long scaleDifference = big.scale() - small.scale(),
                 exponentDifference,
                 size,
                 bigSize,
                 smallSize;

            if (scaleDifference < 0)
            {
                // Small number is completely insignificantly small compared to big
                precision = big.precision;
                exponent = big.exponent;
                bigSize = big.getSize();
                smallSize = 0;
                size = bigSize;
                exponentDifference = bigSize;
            }
            else
            {
                precision = Math.min(big.precision, Util.ifFinite(small.precision, scaleDifference + small.precision)); // Detects overflow also
                long basePrecision = Math.min(MAX_EXPONENT[this.radix], getBasePrecision(precision, big.getInitialDigits()));
                exponent = big.exponent;

                exponentDifference = big.exponent - small.exponent;
                size = Math.min(basePrecision, Math.max(big.getSize(), exponentDifference + small.getSize()));
                bigSize = Math.min(size, big.getSize());
                smallSize = Math.max(0, Math.min(size - exponentDifference, small.getSize()));
            }

            long dstSize = size + 1;                    // One extra word for carry overflow
            dataStorage = createDataStorage(dstSize);
            dataStorage.setSize(dstSize);

            long carry = 0;

            DataStorage.Iterator src1 = big.storage().iterator(DataStorage.READ, bigSize, 0),
                                 src2 = small.storage().iterator(DataStorage.READ, smallSize, 0);
            try (DataStorage.Iterator dst = dataStorage.iterator(DataStorage.WRITE, dstSize, 0))
            {
                // big:       XXXXXXXX               XXXX
                // small:         XXXXXXXX        or         XXXX
                // This part:         XXXX                   XXXX
                if (size > bigSize)
                {
                    long blockSize = Math.min(size - bigSize, smallSize);
                    if (reallySubtract)
                    {
                        carry = additionStrategy.subtract(null, src2, carry, dst, blockSize);
                    }
                    else
                    {
                        carry = additionStrategy.add(null, src2, carry, dst, blockSize);
                    }
                }
                // big:        XXXXXXXXXXXX
                // small:          XXXX
                // This part:          XXXX
                else if (size > exponentDifference + smallSize)
                {
                    long blockSize = size - exponentDifference - smallSize;
                    if (reallySubtract)
                    {
                        carry = additionStrategy.subtract(src1, null, carry, dst, blockSize);
                    }
                    else
                    {
                        carry = additionStrategy.add(src1, null, carry, dst, blockSize);
                    }
                }
                // big:        XXXX
                // small:              XXXX
                // This part:      XXXX
                if (exponentDifference > bigSize)
                {
                    long blockSize = exponentDifference - bigSize;
                    if (reallySubtract)
                    {
                        carry = additionStrategy.subtract(null, null, carry, dst, blockSize);
                    }
                    else
                    {
                        carry = additionStrategy.add(null, null, carry, dst, blockSize);
                    }
                }
                // big:        XXXXXXXX               XXXXXXXXXXXX
                // small:          XXXXXXXX        or     XXXX
                // This part:      XXXX                   XXXX
                else if (bigSize > exponentDifference)
                {
                    long blockSize = Math.min(bigSize - exponentDifference, smallSize);
                    if (reallySubtract)
                    {
                        carry = additionStrategy.subtract(src1, src2, carry, dst, blockSize);
                    }
                    else
                    {
                        carry = additionStrategy.add(src1, src2, carry, dst, blockSize);
                    }
                }
                // big:        XXXXXXXX               XXXXXXXXXXXX           XXXX
                // small:          XXXXXXXX        or     XXXX            or         XXXX
                // This part:  XXXX                   XXXX                   XXXX
                if (exponentDifference > 0)
                {
                    long blockSize = Math.min(bigSize, exponentDifference);
                    if (reallySubtract)
                    {
                        carry = additionStrategy.subtract(src1, null, carry, dst, blockSize);
                    }
                    else
                    {
                        carry = additionStrategy.add(src1, null, carry, dst, blockSize);
                    }
                }

                // Set most significant word
                dst.setLong(carry);
            }

            long leadingZeros;

            if (reallySubtract)
            {
                // Get denormalization
                leadingZeros = getLeadingZeros(dataStorage, 0);

                assert (leadingZeros <= size);
            }
            else
            {
                // Check if carry occurred up to and including most significant word
                leadingZeros = (carry == 0 ? 1 : 0);

                if (this.exponent == MAX_EXPONENT[this.radix] && leadingZeros == 0)
                {
                    throw new OverflowException("Overflow", "overflow");
                }
            }

            dstSize -= getTrailingZeros(dataStorage, dstSize);

            dataStorage = dataStorage.subsequence(leadingZeros, dstSize - leadingZeros);
            exponent += 1 - leadingZeros;

            if (exponent < -MAX_EXPONENT[this.radix])
            {
                // Underflow
                return zero();
            }

            if (precision != Apfloat.INFINITE)
            {
                // If scale of number changes, the number of significant digits changes accordingly
                long scaleChange = (1 - leadingZeros) * BASE_DIGITS[this.radix] + getInitialDigits(dataStorage) - big.getInitialDigits();
                if (-scaleChange >= precision)
                {
                    // All significant digits were lost anyway, due to trailing garbage digits
                    return zero();
                }
                precision += scaleChange;
                precision = (precision <= 0 ? Apfloat.INFINITE : precision);    // Detect overflow
            }
        }

        dataStorage.setReadOnly();

        return new CompactApfloatImpl(sign, precision, exponent, dataStorage, this.radix);
    }

    @Override
    public ApfloatImpl addAll(ApfloatImpl... x)
        throws ApfloatRuntimeException
    {
        // Implementation class
        assert (Arrays.stream(x).allMatch(a -> a instanceof CompactApfloatImpl));
        // No zeros
        assert (this.sign != 0);
        // All numbers must have same sign
        assert (Arrays.stream(x).allMatch(a -> a.signum() == this.sign));
        assert (x.length != Integer.MAX_VALUE);

        return addAll(Stream.concat(Stream.of(this), Arrays.stream(x).map(CompactApfloatImpl.class::cast)).toArray(CompactApfloatImpl[]::new));
    }

    private static ApfloatImpl addAll(CompactApfloatImpl... x)
        throws ApfloatRuntimeException
    {
        // Sort by scale (biggest first)
        Arrays.sort(x, comparing(CompactApfloatImpl::scale).reversed());
        // Find largest number
        CompactApfloatImpl biggest = x[0];
        int sign = biggest.sign,
            radix = biggest.radix;
        long scale = biggest.scale(),
             exponent = biggest.exponent;

        // Find precision of calculation considering scale and precision of numbers
        long precision = biggest.precision();
        for (CompactApfloatImpl a : x)
        {
            long scaleDifference = Util.ifFiniteOrZero(scale - a.scale()),
                 aPrecision = Util.ifFinite(a.precision(), scaleDifference + a.precision());
            precision = Math.min(aPrecision, precision);
        }
        // Find size of calculation (in longs) considering scale and size of numbers, does not include possible carries
        long size = 0;
        for (CompactApfloatImpl a : x)
        {
            long aSize = exponent - a.exponent + a.getSize();
            size = Math.max(aSize, size);
        }

        ApfloatContext ctx = ApfloatContext.getContext();
        AdditionBuilder<Long> additionBuilder = ctx.getBuilderFactory().getAdditionBuilder(Long.TYPE);
        AdditionStrategy<Long> additionStrategy = additionBuilder.createAddition(radix);

        long dstSize = size + 2;                    // Allocate two extra elements for many carry overflows
        DataStorage dataStorageWithCarries = createDataStorage(dstSize);
        dataStorageWithCarries.setSize(dstSize);
        DataStorage dataStorage = dataStorageWithCarries.subsequence(2, size);

        // Initialize overflow carries to zero
        try (DataStorage.Iterator dst = dataStorageWithCarries.iterator(DataStorage.WRITE, 2, 0))
        {
            long blockSize = 2;
            additionStrategy.add(null, null, (long) 0, dst, blockSize);
        }

        long dstStart = 0,                                                          // Position of the destination dataStorage that has been written
             leadingZeros = 2;

        // Add numbers from biggest to smallest
        for (CompactApfloatImpl a : x)
        {
            long scaleDifference = Util.ifFiniteOrZero(scale - a.scale());
            // Omit numbers, which are insignificant
            if (scaleDifference >= precision)
            {
                // Number is insignificantly small in this calculation
                continue;
            }

            long exponentDifference = exponent - a.exponent,
                 srcSize = a.getSize();
            DataStorage.Iterator src = a.storage().iterator(DataStorage.READ, srcSize, 0);

            long carry = (long) 0;

            long srcStart = srcSize + exponentDifference;                           // Position of the source dataStorage (in same coordinates as dstStart)
            // If there is any uninitialized segment in the destination, just copy the source digits there
            if (srcStart > dstStart)
            {
                long blockSize = Math.min(srcSize, srcStart - dstStart);            // The numbers might overlap, or there might be some empty between them (which is padded with zeros in the next step)
                try (DataStorage.Iterator dst = dataStorage.iterator(DataStorage.WRITE, srcStart, srcStart - blockSize))
                {
                    carry = additionStrategy.add(null, src, carry, dst, blockSize);
                }
            }
            // Then pad with zeros until we reach the previous result (if we did not reach it yet)
            if (exponentDifference > dstStart)
            {
                long blockSize = exponentDifference - dstStart;
                try (DataStorage.Iterator dst = dataStorage.iterator(DataStorage.WRITE, exponentDifference, dstStart))
                {
                    carry = additionStrategy.add(null, null, carry, dst, blockSize);
                }
            }
            // Then add the remaining digits to the existing result (if there are any left)
            if (exponentDifference < dstStart)
            {
                long blockSize = Math.min(srcSize, dstStart - exponentDifference);  // The number to be added may start at dstStart, or somewhere after it
                try (DataStorage.Iterator dst = dataStorage.iterator(DataStorage.READ_WRITE, exponentDifference + blockSize, exponentDifference))
                {
                    carry = additionStrategy.add(dst, src, carry, dst, blockSize);
                }
            }
            // Then propagate the carry to the rest of the existing result (if any)
            if (exponentDifference > 0 && carry != (long) 0)
            {
                try (DataStorage.Iterator dst = dataStorage.iterator(DataStorage.READ_WRITE, exponentDifference, 0))
                {
                    for (long i = 0; i < exponentDifference && carry != (long) 0; i++)
                    {
                        carry = additionStrategy.add(dst, null, carry, dst, 1);
                    }
                }
            }
            // Propagate overflow carries
            if (carry != (long) 0)
            {
                leadingZeros = Math.min(leadingZeros, 1);   // At most 1 leading zero
                try (DataStorage.Iterator dst = dataStorageWithCarries.iterator(DataStorage.READ_WRITE, 2, 0))
                {
                    carry = additionStrategy.add(dst, null, carry, dst, 1);
                    if (carry != (long) 0)
                    {
                        leadingZeros = 0;
                        carry = additionStrategy.add(dst, null, carry, dst, 1);
                        assert (carry == (long) 0);
                    }
                }
            }

            // Set new position where result has been stored
            dstStart = Math.max(dstStart, srcStart);
        }

        // Check if carry overflowed to the two most significant words
        exponent += 2 - leadingZeros;
        if (exponent > MAX_EXPONENT[radix])
        {
            throw new OverflowException("Overflow", "overflow");
        }

        dstSize -= getTrailingZeros(dataStorageWithCarries, dstSize);

        dataStorageWithCarries = dataStorageWithCarries.subsequence(leadingZeros, dstSize - leadingZeros);

        if (precision != Apfloat.INFINITE)
        {
            // If scale of number changes, the number of significant digits changes accordingly
            long scaleChange = (2 - leadingZeros) * BASE_DIGITS[radix] + biggest.getInitialDigits(dataStorageWithCarries) - biggest.getInitialDigits();
            precision = Util.ifFinite(precision, precision + scaleChange);
        }

        dataStorageWithCarries.setReadOnly();

        return new CompactApfloatImpl(sign, precision, exponent, dataStorageWithCarries, radix);
    }

    @Override
    public ApfloatImpl multiply(ApfloatImpl x)
        throws ApfloatRuntimeException
    {
        if (!(x instanceof CompactApfloatImpl))
        {
            throw new ImplementationMismatchException("Wrong operand type: " + x.getClass().getName(), "type.mismatch", x.getClass().getName());
        }

        CompactApfloatImpl that = (CompactApfloatImpl) x;

        if (this.radix != that.radix)
        {
            throw new RadixMismatchException("Cannot use numbers with different radixes: " + this.radix + " and " + that.radix, "radix.mismatch", this.radix, that.radix);
        }

        int sign = this.sign * that.sign;

        if (sign == 0)
        {
            return zero();
        }

        long exponent = this.exponent + that.exponent;

        if (exponent > MAX_EXPONENT[this.radix])
        {
            throw new OverflowException("Overflow", "overflow");
        }
        else if (exponent < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            return zero();
        }

        if (this.words != null && that.words != null)
        {
            return compactMultiply(that, sign, exponent);
        }

        long precision = Math.min(this.precision, that.precision),
             basePrecision = getBasePrecision(precision, 0),            // Round up
             thisSize = getSize(),
             thatSize = that.getSize(),
             size = Math.min(Util.ifFinite(basePrecision, basePrecision + 1), thisSize + thatSize),     // Reserve one extra word for carry
             thisDataSize = Math.min(thisSize, basePrecision),
             thatDataSize = Math.min(thatSize, basePrecision);

        DataStorage thisDataStorage = storage().subsequence(0, thisDataSize),
                    thatDataStorage = (storage() == that.storage() ?
                                       thisDataStorage :                                                // Enable auto-convolution
                                       that.storage().subsequence(0, thatDataSize));

        ApfloatContext ctx = ApfloatContext.getContext();
        ConvolutionBuilder convolutionBuilder = ctx.getBuilderFactory().getConvolutionBuilder();
        ConvolutionStrategy convolutionStrategy = convolutionBuilder.createConvolution(this.radix, thisDataSize, thatDataSize, size);

        // Possibly sub-optimal: could look up trailing zeros of the subsequences
        DataStorage dataStorage = convolutionStrategy.convolute(thisDataStorage, thatDataStorage, size);

        // Check if carry occurred up to and including most significant word
        int leadingZeros = (getMostSignificantWord(dataStorage) == 0 ? 1 : 0);

        exponent -= leadingZeros;

        if (exponent < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            return zero();
        }

        size -= leadingZeros;
        dataStorage = dataStorage.subsequence(leadingZeros, size);

        size = Math.min(size, getBasePrecision(precision, getInitialDigits(dataStorage)));
        size -= getTrailingZeros(dataStorage, size);

        dataStorage = dataStorage.subsequence(0, size);

        dataStorage.setReadOnly();

        return new CompactApfloatImpl(sign, precision, exponent, dataStorage, this.radix);
    }

    @Override
    public boolean isShort()
        throws ApfloatRuntimeException
    {
        return (this.sign == 0 || getSize() == 1);
    }

    @Override
    public ApfloatImpl divideShort(ApfloatImpl x)
        throws ApfloatRuntimeException
    {
        if (!(x instanceof CompactApfloatImpl))
        {
            throw new ImplementationMismatchException("Wrong operand type: " + x.getClass().getName(), "type.mismatch", x.getClass().getName());
        }

        CompactApfloatImpl that = (CompactApfloatImpl) x;

        if (this.radix != that.radix)
        {
            throw new RadixMismatchException("Cannot use numbers with different radixes: " + this.radix + " and " + that.radix, "radix.mismatch", this.radix, that.radix);
        }

        assert (this.sign != 0);
        assert (that.sign != 0);
        assert (that.getSize() == 1);

        int sign = this.sign * that.sign;

        long exponent = this.exponent - that.exponent + 1;

        if (exponent > MAX_EXPONENT[this.radix])
        {
            throw new OverflowException("Overflow", "overflow");
        }
        else if (exponent < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            return zero();
        }

        if (this.words != null)
        {
            CompactApfloatImpl quotient = compactDivideShort(that, sign, exponent);
            if (quotient != null)
            {
                return quotient;
            }
        }

        long precision = Math.min(this.precision, that.precision),
             basePrecision = getBasePrecision(),
             thisDataSize = getSize();

        DataStorage dataStorage;

        long divisor = that.getMostSignificantWord();

        if (divisor == (long) 1)
        {
            long size = thisDataSize - getTrailingZeros(storage(), thisDataSize);

            dataStorage = storage().subsequence(0, size);
        }
        else
        {
            ApfloatContext ctx = ApfloatContext.getContext();
            AdditionBuilder<Long> additionBuilder = ctx.getBuilderFactory().getAdditionBuilder(Long.TYPE);
            AdditionStrategy<Long> additionStrategy = additionBuilder.createAddition(this.radix);

            long size;
            long carry;

            // Check for finite or infinite result sequence
            long dividend = divisor;

            // Check that the factorization of the divisor consists entirely of factors of the base
            // E.g. if base is 10=2*5 then the divisor should be 2^n*5^m
            for (int i = 0; i < RADIX_FACTORS[this.radix].length; i++)
            {
                long factor = RADIX_FACTORS[this.radix][i],
                        quotient;

                // Keep dividing by factor as long as dividend % factor == 0
                // that is remove factors of the base from the divisor
                while ((dividend - factor * (quotient = (long) (long) (dividend / factor))) == 0)
                {
                    dividend = quotient;
                }
            }

            // Check if the divisor was factored all the way to one by just dividing by factors of the base
            if (dividend != (long) 1)
            {
                // Divisor does not contain only factors of the base; infinite nonzero sequence

                if (basePrecision == Apfloat.INFINITE)
                {
                    throw new InfiniteExpansionException("Cannot perform inexact division to infinite precision", "divide.infinitePrecision");
                }

                size = basePrecision;
            }
            else
            {
                // Divisor contains only factors of the base; calculate maximum sequence length
                carry = (long) 1;
                long sequenceSize;
                for (sequenceSize = 0; carry != 0; sequenceSize++)
                {
                    carry = additionStrategy.divide(null, divisor, carry, null, 1);
                }

                size = Math.min(basePrecision, thisDataSize + sequenceSize);
            }

            // One extra word for result in case the initial word becomes zero; to avoid loss of precision
            size++;

            dataStorage = createDataStorage(size);
            dataStorage.setSize(size);

            DataStorage.Iterator src = storage().iterator(DataStorage.READ, 0, thisDataSize),
                                 dst = dataStorage.iterator(DataStorage.WRITE, 0, size);

            // Perform actual division
            carry = additionStrategy.divide(src, divisor, (long) 0, dst, thisDataSize);

            // Produce the trailing sequence of digits due to inexact division
            carry = additionStrategy.divide(null, divisor, carry, dst, size - thisDataSize);

            size -= getTrailingZeros(dataStorage, size);

            // Check if initial word of result is zero
            int leadingZeros = (getMostSignificantWord() < divisor ? 1 : 0);

            dataStorage = dataStorage.subsequence(leadingZeros, size - leadingZeros);
            exponent -= leadingZeros;

            if (exponent < -MAX_EXPONENT[this.radix])
            {
                // Underflow
                return zero();
            }

            dataStorage.setReadOnly();
        }

        return new CompactApfloatImpl(sign, precision, exponent, dataStorage, this.radix);
    }

    @Override
    public ApfloatImpl modShort(ApfloatImpl x)
        throws ApfloatRuntimeException
    {
        if (!(x instanceof CompactApfloatImpl))
        {
            throw new ImplementationMismatchException("Wrong operand type: " + x.getClass().getName(), "type.mismatch", x.getClass().getName());
        }

        CompactApfloatImpl that = (CompactApfloatImpl) x;

        if (this.radix != that.radix)
        {
            throw new RadixMismatchException("Cannot use numbers with different radixes: " + this.radix + " and " + that.radix, "radix.mismatch", this.radix, that.radix);
        }

        assert (this.sign != 0);
        assert (that.sign != 0);
        assert (this.exponent >= that.exponent);
        assert (that.getSize() == 1);

        long modulus = that.getMostSignificantWord();

        ApfloatContext ctx = ApfloatContext.getContext();
        AdditionBuilder<Long> additionBuilder = ctx.getBuilderFactory().getAdditionBuilder(Long.TYPE);
        AdditionStrategy<Long> additionStrategy = additionBuilder.createAddition(this.radix);

        // Check if we need to go through all the digits or just some of the last ones
        long dividend = modulus;

        // Check that the factorization of the modulus consists entirely of factors of the base
        // E.g. if base is 10=2*5 then the modulus should be 2^n*5^m
        for (int i = 0; i < RADIX_FACTORS[this.radix].length; i++)
        {
            long factor = RADIX_FACTORS[this.radix][i],
                    quotient;

            // Keep dividing by factor as long as dividend % factor == 0
            // that is remove factors of the base from the modulus
            while ((dividend - factor * (quotient = (long) (long) (dividend / factor))) == 0)
            {
                dividend = quotient;
            }
        }

        // Check if the modulus was factored all the way to one by just dividing by factors of the base

        long exponentDifference = this.exponent - that.exponent,
             sequenceSize;
        if (dividend != (long) 1)
        {
            // Modulus does not contain only factors of the base; need to the division to full length
            sequenceSize = exponentDifference + 1;
        }
        else
        {
            // Modulus contains only factors of the base; calculate maximum sequence length
            long carry = (long) 1;
            for (sequenceSize = 0; carry != 0; sequenceSize++)
            {
                carry = additionStrategy.divide(null, modulus, carry, null, 1);
            }
        }

        // Possible cases

        // Legend:
        // Significant digit:     X
        // Irrelevant digit:      -
        // Empty (implicit zero):  

        // this:       XXXXXXXX
        // that:                 X

        // this:       XXXXXXXXXXXXXX
        // that:                 X

        // this:       -----XXX
        // that:                 X

        // this:       -----XXXXXXXXX
        // that:                 X

        // this:       -----
        // that:                 X

        long thisDataSize = getSize();

        if (thisDataSize <= exponentDifference - sequenceSize)
        {
            // this:       -----
            // that:                 X
            return zero();
        }

        long size = Math.max(thisDataSize - exponentDifference, 1),
             start = Math.max(exponentDifference - sequenceSize + 1, 0),
             end = Math.min(thisDataSize, exponentDifference + 1);

        DataStorage dataStorage = createDataStorage(size);
        dataStorage.setSize(size);

        DataStorage.Iterator src = storage().iterator(DataStorage.READ, start, thisDataSize);

        // Perform actual division
        long carry = additionStrategy.divide(src, modulus, (long) 0, null, end - start);

        // Continue division until the remainder is smaller than the modulus
        carry = additionStrategy.divide(null, modulus, carry, null, exponentDifference - end + 1);

        try (DataStorage.Iterator dst = dataStorage.iterator(DataStorage.WRITE, 0, size))
        {
            // Set the carry (most significant word of remainder)
            dst.setLong(carry);
            dst.next();

            // Copy remaining digits, if any, from this to that
            additionStrategy.add(src, null, (long) 0, dst, size - 1);
        }

        long exponent = that.exponent;

        dataStorage.setReadOnly();

        long leadingZeros = getLeadingZeros(dataStorage, 0);
        if (leadingZeros == size)
        {
            // Remainder is zero
            return zero();
        }
        dataStorage = dataStorage.subsequence(leadingZeros, size - leadingZeros);
        exponent -= leadingZeros;

        if (exponent < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            return zero();
        }

        long scale = (exponent - 1) * BASE_DIGITS[this.radix] + getInitialDigits(dataStorage),
             precision = Math.min(Util.ifFinite(precision(), precision() - scale() + scale), Util.ifFinite(that.precision(), that.precision() - that.scale() + scale));

        return new CompactApfloatImpl(this.sign, precision, exponent, dataStorage, this.radix);
    }

    @Override
    public ApfloatImpl absFloor()
        throws ApfloatRuntimeException
    {
        if (this.sign == 0 ||
            this.exponent >= dataSize())        // Is integer already, with no extra hidden trailing digits
        {
            return precision(Apfloat.INFINITE);
        }
        else if (this.exponent <= 0)                            // Is less than one in absolute value
        {
            return zero();
        }

        long size = this.exponent;                              // Size of integer part, now that dataSize() > this.exponent
        if (this.words != null)
        {
            return new CompactApfloatImpl(this.sign, Apfloat.INFINITE, this.exponent, trim(this.words, 0, (int) size), this.radix);
        }

        size -= getTrailingZeros(storage(), size);

        DataStorage dataStorage = storage().subsequence(0, size);

        ApfloatImpl apfloatImpl = new CompactApfloatImpl(this.sign, Apfloat.INFINITE, this.exponent, dataStorage, this.radix);

        return apfloatImpl;
    }

    @Override
    public ApfloatImpl absCeil()
        throws ApfloatRuntimeException
    {
        if (this.sign == 0)
        {
            return this;
        }

        long exponent;
        DataStorage dataStorage;

        if (this.exponent <= 0)
        {
            // Number is < 1 but > 0; result is one
            int size = 1;
            dataStorage = createDataStorage(size);
            dataStorage.setSize(size);
            try (ArrayAccess arrayAccess = dataStorage.getArray(DataStorage.WRITE, 0, size))
            {
                arrayAccess.getLongData()[arrayAccess.getOffset()] = (long) 1;
            }

            exponent = 1;
        }
        else if (getSize() <= this.exponent ||          // Check if the fractional part is nonzero
                 findMismatch(getZeroPaddedIterator(this.exponent, getSize()), ZERO_ITERATOR, getSize() - this.exponent) < 0)
        {
            // Fractional part is zero; the result is the number itself (to infinite precision)
            long size = Math.min(dataSize(), this.exponent);
            size -= getTrailingZeros(storage(), size);
            dataStorage = storage().subsequence(0, size);        // Ensure truncation

            exponent = this.exponent;
        }
        else
        {
            // Fractional part is nonzero; round up

            ApfloatContext ctx = ApfloatContext.getContext();
            AdditionBuilder<Long> additionBuilder = ctx.getBuilderFactory().getAdditionBuilder(Long.TYPE);
            AdditionStrategy<Long> additionStrategy = additionBuilder.createAddition(this.radix);

            long size = this.exponent;                  // Size of integer part
            dataStorage = createDataStorage(size + 1);     // Reserve room for carry overflow
            dataStorage.setSize(size + 1);
            long carry;
            try (DataStorage.Iterator src = storage().iterator(DataStorage.READ, size, 0);
                DataStorage.Iterator dst = dataStorage.iterator(DataStorage.WRITE, size + 1, 0))
            {
                carry = additionStrategy.add(src, null, (long) 1, dst, size);     // Add carry
                dst.setLong(carry);                  // Set leading long as overflow carry
            }
            int carrySize = (int) carry;                // For adjusting size, if carry did overflow or not
            size -= getTrailingZeros(dataStorage, size + 1);
            dataStorage = dataStorage.subsequence(1 - carrySize, size + carrySize);

            exponent = this.exponent + carrySize;
        }

        dataStorage.setReadOnly();

        ApfloatImpl apfloatImpl = new CompactApfloatImpl(this.sign, Apfloat.INFINITE, exponent, dataStorage, this.radix);

        return apfloatImpl;
    }

    @Override
    public ApfloatImpl frac()
        throws ApfloatRuntimeException
    {
        if (this.sign == 0 ||
            this.exponent <= 0)                                 // Is less than one in absolute value already
        {
            return this;
        }
        if (this.exponent >= getSize())                         // Is an integer, fractional part is zero
        {
            return zero();
        }

        if (this.words != null)
        {
            return compactFrac();
        }

        long size = dataSize() - this.exponent; // Size of fractional part, now that getSize() > this.exponent
        long leadingZeros = getLeadingZeros(storage(), this.exponent);
        if (this.exponent + leadingZeros >= getSize())
        {
            // All significant digits were lost, only trailing garbage digits
            return zero();
        }

        DataStorage dataStorage = storage().subsequence(this.exponent + leadingZeros, size - leadingZeros);

        long precision;
        if (this.precision != Apfloat.INFINITE)
        {
            // Precision is reduced as the integer part is omitted, plus any leading zeros
            precision = this.precision - getInitialDigits() - (this.exponent + leadingZeros) * BASE_DIGITS[this.radix] + getInitialDigits(dataStorage);
            if (precision <= 0)
            {
                // All significant digits were lost anyway, only trailing garbage digits
                return zero();
            }
        }
        else
        {
            precision = Apfloat.INFINITE;
        }

        long exponent = -leadingZeros;

        ApfloatImpl apfloatImpl = new CompactApfloatImpl(this.sign, precision, exponent, dataStorage, this.radix);

        return apfloatImpl;
    }

    private ApfloatImpl zero()
    {
        return new CompactApfloatImpl(0, Apfloat.INFINITE, 0, (long[]) null, this.radix);
    }

    @Override
    public int radix()
    {
        return this.radix;
    }

    @Override
    public long precision()
    {
        return this.precision;
    }

    @Override
    public long size()
        throws ApfloatRuntimeException
    {
        assert (this.sign != 0);

        if (this.size == 0)
        {
            // Writes and reads of volatile long values are always atomic so multiple threads can read and write this at the same time
            this.size = getInitialDigits() + (getSize() - 1) * BASE_DIGITS[this.radix] - getLeastZeros();
        }

        return this.size;
    }

    // Get number of trailing zeros
    private long getLeastZeros()
        throws ApfloatRuntimeException
    {
        if (this.leastZeros == 0)
        {
            // Cache the value
            // NOTE: This is not synchronized; it's OK if multiple threads set this at the same time
            // Writes and reads of volatile long values are always atomic so multiple threads can read and write this at the same time
            long index = getSize() - 1;
            long word = getWord(index);
            word = getLeastSignificantWord(index, word);

            long leastZeros = 0;
            if (word == 0)
            {
                // Usually the last word is nonzero but in case precision was later changed, it might be zero
                long trailingZeros = getTrailingZeros(storage(), index) + 1;
                index -= trailingZeros;
                word = getWord(index);
                word = getLeastSignificantWord(index, word);

                leastZeros += trailingZeros * BASE_DIGITS[this.radix];
            }

            assert (word != 0);

            while (word % this.radix == 0)
            {
                leastZeros++;
                word /= this.radix;
            }
            this.leastZeros = leastZeros + 1;
        }

        return this.leastZeros - 1;
    }

    @Override
    public ApfloatImpl precision(long precision)
    {
        if (this.sign == 0 || precision == this.precision)
        {
            return this;
        }
        else
        {
            return new CompactApfloatImpl(this.sign, precision, this);
        }
    }

    @Override
    public long scale()
        throws ApfloatRuntimeException
    {
        assert (this.sign != 0);

        return (this.exponent - 1) * BASE_DIGITS[this.radix] + getInitialDigits();
    }

    @Override
    public int signum()
    {
        return this.sign;
    }

    @Override
    public ApfloatImpl negate()
        throws ApfloatRuntimeException
    {
        return new CompactApfloatImpl(-this.sign, this.precision, this);
    }

    @Override
    public double doubleValue()
    {
        if (this.sign == 0)
        {
            return 0.0;
        }

        double value = 0.0,
               factor = 1.0,
               doubleBase = (double) BASE[this.radix];

        int size = (int) Math.min(MAX_DOUBLE_SIZE, getSize());

        for (int i = 0; i < size; i++)
        {
            value += (double) getWord(i) * factor;
            factor /= doubleBase;
        }

        // If the end result fits in a double, any intermediate calculation must not overflow or underflow
        // Note that 1 <= value < BASE
        if (this.exponent > 0)
        {
            return this.sign * value * Math.pow((double) BASE[this.radix], (double) (this.exponent - 1));
        }
        else
        {
            return this.sign * value * Math.pow((double) BASE[this.radix], (double) this.exponent) / BASE[this.radix];
        }
    }

    @Override
    public long longValue()
    {
        if (this.sign == 0 || this.exponent <= 0)
        {
            return 0;
        }
        else if (this.exponent > MAX_LONG_SIZE)
        {
            // Overflow for sure
            return (this.sign > 0 ? Long.MAX_VALUE : Long.MIN_VALUE);
        }

        long value = 0,
             longBase = (long) BASE[this.radix],
             maxPrevious = Long.MIN_VALUE / longBase;

        // Number of words in integer part of the number
        int size = (int) Math.min(this.exponent, getSize());

        for (int i = 0; i < (int) this.exponent; i++)
        {
            if (value < maxPrevious)
            {
                // Overflow
                value = 0;
                break;
            }
            value *= longBase;
            if (i < size)
            {
                value -= getWord(i);            // Calculate value negated to handle 0x8000000000000000
            }
        }

        if (value == Long.MIN_VALUE || value >= 0)
        {
            // Overflow
            return (this.sign > 0 ? Long.MAX_VALUE : Long.MIN_VALUE);
        }
        else
        {
            return -this.sign * value;
        }
    }

    @Override
    public boolean isOne()
        throws ApfloatRuntimeException
    {
        if (this.isOne == UNDEFINED)
        {
            // Cache the value
            // NOTE: This is not synchronized; it's OK if multiple threads set this at the same time
            this.isOne = (this.sign == 1 && this.exponent == 1 && getSize() == 1 && getMostSignificantWord() == (long) 1 ? 1 : 0);
        }

        return (this.isOne == 1);
    }

    @Override
    public long equalDigits(ApfloatImpl x)
        throws ApfloatRuntimeException
    {
        if (!(x instanceof CompactApfloatImpl))
        {
            throw new ImplementationMismatchException("Wrong operand type: " + x.getClass().getName(), "type.mismatch", x.getClass().getName());
        }

        CompactApfloatImpl that = (CompactApfloatImpl) x;

        if (this.sign == 0 && that.sign == 0)           // Both are zero
        {
            return Apfloat.INFINITE;
        }
        else if (this.sign != that.sign)                // No match
        {
            return 0;
        }
        else if (this.radix != that.radix)
        {
            throw new RadixMismatchException("Cannot use numbers with different radixes: " + this.radix + " and " + that.radix, "radix.mismatch", this.radix, that.radix);
        }

        long thisScale = scale(),
             thatScale = that.scale(),
             minScale = Math.min(thisScale, thatScale),
             maxScale = Math.max(thisScale, thatScale);

        if (maxScale - 1 > minScale)                    // No match
        {
            return 0;
        }

        // Need to compare mantissas
        long thisSize = getSize(),
             thatSize = that.getSize(),
             size = Math.max(thisSize, thatSize),
             result = Math.min(this.precision, that.precision);             // If mantissas are identical
        try (DataStorage.Iterator thisIterator = getZeroPaddedIterator(0, thisSize);
             DataStorage.Iterator thatIterator = that.getZeroPaddedIterator(0, thatSize))
        {
            long index;
            int lastMatchingDigits = -1;                                    // Will be used for deferred comparison hanging in last word, e.g. this = 1.000000000, that = 0.999999999
            long carry,
                    base = BASE[this.radix];

            if (this.exponent > that.exponent)
            {
                // Possible case this = 1.0000000, that = 0.9999999
                long value = thisIterator.getLong();                  // Check first word

                if (value != (long) 1)
                {
                    // No match
                    return 0;
                }

                carry = base;
                thisIterator.next();
            }
            else if (this.exponent < that.exponent)
            {
                // Possible case this = 0.9999999, that = 1.0000000
                long value = thatIterator.getLong();                  // Check first word

                if (value != (long) 1)
                {
                    // No match
                    return 0;
                }

                carry = -base;
                thatIterator.next();
            }
            else
            {
                // Trivial case, e.g. this = 111234, that = 111567
                carry = 0;
            }

            // Calculate this - that, stopping at first difference
            for (index = 0; index < size; index++)
            {
                long value = thisIterator.getLong() - thatIterator.getLong() + carry;

                if (value == 0)
                {
                    // Trivial case; words are equal
                    carry = 0;
                }
                else if (Math.abs(value) > (long) 1)
                {
                    // Mismatch found
                    if (Math.abs(value) >= base)
                    {
                        // Deferred comparison, e.g. this = 1.0000000002, that = 0.9999999991
                        lastMatchingDigits = -1;
                    }
                    else
                    {
                        // Any trivial cases and e.g. this = 1.0000000001, that = 0.9999999992
                        lastMatchingDigits = BASE_DIGITS[this.radix] - getDigits(Math.abs(value));
                    }

                    break;
                }
                else if (value == (long) 1)
                {
                    // Case this = 1.0000000..., that = 0.9999999...
                    carry = base;
                }
                else if (value == (long) -1)
                {
                    // Case this = 0.9999999..., that = 1.0000000...
                    carry = -base;
                }

                thisIterator.next();
                thatIterator.next();
            }

            if (index < size || carry != 0)                 // Mismatch found
            {
                long initialMatchingDigits = (this.exponent == that.exponent ?
                                              Math.min(getInitialDigits(), that.getInitialDigits()) :       // Normal case, e.g. this = 10, that = 5
                                              BASE_DIGITS[this.radix]);                                     // Special case, e.g. this = 1.0, that = 0.9

                // Note that this works even if index == 0
                long middleMatchingDigits = (index - 1) * BASE_DIGITS[this.radix];                          // This is correct even if exponents are different

                // Limit by available precision
                result = Math.min(result, initialMatchingDigits + middleMatchingDigits + lastMatchingDigits);

                // Handle some cases e.g. 0.15 vs. 0.04
                result = Math.max(result, 0);
            }
        }

        return result;
    }

    @Override
    public int compareTo(ApfloatImpl x)
        throws ApfloatRuntimeException
    {
        if (!(x instanceof CompactApfloatImpl))
        {
            throw new ImplementationMismatchException("Wrong operand type: " + x.getClass().getName(), "type.mismatch", x.getClass().getName());
        }

        CompactApfloatImpl that = (CompactApfloatImpl) x;

        if (this.sign == 0 && that.sign == 0)
        {
            return 0;
        }
        else if (this.sign < that.sign)                 // Now we know that not both are zero
        {
            return -1;
        }
        else if (this.sign > that.sign)
        {
            return 1;
        }
        else if (this.radix != that.radix)
        {
            throw new RadixMismatchException("Cannot use numbers with different radixes: " + this.radix + " and " + that.radix, "radix.mismatch", this.radix, that.radix);
        }
        else if (scale() < that.scale())                // Now we know that both have same sign (which is not zero)
        {
            return -this.sign;
        }
        else if (scale() > that.scale())
        {
            return this.sign;
        }

        // Need to compare mantissas
        return this.sign * compareMantissaTo(that);
    }

    // Returns an iterator for this number's data storage from start to end,
    // least significant word is correctly truncated with getLeastSignificantWord(),
    // after that the iterator returns zeros only
    private DataStorage.Iterator getZeroPaddedIterator(long start, long end)
        throws ApfloatRuntimeException
    {
        if (this.words != null)
        {
            return new DataStorage.Iterator()
            {
                @Override
                public long getLong()
                {
                    return (this.index < end ? getTruncatedWord((int) this.index, end) : 0);
                }

                @Override
                public void next()
                {
                    this.index++;
                }

                private static final long serialVersionUID = 1L;

                private long index = start;
            };
        }

        DataStorage.Iterator iterator = storage().iterator(DataStorage.READ, start, end);

        return new DataStorage.Iterator()
        {
            @Override
            public long getLong()
                throws ApfloatRuntimeException
            {
                long value;

                if (this.index < end)
                {
                    value = iterator.getLong();
                    if (this.index == end - 1)
                    {
                        value = getLeastSignificantWord(this.index, value);
                    }
                }
                else
                {
                    value = 0;
                }

                return value;
            }

            @Override
            public void next()
                throws ApfloatRuntimeException
            {
                if (this.index < end)
                {
                    iterator.next();
                    this.index++;
                }
            }

            @Override
            public void close()
                throws ApfloatRuntimeException
            {
                iterator.close();
            }

            private static final long serialVersionUID = 1L;

            private long index = start;
        };
    }

    // Compare absolute values of mantissas
    private int compareMantissaTo(CompactApfloatImpl that)
        throws ApfloatRuntimeException
    {
        int result = 0;

        long thisSize = getSize(),
             thatSize = that.getSize(),
             size = Math.max(thisSize, thatSize);

        if (this.words != null && that.words != null)
        {
            for (int i = 0; i < (int) size; i++)
            {
                long thisWord = (i < thisSize ? getTruncatedWord(i, thisSize) : 0),
                     thatWord = (i < thatSize ? that.getTruncatedWord(i, thatSize) : 0);
                if (thisWord != thatWord)
                {
                    return (thisWord < thatWord ? -1 : 1);
                }
            }
            return 0;
        }
        try (DataStorage.Iterator thisIterator = getZeroPaddedIterator(0, thisSize);
             DataStorage.Iterator thatIterator = that.getZeroPaddedIterator(0, thatSize))
        {
            long index = findMismatch(thisIterator, thatIterator, size);

            if (index >= 0)                 // Mismatch found
            {
                long thisValue = thisIterator.getLong(),
                        thatValue = thatIterator.getLong();

                if (thisValue < thatValue)
                {
                    result = -1;
                }
                else if (thisValue > thatValue)
                {
                    result = 1;
                }
            }
        }

        return result;
    }

    // Returns index of first mismatching long, or -1 if mantissas are equal
    // Iterators are left to point to the mismatching words
    private long findMismatch(DataStorage.Iterator thisIterator, DataStorage.Iterator thatIterator, long size)
        throws ApfloatRuntimeException
    {
        for (long index = 0; index < size; index++)
        {
            long thisValue = thisIterator.getLong(),
                    thatValue = thatIterator.getLong();

            if (thisValue != thatValue)
            {
                return index;
            }

            thisIterator.next();
            thatIterator.next();
        }

        // All searched words matched exactly
        return -1;
    }

    // Truncate insignificant digits from the last long of the number
    private long getLeastSignificantWord(long index, long word)
        throws ApfloatRuntimeException
    {
        if (this.precision == Apfloat.INFINITE)
        {
            return word;
        }

        // Total digits including the specified index
        long digits = getInitialDigits() + index * BASE_DIGITS[this.radix];

        if (this.precision >= digits)
        {
            return word;
        }

        // Assert that the second array access will not be out of bounds
        long divisor = MINIMUM_FOR_DIGITS[this.radix][(int) (digits - this.precision)];

        return (long) (long) (word / divisor) * divisor;
    }

    /**
     * Compares this object to the specified object.
     *
     * @param obj The object to compare with.
     *
     * @return <code>true</code> if the objects are equal; <code>false</code> otherwise.
     */

    @Override
    public boolean equals(Object obj)
    {
        if (!(obj instanceof ApfloatImpl))
        {
            return false;
        }

        ApfloatImpl thatImpl = (ApfloatImpl) obj;

        // Special comparisons against Apfloat.ZERO and Apfloat.ONE work regardless of radix or implementation class
        if (signum() == 0 && thatImpl.signum() == 0)
        {
            return true;
        }
        else if (isOne() && thatImpl.isOne())
        {
            return true;
        }

        if (!(obj instanceof CompactApfloatImpl))
        {
            return false;
        }

        CompactApfloatImpl that = (CompactApfloatImpl) obj;

        if (this.radix != that.radix)
        {
            // Limitation: cannot compare values with different radixes
            return false;
        }
        else if (this.sign != that.sign ||
                 this.exponent != that.exponent)
        {
            return false;
        }
        else
        {
            // Need to compare mantissas
            return compareMantissaTo(that) == 0;
        }
    }

    @Override
    public int hashCode()
    {
        if (this.hashCode == 0)
        {
            // Cache the value
            // NOTE: This is not synchronized; it's OK if multiple threads set this at the same time
            int hashCode = 1 + this.sign + (int) this.exponent + (int) (this.exponent >>> 32);

            if (storage() != null)
            {
                long size = getSize();

                // Scan through log(size) scattered words in the mantissa
                for (long i = 0; i < size; i = i + i + 1)
                {
                    long word = getWord(i);

                    if (i == size - 1)
                    {
                        word = getLeastSignificantWord(i, word);
                    }

                    long element = (long) word;
                    hashCode += (int) element + (int) (element >>> 32);
                }
            }

            this.hashCode = hashCode;
        }

        return this.hashCode;
    }

    @Override
    public String toString(boolean pretty)
        throws ApfloatRuntimeException
    {
        if (this.sign == 0)
        {
            return "0";
        }

        long size = getSize() * BASE_DIGITS[this.radix],    // This is a rounded up value
             length;
        if (pretty)
        {
             long scale = scale();
             if (scale <= 0)
             {
                 length = 2 - scale + size;         // Format is 0.xxxx or 0.0000xxx
             }
             else if (size > scale)
             {
                 length = 1 + size;                 // Format is x.xxx
             }
             else
             {
                 length = scale;                    // Format is xxxx or xxxx0000
             }
             length += (this.sign < 0 ? 1 : 0);     // Room for minus sign
        }
        else
        {
            length = size + 24;     // Sign, "0.", "e", exponent sign and 19 digits of exponent
        }

        if (length > Integer.MAX_VALUE || length < 0)           // Detect overflow
        {
            throw new ApfloatInternalException("Number is too large to fit in a String", "stringSizeExceeded");
        }

        StringWriter writer = new StringWriter((int) length);

        try
        {
            writeTo(writer, pretty);
        }
        catch (IOException ioe)
        {
            throw new ApfloatInternalException("Unexpected I/O error writing to StringWriter", ioe, "string.error");
        }

        String value = writer.toString();

        assert (value.length() <= length);      // Postcondition to ensure performance

        return value;
    }

    private static void add(List<Supplier<Reader>> readers, String text)
    {
        readers.add(() -> new StringReader(text));
    }

    private static void addZeros(List<Supplier<Reader>> readers, long count)
    {
        addZeros(readers, () -> count);
    }

    private static void addZeros(List<Supplier<Reader>> readers, Supplier<Long> count)
    {
        readers.add(() -> new Reader()
        {
            @Override
            public int read()
            {
                if (remaining <= 0)
                {
                    return -1;
                }

                remaining--;
                return '0';
            }

            @Override
            public int read(char[] buffer, int offset, int length)
            {
                if (remaining <= 0)
                {
                    return -1;
                }

                int n = (int) Math.min(length, remaining);
                for (int i = 0; i < n; i++)
                {
                    buffer[offset + i] = '0';
                }
                remaining -= n;
                return n;
            }

            @Override
            public void close()
            {
            }

            private long remaining = count.get();
        });
    }

    private Iterator<CharSequence> mantissaIterator(long integerDigits, AtomicLong digitsWritten)
    {
        return new Iterator<CharSequence>()
        {
            @Override
            public boolean hasNext()
            {
                return size > 0;
            }

            @Override
            public CharSequence next()
            {
                if (size == 0)
                {
                    throw new NoSuchElementException();
                }

                StringBuilder out = new StringBuilder();

                int start = (leftPadZeros ? 0 : BASE_DIGITS[radix] - getInitialDigits()),
                    digits = (int) Math.min(digitsToWrite, BASE_DIGITS[radix] - start);

                formatWord(buffer, iterator.getLong());

                for (int i = 0; i < digits; i++)
                {
                    char c = buffer[start + i];
                    if (c == '0')
                    {
                        trailingZeros++;
                        digitsToWrite--;
                    }
                    else
                    {
                        while (trailingZeros > 0)
                        {
                            if (digitsWritten.get() == integerDigits)
                            {
                                out.append('.');
                            }
                            out.append('0');
                            digitsWritten.incrementAndGet();
                            trailingZeros--;
                        }
                        if (digitsWritten.get() == integerDigits)
                        {
                            out.append('.');
                        }
                        out.append(c);
                        digitsWritten.incrementAndGet();
                        digitsToWrite--;
                    }
                }
                leftPadZeros = true;                        // Always pad with zeros after first word

                iterator.next();
                size--;

                return out;
            }

            private boolean leftPadZeros = false;           // If the written base unit should be left-padded with zeros
            private long size = getSize(),
                         digitsToWrite = Math.min(precision, getInitialDigits() + (size - 1) * BASE_DIGITS[radix]),
                         trailingZeros = 0;
            private DataStorage.Iterator iterator = getWordIterator();
            private char[] buffer = new char[BASE_DIGITS[radix]];
        };
    }

    @Override
    public Reader toReader(boolean pretty)
        throws ApfloatRuntimeException
    {
        if (this.sign == 0)
        {
            return new StringReader("0");
        }

        List<Supplier<Reader>> readers = new ArrayList<>();

        if (this.sign < 0)
        {
            add(readers, "-");
        }

        long integerDigits,                 // Number of digits to write before the decimal point
             exponent;                      // Exponent to print

        if (pretty)
        {
            if (this.exponent <= 0)
            {
                add(readers, "0.");         // Output is 0.xxxx
                addZeros(readers, -scale());// Print leading zeros after decimal point before first nonzero digit
                integerDigits = -1;         // Decimal point is already written
            }
            else
            {
                integerDigits = scale();    // Decimal point location
            }
            exponent = 0;                   // Do not print exponent
        }
        else
        {
            integerDigits = 1;              // Always write as x.xxxey
            exponent = scale() - 1;         // Print exponent
        }

        AtomicLong digitsWritten = new AtomicLong();
        Iterator<CharSequence> mantissaIterator = mantissaIterator(integerDigits, digitsWritten);
        Reader mantissaReader = new Reader()
        {
            @Override
            public int read()
            {
                if (remaining == 0)
                {
                    produce();
                }
                if (remaining == 0)
                {
                    return -1;
                }

                int c = out.charAt(position);
                position++;
                remaining--;
                return c;
            }

            @Override
            public int read(char[] buffer, int offset, int length)
            {
                if (remaining == 0)
                {
                    produce();
                }
                if (remaining == 0)
                {
                    return -1;
                }

                int n = (int) Math.min(length, remaining);
                for (int i = 0; i < n; i++)
                {
                    buffer[offset + i] = out.charAt(position + i);
                }
                position += n;
                remaining -= n;
                return n;
            }

            @Override
            public void close()
            {
            }

            private void produce()
            {
                assert (remaining == 0);

                while (remaining == 0 && mantissaIterator.hasNext())
                {
                    out = mantissaIterator.next();
                    remaining = out.length();
                }
                if (remaining == 0)
                {
                    out = null;
                }

                position = 0;
            }

            private CharSequence out;
            private int position = 0,
                        remaining = 0;
        };
        readers.add(() -> mantissaReader);

        if (!pretty && exponent != 0)
        {
            add(readers, "e" + exponent);
        }

        addZeros(readers, () -> integerDigits - digitsWritten.get());   // If format is xxxx0000

        return new LazyConcatReader(readers);
    }

    private static void writeZeros(Writer out, long count)
        throws IOException
    {
        for (long i = 0; i < count; i++)
        {
            out.write('0');
        }
    }

    @Override
    public void writeTo(Writer out, boolean pretty)
        throws IOException, ApfloatRuntimeException
    {
        if (this.sign == 0)
        {
            out.write('0');
            return;
        }

        if (this.sign < 0)
        {
            out.write('-');
        }

        long integerDigits,                 // Number of digits to write before the decimal point
             exponent;                      // Exponent to print

        if (pretty)
        {
            if (this.exponent <= 0)
            {
                out.write("0.");            // Output is 0.xxxx
                writeZeros(out, -scale());  // Print leading zeros after decimal point before first nonzero digit
                integerDigits = -1;         // Decimal point is already written
            }
            else
            {
                integerDigits = scale();    // Decimal point location
            }
            exponent = 0;                   // Do not print exponent
        }
        else
        {
            integerDigits = 1;              // Always write as x.xxxey
            exponent = scale() - 1;         // Print exponent
        }

        AtomicLong digitsWritten = new AtomicLong();
        Iterator<CharSequence> mantissaIterator = mantissaIterator(integerDigits, digitsWritten);
        while (mantissaIterator.hasNext())
        {
            out.write(mantissaIterator.next().toString());
        }

        if (!pretty && exponent != 0)
        {
            out.write("e" + exponent);
        }

        writeZeros(out, integerDigits - digitsWritten.get());   // If format is xxxx0000
    }

    private void formatWord(char[] buffer, long word)
    {
        int position = BASE_DIGITS[this.radix];
        while (position > 0 && word > 0)
        {
            long newWord = (long) (long) (word / this.radix);
            int digit = (int) (word -  newWord * this.radix);
            word = newWord;
            position--;
            buffer[position] = Character.forDigit(digit, this.radix);
        }

        // Left pad zeros
        while (position > 0)
        {
            position--;
            buffer[position] = '0';
        }
    }

    // Effective size, in longs
    private long getSize()
        throws ApfloatRuntimeException
    {
        assert (this.sign != 0);

        return Math.min(getBasePrecision(),
                        dataSize());
    }

    private static int checkRadix(int radix)
        throws NumberFormatException
    {
        if (radix < Character.MIN_RADIX || radix > Character.MAX_RADIX)
        {
            throw new NumberFormatException("Invalid radix " + radix + "; radix must be between " + Character.MIN_RADIX + " and " + Character.MAX_RADIX);
        }

        return radix;
    }

    // Get the most significant word of this number
    private long getMostSignificantWord()
        throws ApfloatRuntimeException
    {
        return (this.words != null ? this.words[0] : getMostSignificantWord(this.dataStorage));
    }

    // Get the most significant word of the specified data storage
    private static long getMostSignificantWord(DataStorage dataStorage)
        throws ApfloatRuntimeException
    {
        long msw;

        try (ArrayAccess arrayAccess = dataStorage.getArray(DataStorage.READ, 0, 1))
        {
            msw = arrayAccess.getLongData()[arrayAccess.getOffset()];
        }

        return msw;
    }

    // Get number of digits in the most significant word
    private int getInitialDigits()
        throws ApfloatRuntimeException
    {
        if (this.initialDigits == UNDEFINED)
        {
            // Cache the value
            // NOTE: This is not synchronized; it's OK if multiple threads set this at the same time
            this.initialDigits = getDigits(getMostSignificantWord());
        }

        return this.initialDigits;
    }

    // Get number of digits in the most significant word of specified data
    private int getInitialDigits(DataStorage dataStorage)
        throws ApfloatRuntimeException
    {
        return getDigits(getMostSignificantWord(dataStorage));
    }

    // Gets the number of digits in the specified long and this number's radix
    private int getDigits(long x)
    {
        assert (x > 0);

        long[] minimums = MINIMUM_FOR_DIGITS[this.radix];
        if (this.radix == 10)
        {
            // 1233/4096 is about Log(2)/Log(10)
            int digits = ((Long.SIZE - Long.numberOfLeadingZeros(x)) * 1233) >>> 12;
            return (digits < minimums.length && x >= minimums[digits] ? digits + 1 : digits);
        }

        int i = minimums.length;

        while (x < minimums[--i])
        {
        }

        return i + 1;
    }

    // Gets the precision in longs
    private long getBasePrecision()
        throws ApfloatRuntimeException
    {
        return getBasePrecision(this.precision, getInitialDigits());
    }

    // Gets the precision in longs, based on specified precision (in digits),
    // number of digits in most significant word and this number's radix
    private long getBasePrecision(long precision, int mswDigits)
    {
        if (precision == Apfloat.INFINITE)
        {
            return Apfloat.INFINITE;
        }
        else
        {
            return Long.divideUnsigned(precision + BASE_DIGITS[this.radix] - mswDigits - 1, BASE_DIGITS[this.radix]) + 1;
        }
    }

    private long getWord(long index)
    {
        if (this.words != null)
        {
            return this.words[(int) index];
        }

        long word;

        try (ArrayAccess arrayAccess = storage().getArray(DataStorage.READ, index, 1))
        {
            word = arrayAccess.getLongData()[arrayAccess.getOffset()];
        }

        return word;
    }

    private void readObject(ObjectInputStream in)
        throws IOException, ClassNotFoundException
    {
        this.isOne = UNDEFINED;
        in.defaultReadObject();
    }

    // Gets a new data storage for specified size
    private static DataStorage createDataStorage(long size)
        throws ApfloatRuntimeException
    {
        ApfloatContext ctx = ApfloatContext.getContext();
        DataStorageBuilder dataStorageBuilder = ctx.getBuilderFactory().getDataStorageBuilder();
        return dataStorageBuilder.createDataStorage(size * Long.BYTES);
    }

    // Gets I/O block size in longs
    private static int getBlockSize()
    {
        ApfloatContext ctx = ApfloatContext.getContext();
        return ctx.getBlockSize() / Long.BYTES;
    }

    // ---- The operations on numbers whose mantissa is an array

    /** The word at an index below the size, where the last word is cut to the precision. */
    private long getTruncatedWord(int index, long size)
    {
        long word = this.words[index];
        return (index == size - 1 ? getLeastSignificantWord(index, word) : word);
    }

    /** The words of the mantissa from the most significant one. */
    private DataStorage.Iterator getWordIterator()
    {
        if (this.words == null)
        {
            return this.dataStorage.iterator(DataStorage.READ, 0, getSize());
        }
        return new DataStorage.Iterator()
        {
            @Override
            public long getLong()
            {
                return CompactApfloatImpl.this.words[this.index];
            }

            @Override
            public void next()
            {
                this.index++;
            }

            private static final long serialVersionUID = 1L;

            private int index = 0;
        };
    }

    /** The words from <code>start</code> to <code>end</code> without the zeros at the end. */
    private static long[] trim(long[] data, int start, int end)
    {
        while (end > start && data[end - 1] == 0)
        {
            end--;
        }
        return (start == 0 && end == data.length ? data : Arrays.copyOfRange(data, start, end));
    }

    private static CompactApfloatImpl create(int sign, long precision, long exponent, long[] data, int start, int end, int radix)
    {
        long[] words = trim(data, start, end);
        if (words.length <= MAX_COMPACT_SIZE)
        {
            return new CompactApfloatImpl(sign, precision, exponent, words, radix);
        }
        DataStorage dataStorage = createDataStorage(words.length);
        dataStorage.setSize(words.length);
        try (ArrayAccess arrayAccess = dataStorage.getArray(DataStorage.WRITE, 0, words.length))
        {
            System.arraycopy(words, 0, arrayAccess.getData(), arrayAccess.getOffset(), words.length);
        }
        dataStorage.setReadOnly();
        return new CompactApfloatImpl(sign, precision, exponent, dataStorage, radix);
    }

    /** The sum or the difference, or <code>null</code> if it must be calculated in the other representation. */
    private CompactApfloatImpl compactAddOrSubtract(CompactApfloatImpl that, boolean subtract)
    {
        ApfloatContext.checkInterrupted();

        int realThatSign = (subtract ? -that.sign : that.sign);
        boolean reallySubtract = (this.sign != realThatSign);
        long thisScale = scale(),
             thatScale = that.scale();
        int comparison;
        if (this == that && reallySubtract)
        {
            comparison = 0;
        }
        else if (thisScale != thatScale)
        {
            comparison = (thisScale > thatScale ? 1 : -1);
        }
        else
        {
            comparison = (reallySubtract ? compareMantissaTo(that) : 1);
        }
        if (comparison == 0)
        {
            // x - x = 0
            return (CompactApfloatImpl) zero();
        }

        CompactApfloatImpl big = (comparison > 0 ? this : that),
                           small = (comparison > 0 ? that : this);
        int sign = (comparison > 0 ? this.sign : realThatSign);
        long scaleDifference = big.scale() - small.scale(),
             exponentDifference = big.exponent - small.exponent;
        if (scaleDifference < 0 || exponentDifference > MAX_COMPACT_SIZE)
        {
            return null;
        }
        long precision = Math.min(big.precision, Util.ifFinite(small.precision, scaleDifference + small.precision)),   // Detects overflow also
             basePrecision = Math.min(MAX_EXPONENT[this.radix], getBasePrecision(precision, big.getInitialDigits()));
        int shift = (int) exponentDifference,
            size = (int) Math.min(basePrecision, Math.max(big.getSize(), exponentDifference + small.getSize())),
            bigSize = (int) Math.min(size, big.getSize()),
            smallSize = (int) Math.max(0, Math.min(size - shift, small.getSize()));
        if (shift > size)
        {
            return null;
        }

        long base = BASE[this.radix];
        long[] bigWords = big.words,
               smallWords = small.words,
               dst = new long[size + 1];                // One extra word for carry overflow
        long carry = 0;
        if (reallySubtract)
        {
            for (int i = size - 1; i >= 0; i--)
            {
                int j = i - shift;
                long word = (i < bigSize ? bigWords[i] : 0) - carry - (j >= 0 && j < smallSize ? smallWords[j] : 0);
                carry = (word < 0 ? 1 : 0);
                dst[i + 1] = word + (word < 0 ? base : 0);
            }
        }
        else
        {
            for (int i = size - 1; i >= 0; i--)
            {
                int j = i - shift;
                long word = (i < bigSize ? bigWords[i] : 0) + carry + (j >= 0 && j < smallSize ? smallWords[j] : 0);
                carry = (word >= base ? 1 : 0);
                dst[i + 1] = word - (word >= base ? base : 0);
            }
        }
        dst[0] = carry;

        int leadingZeros = 0;
        while (leadingZeros <= size && dst[leadingZeros] == 0)
        {
            leadingZeros++;
        }
        if (leadingZeros > size)
        {
            return null;
        }
        if (!reallySubtract && big.exponent == MAX_EXPONENT[this.radix] && leadingZeros == 0)
        {
            throw new OverflowException("Overflow", "overflow");
        }
        long exponent = big.exponent + 1 - leadingZeros;
        if (exponent < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            return (CompactApfloatImpl) zero();
        }

        int initialDigits = getDigits(dst[leadingZeros]);
        if (precision != Apfloat.INFINITE)
        {
            // If scale of number changes, the number of significant digits changes accordingly
            long scaleChange = (1 - leadingZeros) * (long) BASE_DIGITS[this.radix] + initialDigits - big.getInitialDigits();
            if (-scaleChange >= precision)
            {
                // All significant digits were lost anyway, due to trailing garbage digits
                return (CompactApfloatImpl) zero();
            }
            precision += scaleChange;
            precision = (precision <= 0 ? Apfloat.INFINITE : precision);    // Detect overflow
        }
        CompactApfloatImpl result = create(sign, precision, exponent, dst, leadingZeros, size + 1, this.radix);
        result.initialDigits = initialDigits;
        return result;
    }

    private CompactApfloatImpl compactMultiply(CompactApfloatImpl that, int sign, long exponent)
    {
        ApfloatContext.checkInterrupted();

        long precision = Math.min(this.precision, that.precision),
             basePrecision = getBasePrecision(precision, 0);            // Round up
        int thisSize = (int) Math.min(getSize(), basePrecision),
            thatSize = (int) Math.min(that.getSize(), basePrecision);
        long[] product = multiply(this.words, thisSize, that.words, thatSize, BASE[this.radix]);

        // Check if carry occurred up to and including most significant word
        int leadingZeros = (product[0] == 0 ? 1 : 0);
        exponent -= leadingZeros;
        if (exponent < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            return (CompactApfloatImpl) zero();
        }
        int initialDigits = getDigits(product[leadingZeros]);
        int size = (int) Math.min(Util.ifFinite(basePrecision, basePrecision + 1), getSize() + that.getSize()) - leadingZeros;
        size = (int) Math.min(Math.min(size, product.length - leadingZeros), getBasePrecision(precision, initialDigits));
        CompactApfloatImpl result = create(sign, precision, exponent, product, leadingZeros, leadingZeros + size, this.radix);
        result.initialDigits = initialDigits;
        return result;
    }

    /**
     * All words of the product of two numbers, the first one may be zero. The products of a column are
     * added with 128 bits, so that there is only one division by the base for each word of the result.
     */
    private static long[] multiply(long[] x, int xSize, long[] y, int ySize, long base)
    {
        // At most 32 products of words below 10^17: the sum is below 2^119 and the carry below 2^62
        assert (Math.min(xSize, ySize) <= MAX_COMPACT_SIZE);

        double inverseBase = 1.0 / base;
        long[] product = new long[xSize + ySize];
        boolean isSquare = (x == y && xSize == ySize);
        long carry = 0;
        for (int column = xSize + ySize - 2; column >= 0; column--)
        {
            long high = 0,
                 low = 0;
            int first = Math.max(0, column - ySize + 1),
                last = Math.min(xSize - 1, column);
            if (isSquare)
            {
                for (int i = first, j = column - first; i < j; i++, j--)
                {
                    long a = x[i],
                         b = x[j],
                         word = a * b;
                    low += word;
                    high += Math.multiplyHigh(a, b) + (Long.compareUnsigned(low, word) < 0 ? 1 : 0);
                }
                high = (high << 1) | (low >>> 63);
                low <<= 1;
                if ((column & 1) == 0)
                {
                    long a = x[column >> 1],
                         word = a * a;
                    low += word;
                    high += Math.multiplyHigh(a, a) + (Long.compareUnsigned(low, word) < 0 ? 1 : 0);
                }
            }
            else
            {
                for (int i = first; i <= last; i++)
                {
                    long a = x[i],
                         b = y[column - i],
                         word = a * b;
                    low += word;
                    high += Math.multiplyHigh(a, b) + (Long.compareUnsigned(low, word) < 0 ? 1 : 0);
                }
            }
            low += carry;
            high += (Long.compareUnsigned(low, carry) < 0 ? 1 : 0);

            // The quotient by the base: the second estimate removes the rounding errors of the first one
            long quotient = (long) (toDouble(high, low) * inverseBase),
                 quotientLow = quotient * base,
                 borrow = (Long.compareUnsigned(low, quotientLow) < 0 ? 1 : 0);
            high -= Math.multiplyHigh(quotient, base) + borrow;
            low -= quotientLow;
            long correction = (long) (toDouble(high, low) * inverseBase);
            quotient += correction;
            long word = low - correction * base;
            // The estimate of a remainder next to the base can be one too small
            while (word < 0)
            {
                word += base;
                quotient--;
            }
            while (word >= base)
            {
                word -= base;
                quotient++;
            }
            assert (word >= 0 && word < base);
            product[column + 1] = word;
            carry = quotient;
        }
        product[0] = carry;
        return product;
    }

    /** The signed 128 bit number <code>high*2^64+low</code>. */
    private static double toDouble(long high, long low)
    {
        // The unsigned lower word is split, its conversion would need a branch
        return high * 0x1p64 + (low >>> 1) * 2.0;
    }

    /** The quotient by a number of one word, or <code>null</code> if it is longer than a compact number. */
    private CompactApfloatImpl compactDivideShort(CompactApfloatImpl that, int sign, long exponent)
    {
        ApfloatContext.checkInterrupted();

        long precision = Math.min(this.precision, that.precision),
             basePrecision = getBasePrecision(),
             divisor = that.getMostSignificantWord(),
             base = BASE[this.radix];
        int thisSize = (int) getSize();
        if (divisor == 1)
        {
            return create(sign, precision, exponent, this.words, 0, thisSize, this.radix);
        }

        // Check that the factorization of the divisor consists entirely of factors of the base
        long rest = divisor;
        for (long factor : RADIX_FACTORS[this.radix])
        {
            while (rest % factor == 0)
            {
                rest /= factor;
            }
        }
        long size;
        if (rest != 1)
        {
            // Infinite nonzero sequence
            if (basePrecision == Apfloat.INFINITE)
            {
                throw new InfiniteExpansionException("Cannot perform inexact division to infinite precision", "divide.infinitePrecision");
            }
            size = basePrecision;
        }
        else
        {
            long sequenceSize = 0;
            for (long carry = 1; carry != 0; sequenceSize++)
            {
                carry = carry * base - quotient(carry, 0, base, divisor, 1.0 / divisor) * divisor;
            }
            size = Math.min(basePrecision, thisSize + sequenceSize);
        }
        // One extra word for result in case the initial word becomes zero; to avoid loss of precision
        size++;
        if (size > 2 * MAX_COMPACT_SIZE)
        {
            return null;
        }

        double inverseDivisor = 1.0 / divisor;
        long[] dst = new long[(int) size];
        long carry = 0;
        for (int i = 0; i < dst.length; i++)
        {
            long a = (i < thisSize ? this.words[i] : 0),
                 result = quotient(carry, a, base, divisor, inverseDivisor);
            carry = carry * base + a - result * divisor;
            dst[i] = result;
        }

        // Check if initial word of result is zero
        int leadingZeros = (getMostSignificantWord() < divisor ? 1 : 0);
        exponent -= leadingZeros;
        if (exponent < -MAX_EXPONENT[this.radix])
        {
            // Underflow
            return (CompactApfloatImpl) zero();
        }
        return create(sign, precision, exponent, dst, leadingZeros, dst.length, this.radix);
    }

    /** The quotient <code>(carry*base+a)/divisor</code> for <code>carry &lt; divisor</code>. */
    private static long quotient(long carry, long a, long base, long divisor, double inverseDivisor)
    {
        long value = carry * base + a,      // Modulo 2^64
             result = (long) (((double) carry * (double) base + (double) a) * inverseDivisor),
             remainder = value - result * divisor;
        int estimate = (int) ((double) remainder * inverseDivisor);
        result += estimate;
        remainder -= estimate * divisor;
        while (remainder >= divisor)
        {
            remainder -= divisor;
            result++;
        }
        while (remainder < 0)
        {
            remainder += divisor;
            result--;
        }
        return result;
    }

    /** The fractional part of a number which is larger than 1 and has digits behind the radix point. */
    private ApfloatImpl compactFrac()
    {
        int size = (int) getSize(),
            start = (int) this.exponent;
        while (start < size && this.words[start] == 0)
        {
            start++;
        }
        if (start >= size)
        {
            // All significant digits were lost, only trailing garbage digits
            return zero();
        }
        long precision = this.precision;
        if (precision != Apfloat.INFINITE)
        {
            // Precision is reduced as the integer part is omitted, plus any leading zeros
            precision += getDigits(this.words[start]) - getInitialDigits() - start * (long) BASE_DIGITS[this.radix];
            if (precision <= 0)
            {
                return zero();
            }
        }
        return new CompactApfloatImpl(this.sign, precision, this.exponent - start, Arrays.copyOfRange(this.words, start, this.words.length), this.radix);
    }

    private static final DataStorage.Iterator ZERO_ITERATOR =
    new DataStorage.Iterator()
    {
        @Override public long getLong() { return 0; }
        @Override public void next() { }
        private static final long serialVersionUID = 1L;
    };

    private static final long serialVersionUID = -2151344673641680085L;

    private static final int UNDEFINED = 0x80000000;
    private static final int MAX_LONG_SIZE = 4;
    private static final int MAX_DOUBLE_SIZE = 4;

    /** The product of two numbers of this size takes about as long as the library's fastest algorithm. */
    private static final int MAX_COMPACT_SIZE = 32;

    private int sign;
    private long precision;
    private long exponent;
    // The mantissa of a small number, else null
    private long[] words;
    // The mantissa of a large number. Of a small number it is created when one of the library's algorithms needs it
    private DataStorage dataStorage;
    private int radix;
    private int hashCode;
    private int initialDigits = UNDEFINED;
    private int isOne = UNDEFINED;
    // Without an initial value there is no memory barrier in the constructor: the number of zeros plus one, or 0 if it is unknown
    private volatile long leastZeros;
    private volatile long size;
}
