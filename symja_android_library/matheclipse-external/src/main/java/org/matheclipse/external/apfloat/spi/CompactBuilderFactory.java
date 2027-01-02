package org.matheclipse.external.apfloat.spi;

import java.io.IOException;
import java.io.PushbackReader;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.internal.LongBuilderFactory;
import org.apfloat.spi.ApfloatBuilder;
import org.apfloat.spi.ApfloatImpl;

/**
 * apfloat's factory for numbers in the element type <code>long</code>, with
 * {@link CompactApfloatImpl} as the implementation of the numbers. The digits of all results are the
 * ones of the library; numbers of up to about 500 digits are calculated several times faster.
 *
 * <p>
 * All numbers of a JVM must come from the same factory. Therefore it is set in the resource
 * <code>apfloat.properties</code>, which the library reads before it creates its first number.
 */
public class CompactBuilderFactory extends LongBuilderFactory {

  private static final ApfloatBuilder APFLOAT_BUILDER = new CompactApfloatBuilder();

  @Override
  public ApfloatBuilder getApfloatBuilder() {
    return APFLOAT_BUILDER;
  }

  private static final class CompactApfloatBuilder implements ApfloatBuilder {
    @Override
    public ApfloatImpl createApfloat(String value, long precision, int radix, boolean isInteger)
        throws NumberFormatException, ApfloatRuntimeException {
      return new CompactApfloatImpl(value, precision, radix, isInteger);
    }

    @Override
    public ApfloatImpl createApfloat(long value, long precision, int radix)
        throws NumberFormatException, ApfloatRuntimeException {
      return new CompactApfloatImpl(value, precision, radix);
    }

    @Override
    public ApfloatImpl createApfloat(double value, long precision, int radix)
        throws NumberFormatException, ApfloatRuntimeException {
      return new CompactApfloatImpl(value, precision, radix);
    }

    @Override
    public ApfloatImpl createApfloat(PushbackReader in, long precision, int radix,
        boolean isInteger) throws IOException, NumberFormatException, ApfloatRuntimeException {
      return new CompactApfloatImpl(in, precision, radix, isInteger);
    }

    @Override
    public ApfloatImpl createApfloat(PushbackReader in, long precision, int radix,
        boolean isInteger, long initialSize)
        throws IOException, NumberFormatException, ApfloatRuntimeException {
      return new CompactApfloatImpl(in, precision, radix, isInteger, initialSize);
    }
  }
}
