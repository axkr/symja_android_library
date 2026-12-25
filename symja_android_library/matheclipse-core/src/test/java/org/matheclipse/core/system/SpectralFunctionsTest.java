package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Periodograms and the short-time Fourier transform. */
public class SpectralFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testPeriodogramArray() {
    check("PeriodogramArray({2,5,1,4})", //
        "{36.0,0.5,9.0,0.5}");
    // the squared magnitudes of the Fourier transform
    check("x={3,1,4,1,5,9};Chop(PeriodogramArray(x)-Abs(Fourier(x))^2)", //
        "{0,0,0,0,0,0}");
    // the average of the partitions
    check("PeriodogramArray({1,3,2,6,7},2)", //
        "{20.0,5.0}");
    // a window as a list of weights, as a function and both
    check("Chop(PeriodogramArray({2,5,1,4},4,4,{1,1,1,1})-PeriodogramArray({2,5,1,4}))", //
        "{0,0,0,0}");
    check("Chop(PeriodogramArray({2,5,1,4},4,4,HannWindow)"
        + "-PeriodogramArray({2,5,1,4},4,4,Table(HannWindow(x),{x,-1/2,1/2,1/3})))", //
        "{0,0,0,0}");
    check("PeriodogramArray({2,5,1,4},FourierParameters->{1,-1})", //
        "{144.0,2.0,36.0,2.0}");
    check("PeriodogramArray({{2,1},{1,4}})", //
        "{{16.0,1.0},{1.0,4.0}}");
    check("PeriodogramArray({a,b})", //
        "PeriodogramArray({a,b})");
    // data shorter than a partition are padded with zeros
    check("Chop(PeriodogramArray({1,2,3},7)-7/3*Abs(Fourier({1.0,2,3,0,0,0,0}))^2)", //
        "{0,0,0,0,0,0,0}");
  }

  @Test
  public void testShortTimeFourier() {
    // partitions of 4 elements at every third of their length
    check(
        "s=ShortTimeFourier(N(Range(8)));{s[\"PartitionSize\"],s[\"PartitionOffset\"],"
            + "Length(s[\"Data\"]),s[\"SampleRate\"],s[\"DataType\"]}", //
        "{4,1,8,1,List}");
    // twice the largest power of two up to the square root, at every third, rounded
    check(
        "s=ShortTimeFourier(N(Range(16)));{s[\"PartitionSize\"],s[\"PartitionOffset\"],"
            + "Length(s[\"Data\"])}", //
        "{8,3,6}");
    // the plain sums with the exponent -1, a partition repeats the last element of the data
    check(
        "s=ShortTimeFourier({3.,1,4,1,5},4,4);"
            + "Chop(s[\"Data\"]-{Fourier({3.,1,4,1},FourierParameters->{1,-1}),"
            + "Fourier({5.,5,5,5},FourierParameters->{1,-1})})", //
        "{{0,0,0,0},{0,0,0,0}}");
    check("{Length(ShortTimeFourier(Range(12),6)[\"Data\"]),"
        + "Length(First(ShortTimeFourier(Range(12),6)[\"Data\"]))}", //
        "{6,6}");
    check("ShortTimeFourier(Range(8),4,4,SampleRate->8)[\"SampleRate\"]", //
        "8.0");
    // an unknown property
    check("Head(Head(ShortTimeFourier(Range(8))[\"Times\"]))", //
        "ShortTimeFourierData");
    check("Head(ShortTimeFourier(Range(12),0))", //
        "ShortTimeFourier");
  }

  @Test
  public void testInverseShortTimeFourier() {
    // the last partition reaches beyond the data; overlapping partitions are added
    check("InverseShortTimeFourier(ShortTimeFourier({2.,7,1,8},2,1))", //
        "{2.0,14.0,2.0,16.0,8.0}");
    check("InverseShortTimeFourier(SpectrogramArray({2.,7,1,8,2},3,2),Automatic,2)", //
        "{2.0,7.0,2.0,8.0,4.0,2.0,2.0}");
    check("InverseShortTimeFourier(ShortTimeFourier({1.,2+I,3,4},2,2,FourierParameters->{0,1}))", //
        "{1.0,2.0+I*1.0,3.0,4.0}");
    // weighted with the window in both directions
    check("InverseShortTimeFourier(ShortTimeFourier({8.,8,16,8,24,8},4,2,HannWindow))", //
        "{0.0,6.0,12.0,6.0,18.0,6.0,6.0,0.0}");
    // relative to the signal 1 it is the data
    check("s(x_):=InverseShortTimeFourier(ShortTimeFourier(x,5,2,HammingWindow)[\"Data\"],"
        + "5,2,HammingWindow)[[;;16]];"
        + "Max(Abs(s(N(Range(16)))/s(Table(1.0,16))-Range(16)))<10^-12", //
        "True");
    // half of the transforms is half of the signal
    check("InverseShortTimeFourier(ShortTimeFourier({2.,4,6,8},2,2)[\"Data\"]/2,2,2)", //
        "{1.0,2.0,3.0,4.0}");
    // the length of the partitions is the one of the transforms
    check("Table(Head(f),{f,{InverseShortTimeFourier(ShortTimeFourier({1.,2,3,4},2,1),3),"
        + "InverseShortTimeFourier({{1.,2},{3}}),InverseShortTimeFourier({{1.,2}},2,0)}})", //
        "{InverseShortTimeFourier,InverseShortTimeFourier,InverseShortTimeFourier}");
  }

  @Test
  public void testInvalidOptions() {
    String data = "{1.,2,3,4}";
    check("Table(Head(ShortTimeFourier(" + data + ",2,1,o)),{o,{FourierParameters->7,"
        + "SampleRate->-5,Foo->1}})", //
        "{ShortTimeFourier,ShortTimeFourier,ShortTimeFourier}");
    check("ShortTimeFourier(" + data + ",2,1,SampleRate->Automatic)[\"SampleRate\"]", //
        "1");
    check("Head(PeriodogramArray(" + data + ",SampleRate->2))", //
        "PeriodogramArray");
    check("Table(Head(Periodogram(" + data + ",a,a,a,o)),{a,{Automatic}},"
        + "{o,{FourierParameters->{1,-1},SampleRate->2}})", //
        "{{Graphics,Graphics}}");
  }

  @Test
  public void testSpectralPlots() {
    check(
        "data=Table(Sin(n/5.),{n,200});"
            + "Table(Head(f(data)),{f,{Periodogram,Spectrogram,Cepstrogram}})", //
        "{Graphics,Graphics,Graphics}");
    check("Head(Spectrogram(Table(Sin(n/3.),{n,64}),16,8,HannWindow))", //
        "Graphics");
    check("Table(Head(f(Table(Sin(n/3.),{n,64}),16,8,Automatic)),{f,{Spectrogram,Cepstrogram}})", //
        "{Graphics,Graphics}");
    // a column for each partition; the ones of Cepstrogram end inside the data
    check("Table(Dimensions(Cases(f(N(Range(16))),Raster(m_,___):>m,Infinity)),"
        + "{f,{Spectrogram,Cepstrogram}})", //
        "{{1,5,6},{1,4,3}}");
    // with a given length; a partition longer than the data is no partition
    check("Table(Dimensions(Cases(f(N(Range(20)),9),Raster(m_,___):>m,Infinity)),"
        + "{f,{Spectrogram,Cepstrogram}})", //
        "{{1,5,7},{1,4,4}}");
    check("{Cepstrogram(N(Range(5)),8), Spectrogram(N(Range(5)),6), "
        + "Head(ShortTimeFourier(N(Range(5)),6))}", //
        "{Cepstrogram({1.0,2.0,3.0,4.0,5.0},8),Spectrogram({1.0,2.0,3.0,4.0,5.0},6),"
            + "ShortTimeFourier}");
    check("Head(Spectrogram({a,b,c}))", //
        "Spectrogram");
  }

  @Test
  public void testDefaultPartitionLength() {
    // the power of two next to twice the square root of the length
    check("Map(Last(Dimensions(SpectrogramArray(Range(1.0, #))))&, {3, 16, 100, 300, 1000, 1500})", //
        "{3,8,16,32,64,64}");
  }

  @Test
  public void testPeriodogramArrayPadding() {
    // a partition longer than the data is padded with zeros, the power is that of the data
    check("PeriodogramArray({1., 3, 4}, 4)", //
        "{21.33333,6.0,1.33333,6.0}");
    // the window has the length of the partition
    check("Chop(PeriodogramArray({1., 3, 4}, 4, 4, {1, 2, 1, 5}) - 4/3*Abs(Fourier({1., 6, 4, 0}))^2)", //
        "{0,0,0,0}");
  }
}
