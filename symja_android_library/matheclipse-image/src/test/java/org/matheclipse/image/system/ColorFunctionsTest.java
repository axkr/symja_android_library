package org.matheclipse.image.system;

import org.junit.jupiter.api.Test;

/** Colour conversion, separation, quantization and the alpha channel. */
public class ColorFunctionsTest extends AbstractTestCase {

  @Test
  public void colorizeImageUsesDarkRainbowByDefault() {
    check("ImageData(Colorize(Image({{0.0,0.25,0.5,0.75,1.0}},\"Real64\")),\"Byte\")",
        "{{{60,87,147},{71,115,83},{160,172,67},{216,159,80},{186,61,59}}}");
    check("ImageData(Colorize(Image({{0.0}})),\"Byte\")", "{{{60,87,147}}}");
    check("SameQ(Colorize(Image({{0.2,0.7}})),"
        + "Colorize(Image({{0.2,0.7}}),ColorFunction->\"DarkRainbow\"))", "True");
    check("Head(Colorize(Clip(Image({{-0.2,0.4,1.3}}),{0.0,1.0})))", "Image");
  }

  @Test
  public void colorNegateOnADirective() {
    check("ColorNegate(RGBColor(1.0,0.0,0.25))", "RGBColor(0.0,1.0,0.75)");
  }

  /** The opacity of a colour directive, 1 if it has none. */
  @Test
  public void alphaChannelOfAColor() {
    check("AlphaChannel(RGBColor(0.2,0.4,0.6,0.75))", "0.75");
    check("AlphaChannel(RGBColor(0.2,0.4,0.6))", "1.0");
    check("AlphaChannel(GrayLevel(0.7,0.125))", "0.125");
    check("AlphaChannel(Hue(0.6))", "1.0");
    check("AlphaChannel(CMYKColor(0.1,0.2,0.3,0.4,0.9))", "0.9");
    // a symbolic component is no colour
    check("AlphaChannel(RGBColor(a,0,0))", "AlphaChannel(RGBColor(a,0,0))");
  }

  /** A colour directive with the given opacity, its missing components filled in. */
  @Test
  public void setAlphaChannelOfAColor() {
    check("SetAlphaChannel(RGBColor(0.2,0.4,0.6),0.25)", "RGBColor(0.2,0.4,0.6,0.25)");
    check("SetAlphaChannel(RGBColor(0.2,0.4,0.6,0.25))", "RGBColor(0.2,0.4,0.6,1)");
    check("SetAlphaChannel(GrayLevel(0.7),3/4)", "GrayLevel(0.7,0.75)");
    check("SetAlphaChannel(GrayLevel(1/2),3/4)", "GrayLevel(1/2,3/4)");
    check("SetAlphaChannel(LABColor(0.5,0.1,0.2),0.3)", "LABColor(0.5,0.1,0.2,0.3)");
    check("SetAlphaChannel(Hue(0.6),0.5)", "Hue(0.6,1,1,0.5)");
    check("SetAlphaChannel(CMYKColor(0.1,0.2,0.3),0.5)", "CMYKColor(0.1,0.2,0.3,0,0.5)");
    check("SetAlphaChannel(RGBColor(0.2,0.4,0.6),t)", "SetAlphaChannel(RGBColor(0.2,0.4,0.6),t)");
  }

  @Test
  public void colorNegateOnAnImage() {
    check("ImageData(ColorNegate(Image({{0.0,1.0}})),\"Byte\")", "{{255,0}}");
  }

  /** Negating a colour leaves its transparency alone. */
  @Test
  public void colorNegateKeepsAlpha() {
    check("ImageData(ColorNegate(Image({{{1.0,0.0,0.0,0.5}}})),\"Byte\")", //
        "{{{0,255,255,128}}}");
  }

  @Test
  public void colorConvertBetweenDirectives() {
    check("ColorConvert(RGBColor(1.0,0.0,0.0),\"HSB\")", "Hue(0.0,1.0,1.0)");
    check("ColorConvert(RGBColor(1.0,0.0,0.0),\"Grayscale\")", "GrayLevel(0.299)");
    check("ColorConvert(GrayLevel(0.5),\"RGB\")", "RGBColor(0.5,0.5,0.5)");
    check("ColorConvert(CMYKColor(0.0,1.0,1.0,0.0),\"RGB\")", "RGBColor(1.0,0.0,0.0)");
    // three channels have no black; the channels convert without float noise
    check("ColorConvert(CMYKColor(0, 0.5, 0.25), \"RGB\")", "RGBColor(1.0,0.5,0.75)");
    check("ColorConvert(CMYKColor(0.2, 0.4, 0.6, 0), \"RGB\")", "RGBColor(0.8,0.6,0.4)");
    check("{ColorQ(CMYKColor(0.1, 0.2, 0.3)), ColorQ(CMYKColor(0.1, 0.2))}", "{True,False}");
  }

  /**
   * A space may be named by its directive, a list of colours converts colour by colour, and the
   * grey level and XYZ coordinates are computed in machine doubles.
   */
  @Test
  public void testColorConvertSpaces() {
    check("InputForm({ColorConvert({Cyan, Magenta}, \"GrayLevel\"), "
        + "ColorConvert(RGBColor(0.5, 0.25, 1), \"Grayscale\")})", //
        "{{GrayLevel(0.701`),GrayLevel(0.413`)},GrayLevel(0.41025`)}");
    check("InputForm(ColorConvert(RGBColor(0, 0, 1), \"XYZColor\"))", //
        "XYZColor(0.14308124062061284`,0.06061821623521407`,0.7141585835116004`)");
    // the three primaries add up to the white point
    check("Chop(Total(List @@@ ColorConvert({Red, Green, Blue}, \"XYZ\")) - "
        + "List @@ ColorConvert(White, \"XYZColor\"), 10^-15)", //
        "{0,0,0}");
    check("ColorConvert({GrayLevel(0.25), RGBColor(0.5, 0.25, 0.125, 0.5)}, \"RGBColor\")", //
        "{RGBColor(0.25,0.25,0.25),RGBColor(0.5,0.25,0.125,0.5)}");
    check("ImageColorSpace(ColorConvert(Image({{0.25, 0.5}}), \"RGBColor\"))", //
        "RGB");
  }

  /**
   * LABColor and XYZColor convert from and into RGB relative to the D50 white point; an RGB
   * colour is clipped to 0 ... 1, an XYZ or LAB one is not.
   */
  @Test
  public void testColorConvertLabXyz() {
    check("InputForm({ColorConvert(LABColor(0.4, 0.15, 0.1), \"RGB\"), "
        + "ColorConvert(RGBColor(0.8, 0.1, 0.4), \"LAB\")})", //
        "{RGBColor(0.4761882949861423`,0.3328868533629956`,0.30860589692215257`),"
            + "LABColor(0.45576105050914817`,0.680980305395355`,0.05803799791808162`)}");
    check("InputForm({ColorConvert(XYZColor(0.5, 0.1, 0.6), \"RGB\"), "
        + "ColorConvert(LABColor(0.7, 0.05, -0.2), \"XYZColor\")})", //
        "{RGBColor(0.9999999999999999`,0.0`,0.9339329350141812`),"
            + "XYZColor(0.4090253516389234`,0.40749415720201737`,0.4915056774995108`)}");
    check("Chop(List @@ ColorConvert(ColorConvert(LABColor(0.45, -0.2, 0.3), \"XYZ\"), "
        + "\"LABColor\") - {0.45, -0.2, 0.3}, 10^-15)", //
        "{0,0,0}");
    check("InputForm(ColorConvert(LABColor(0.4, 0.15, 0.1, 0.25), \"RGB\"))", //
        "RGBColor(0.4761882949861423`,0.3328868533629956`,0.30860589692215257`,0.25`)");
  }

  /**
   * Hue, saturation and brightness are computed from the channels in machine doubles, not from
   * bytes, so the round trip through HSB keeps the colour. LUVColor is relative to the same D50
   * white point as LABColor.
   */
  @Test
  public void testColorConvertHsbLuv() {
    check("InputForm({ColorConvert(RGBColor(0.3,0.6,0.9),\"HSB\"), "
        + "ColorConvert(Hue(0.6,0.5,0.8),\"RGB\")})", //
        "{Hue(0.5833333333333334`,0.6666666666666667`,0.9`),"
            + "RGBColor(0.4`,0.5600000000000002`,0.8`)}");
    check("InputForm(ColorConvert(RGBColor(0.3,0.6,0.9,0.5),\"HSB\"))", //
        "Hue(0.5833333333333334`,0.6666666666666667`,0.9`,0.5`)");
    check("Chop(List @@ ColorConvert(ColorConvert(RGBColor(0.15,0.85,0.4),\"HSB\"),\"RGB\") "
        + "- {0.15,0.85,0.4}, 10^-15)", //
        "{0,0,0}");
    check("InputForm({ColorConvert(RGBColor(0.3,0.6,0.9),\"LUV\"), ColorConvert(White,\"LUV\")})", //
        "{LUVColor(0.6099230306671278`,-0.34133627493091345`,-0.6279725268131134`),"
            + "LUVColor(1.0`,0.0`,0.0`)}");
    check("Chop(List @@ ColorConvert(ColorConvert(RGBColor(0.3,0.6,0.9),\"LUVColor\"),\"RGB\") "
        + "- {0.3,0.6,0.9}, 10^-14)", //
        "{0,0,0}");
  }

  @Test
  public void colorConvertOfAnImage() {
    check("ImageChannels(ColorConvert(Image({{{1.0,0.0,0.0}}}),\"Grayscale\"))", "1");
    check("ImageData(ColorConvert(Image({{0.5}}),\"RGB\"),\"Byte\")", "{{{128,128,128}}}");
  }

  /**
   * An image is in one of the spaces Grayscale, RGB, HSB and CMYK, so only these are accepted. See
   * the class comment of <code>ColorFunctions</code>.
   */
  @Test
  public void anImageCannotBeConvertedIntoASpaceItCannotStore() {
    check("ImageColorSpace(ColorConvert(Image({{{1.0,0.5,0.25}}}),\"HSB\"))", //
        "HSB");
    check("ColorConvert(Image({{{1.0,0.5,0.25}}}),\"LAB\")", //
        "ColorConvert(Image(Dimensions: 1,1 Transparency: 1),LAB)");
  }

  @Test
  public void colorSeparateGivesOnePlanePerChannel() {
    check("Length(ColorSeparate(Image({{{1.0,0.5,0.0}}})))", "3");
    check("ImageData(ColorSeparate(Image({{{1.0,0.5,0.0}}}),\"R\"),\"Byte\")", "{{255}}");
    check("ImageData(ColorSeparate(Image({{{1.0,0.5,0.0}}}),\"B\"),\"Byte\")", "{{0}}");
  }

  /** Planes have no colour space of their own, so these conversions are well defined. */
  @Test
  public void colorSeparateReachesTheOtherSpacesOnePlaneAtATime() {
    check("Length(ColorSeparate(Image({{{1.0,0.5,0.25}}}),\"HSB\"))", "3");
    check("Length(ColorSeparate(Image({{{1.0,0.5,0.25}}}),\"CMYK\"))", "4");
    check("ColorSeparate(Image({{{1.0,0.5,0.0}}}),\"LAB\")", //
        "ColorSeparate(Image(Dimensions: 1,1 Transparency: 1),LAB)");
  }

  @Test
  public void colorCombineIsTheInverseOfColorSeparate() {
    check("ImageData(ColorCombine(ColorSeparate(Image({{{1.0,0.5,0.25}}})),\"RGB\"),\"Byte\")", //
        "{{{255,128,64}}}");
    check("ImageData(ColorCombine(ColorSeparate(Image({{{1.0,0.5,0.25}}}),\"CMYK\"),\"CMYK\"),"
        + "\"Byte\")", //
        "{{{255,128,64}}}");
    // the hue plane loses a little to the 8 bit storage on the way round
    check("ImageData(ColorCombine(ColorSeparate(Image({{{1.0,0.5,0.25}}}),\"HSB\"),\"HSB\"),"
        + "\"Byte\")", //
        "{{{255,128,64}}}");
  }

  @Test
  public void colorCombineBuildsAnImageFromPlanes() {
    check("ImageData(ColorCombine({Image({{1.0}}),Image({{0.5}}),Image({{0.0}})}),\"Byte\")", //
        "{{{255,128,0}}}");
  }

  /** Median cut collapses each cluster of colours onto its mean. */
  @Test
  public void colorQuantizeReducesThePalette() {
    check("ImageData(ColorQuantize(Image({{{1.0,0.0,0.0},{0.9,0.0,0.0},{0.0,0.0,1.0},"
        + "{0.0,0.0,0.9}}}),2),\"Byte\")", //
        "{{{243,0,0},{243,0,0},{0,0,243},{0,0,243}}}");
  }

  @Test
  public void colorReplaceSwapsOneColorForAnother() {
    check("ImageData(ColorReplace(Image({{{1.0,0.0,0.0},{0.0,0.0,1.0}}}),"
        + "RGBColor(1.0,0.0,0.0)->RGBColor(0.0,1.0,0.0)),\"Byte\")", //
        "{{{0,255,0},{0,0,255}}}");
    // the tolerance is a colour distance: 0.15 reaches a near red, 0.01 doesn't
    check("ImageData(ColorReplace(Image({{{0.9,0.05,0.05},{0.0,0.0,1.0}}}),"
        + "RGBColor(1.0,0.0,0.0)->RGBColor(0.0,1.0,0.0),0.15),\"Byte\")", //
        "{{{0,255,0},{0,0,255}}}");
    check("ImageData(ColorReplace(Image({{{0.9,0.05,0.05},{0.0,0.0,1.0}}}),"
        + "RGBColor(1.0,0.0,0.0)->RGBColor(0.0,1.0,0.0),0.01),\"Byte\")", //
        "{{{230,13,13},{0,0,255}}}");
  }

  /**
   * The distance in L*a*b* relative to D50, where black and white are 1.0 apart; CIE76 is the
   * Euclidean distance.
   */
  @Test
  public void colorDistanceIsTheCie76Difference() {
    check("ColorDistance(RGBColor(0.0,0.0,0.0),RGBColor(1.0,1.0,1.0))", "1.0");
    check("ColorDistance(RGBColor(1.0,0.0,0.0),RGBColor(1.0,0.0,0.0))", "0.0");
    check("ColorDistance(GrayLevel(0.25),GrayLevel(0.75))", "0.504485");
    // a list of colours threads, a bare number is no colour
    check("ColorDistance({RGBColor(0.0,0.0,0.0),RGBColor(1.0,1.0,1.0)},RGBColor(0.0,0.0,0.0))",
        "{0.0,1.0}");
    check("ColorDistance(RGBColor(1.0,1.0,1.0),{RGBColor(1.0,1.0,1.0),RGBColor(0.0,0.0,0.0)})",
        "{0.0,1.0}");
    check("ColorDistance(3,RGBColor(1.0,0.0,0.0))", "ColorDistance(3,RGBColor(1.0,0.0,0.0))");
  }

  /** The distance functions CIE76, CIE94 and CIE2000. */
  @Test
  public void colorDistanceFunctions() {
    check("ColorDistance(RGBColor(0.1,0.5,0.3),RGBColor(0.6,0.2,0.4),DistanceFunction->\"CIE76\")",
        "0.895173");
    check("ColorDistance(RGBColor(0.1,0.5,0.3),RGBColor(0.6,0.2,0.4),DistanceFunction->\"CIE94\")",
        "0.546619");
    check(
        "ColorDistance(RGBColor(0.1,0.5,0.3),RGBColor(0.6,0.2,0.4),DistanceFunction->\"CIE2000\")",
        "0.645211");
    // pixels are measured like colours
    check("ImageData(ColorDistance(Image({{{0.6,0.2,0.4}}}),RGBColor(0.1,0.5,0.3),"
        + "DistanceFunction->\"CIE2000\"))", "{{0.647059}}");
    // a distance function which is not known
    check("ColorDistance(RGBColor(0.1,0.5,0.3),RGBColor(0.6,0.2,0.4),DistanceFunction->\"X\")",
        "ColorDistance(RGBColor(0.1,0.5,0.3),RGBColor(0.6,0.2,0.4),DistanceFunction->X)");
  }

  /** Against an image it gives a greyscale picture of the distance, scaled into 0...1. */
  @Test
  public void colorDistanceAgainstAnImage() {
    check("ImageData(ColorDistance(Image({{{1.0,1.0,1.0}}}),RGBColor(0.0,0.0,0.0)))", "{{1.0}}");
  }

  @Test
  public void alphaChannelIsAGreyscalePlane() {
    check("ImageData(AlphaChannel(Image({{{1.0,0.0,0.0,0.5}}}, ColorSpace -> \"RGB\")),\"Byte\")", //
        "{{128}}");
    // four channels without a colour space have no alpha channel
    check("ImageData(AlphaChannel(Image({{{1.0,0.0,0.0,0.5}}})),\"Byte\")", "{{255}}");
  }

  /** An image without transparency is fully opaque, not an error. */
  @Test
  public void alphaChannelOfAnOpaqueImageIsWhite() {
    check("ImageData(AlphaChannel(Image({{0.5}})),\"Byte\")", "{{255}}");
  }

  @Test
  public void setAlphaChannelTakesANumberOrAPlane() {
    check("ImageChannels(SetAlphaChannel(Image({{0.5}}),0.25))", "2");
    check("ImageData(SetAlphaChannel(Image({{0.5}}),0.25),\"Byte\")", "{{{128,64}}}");
    check("ImageData(SetAlphaChannel(Image({{0.0,1.0}}),Image({{1.0,0.0}})),\"Byte\")", //
        "{{{0,255},{255,0}}}");
  }

  /** Removing transparency drops the channel, or composes onto a background which is given. */
  @Test
  public void removeAlphaChannelComposesOntoABackground() {
    check("ImageData(RemoveAlphaChannel(Image({{{0.0,0.0,0.0,0.5}}}, ColorSpace -> \"RGB\")),\"Byte\")", //
        "{{{0,0,0}}}");
    check("ImageData(RemoveAlphaChannel(Image({{{0.0,0.0,0.0,0.5}}}, ColorSpace -> \"RGB\"),White),\"Byte\")", //
        "{{{128,128,128}}}");
    check("ImageData(RemoveAlphaChannel(Image({{{0.0,0.0,0.0,0.5}}}, ColorSpace -> \"RGB\"),Black),\"Byte\")", //
        "{{{0,0,0}}}");
  }

  @Test
  public void removingAlphaFromAnOpaqueImageChangesNothing() {
    check("ImageChannels(RemoveAlphaChannel(Image({{{1.0,0.0,0.0}}})))", "3");
  }

  /** An HSB or CMYK image keeps its samples in that space, and ColorConvert decodes them again. */
  @Test
  public void colorConvertKeepsTheSamplesOfAnHsbOrCmykImage() {
    check("ImageData(ColorConvert(Image({{{0.25,0.5,0.75}}}),\"HSB\"))", //
        "{{{0.583333,0.666667,0.75}}}");
    check("ImageData(ColorConvert(ColorConvert(Image({{{0.25,0.5,0.75}}}),\"HSB\"),\"RGB\"))", //
        "{{{0.25,0.5,0.75}}}");
    check("With({c=ColorConvert(Image({{{0.25,0.5,0.75}}}),\"CMYK\")},"
        + "{ImageColorSpace(c),ImageChannels(c)})", //
        "{CMYK,4}");
    check("ImageData(ColorConvert(ColorConvert(Image({{{0.25,0.5,0.75}}}),\"CMYK\"),\"RGB\"))", //
        "{{{0.25,0.5,0.75}}}");
    check("ImageData(ColorConvert(ColorConvert(Image({{{0.25,0.5,0.75}}}),\"HSB\"),"
        + "\"Grayscale\"))==ImageData(ColorConvert(Image({{{0.25,0.5,0.75}}}),\"Grayscale\"))", //
        "True");
    // an alpha channel has no place in HSB or CMYK samples
    check("ColorConvert(Image({{{0.25,0.5,0.75,0.5}}}, ColorSpace -> \"RGB\"),\"HSB\")", //
        "ColorConvert(Image(Dimensions: 1,1 Transparency: 3),HSB)");
  }

  /** ImageApply works on the samples of the colour space of the image and stays in it. */
  @Test
  public void imageApplyStaysInTheColourSpaceOfTheImage() {
    check("ImageColorSpace(ImageApply(#&,ColorConvert(Image({{{0.25,0.5,0.75}}}),\"HSB\")))", //
        "HSB");
    check("ImageData(ColorConvert(ImageApply({#[[1]],#[[2]]/2,#[[3]]}&,"
        + "ColorConvert(Image({{{0.25,0.5,0.75}}}),\"HSB\")),\"RGB\"))", //
        "{{{0.5,0.625,0.75}}}");
    // all four CMYK channels are handed to the function
    check("ImageColorSpace(ImageApply(Reverse,ColorConvert(Image({{{0.25,0.5,0.75}}}),\"CMYK\")))", //
        "CMYK");
  }

  /** An HSB image is shown, and exported, as the RGB picture its samples denote. */
  @Test
  public void anHsbImageIsShownInRgb() {
    check("With({i=Image({{{0.0,0.0,1.0},{0.0,1.0,0.0}},{{1.0,1.0,0.0},{0.5,0.5,0.5}}})},"
        + "ExportString(ColorConvert(i,\"HSB\"),\"SVG\")===ExportString(i,\"SVG\"))", //
        "True");
    check("StringContainsQ(ExportString(Image({{0.0,1.0}}),\"SVG\"),"
        + "\"<image width=\\\"2\\\" height=\\\"1\\\"\")", //
        "True");
  }

  /** The colour function colours the intensities of a greyscale image through a table of bytes. */
  @Test
  public void colorizeOfAGreyscaleImage() {
    check("c = Colorize(Image({{0.0, 0.25, 1.0}}), ColorFunction -> (RGBColor(#, 1 - #, 0) &)); "
        + "{ImageData(c), ImageChannels(c), ImageType(c), ImageDimensions(c)}", //
        "{{{{0.0,1.0,0.0},{0.25098,0.74902,0.0},{1.0,0.0,0.0}}},3,Byte,{3,1}}");
  }

  @Test
  public void colorReplaceOfANonImage() {
    check("ColorReplace({1, 2, 3}, Red -> Blue)", //
        "ColorReplace({1,2,3},RGBColor(1,0,0)->RGBColor(0,0,1))");
  }

  /** The table runs up to the largest sample in use, and without scaling up to 1023. */
  @Test
  public void colorizeScalesByTheLargestSample() {
    check("ImageData(Colorize(Image({{0.125, 0.75}}), ColorFunction -> (RGBColor(#, 0, 1 - #) &)), "
        + "\"Byte\")", //
        "{{{42,0,213},{255,0,0}}}");
    check("ImageData(Colorize(Image({{0.125, 0.75}}), ColorFunction -> (RGBColor(#, #, #) &), "
        + "ColorFunctionScaling -> False), \"Byte\")", //
        "{{{32,32,32},{192,192,192}}}");
  }

  /** An integer image indexes the table by its integers, a colour image goes to grey first. */
  @Test
  public void colorizeOfIntegerAndColourImages() {
    check("ImageData(Colorize(Image({{0, 100, 200}}, \"Byte\"), ColorFunction -> (GrayLevel(#) &)), "
        + "\"Byte\")", //
        "{{{0,0,0},{127,127,127},{255,255,255}}}");
    check("ImageData(Colorize(Image({{{1., 0., 0.}, {0., 1., 0.}}}), "
        + "ColorFunction -> (GrayLevel(#) &)), \"Byte\")", //
        "{{{130,130,130},{255,255,255}}}");
  }

  /** A gradient by its name; the function is tried on 0, 1/2 and 1 twice before the table. */
  @Test
  public void colorizeThroughAGradient() {
    check("ImageData(Colorize(Image({{0.25, 0.75}}), ColorFunction -> \"ThermometerColors\"), "
        + "\"Byte\")", //
        "{{{171,208,239},{136,21,42}}}");
    check("calls = {}; Colorize(Image({{0.5, 1.}}), "
        + "ColorFunction -> ((AppendTo(calls, #); GrayLevel(#)) &)); {Length(calls), Take(calls, 7)}", //
        "{1030,{0.0,0.5,1.0,0.0,0.5,1.0,0.0}}");
  }

  @Test
  public void colorSeparateConvertsToTheSpace() {
    check("{ImageData /@ ColorSeparate(Image({{{0.25, 0.5, 1.}}}), \"HSB\"), "
        + "ImageData /@ ColorSeparate(Image({{{0.25, 0.5, 1.}}}), \"CMYK\"), "
        + "ImageData /@ ColorSeparate(Image({{{0.25, 0.5, 1.}}}), \"Grayscale\"), "
        + "ImageType(First(ColorSeparate(Image({{{0, 128, 255}}}, \"Byte\"))))}", //
        "{{\n{{0.611111}},\n{{0.75}},\n{{1.0}}},{\n{{0.75}},\n{{0.5}},\n{{0.0}},\n{{0.0}}},{\n"
            + "{{0.48225}}},Byte}");
  }

  /** One channel more than the colour space needs is the alpha channel. */
  @Test
  public void colorCombineTakesAnAlphaChannel() {
    check("c = ColorCombine({Image({{0.25}}), Image({{0.75}})}, \"Grayscale\"); "
        + "{ImageChannels(c), ImageColorSpace(c), ImageData(c), ImageData(AlphaChannel(c))}", //
        "{2,Grayscale,{{{0.25,0.75}}},\n{{0.75}}}");
    check("i = Image({{0.25}}); c = ColorCombine({i, i, i, i}, \"RGB\"); "
        + "{ImageChannels(c), ImageColorSpace(c), ImageData(AlphaChannel(c))}", //
        "{4,RGB,\n{{0.25}}}");
    check("ImageChannels(ColorCombine({Image({{{1., 0.5, 0.25}}}), Image({{0.5}})}, \"RGB\"))", //
        "4");
    check("Head(ColorCombine({Image({{0.5}}), Image({{0.5}})}, \"RGB\"))", //
        "ColorCombine");
    check("ImageType(ColorCombine({Image({{1}}, \"Byte\"), Image({{0.5}})}))", //
        "Real32");
  }

  /** The samples stay as they are; two channels without a colour space have no alpha channel. */
  @Test
  public void alphaFunctionsOnTheSamples() {
    check("s = SetAlphaChannel(Image({{{0.25, 0.5, 0.75}}}), 0.25); "
        + "{ImageChannels(s), ImageColorSpace(s), ImageData(s), ImageData(RemoveAlphaChannel(s)), "
        + "ImageData(RemoveAlphaChannel(s, Black)), ImageData(AlphaChannel(s))}", //
        "{4,RGB,{{{0.25,0.5,0.75,0.25}}},{{{0.25,0.5,0.75}}},{{{0.0625,0.125,0.1875}}},\n{{0.25}}}");
    check("i = Image({{{0.5, 0.25}}}, ColorSpace -> \"Grayscale\"); "
        + "{ImageColorSpace(i), ImageData(AlphaChannel(i)), ImageData(RemoveAlphaChannel(i, White))}", //
        "{Grayscale,\n{{0.25}},\n{{0.875}}}");
    check("i = Image({{{0.5, 0.25}}}); "
        + "{ImageData(AlphaChannel(i)), ImageData(RemoveAlphaChannel(i))}", //
        "{\n{{1.0}},{{{0.5,0.25}}}}");
  }

  /** An alpha image of another size sits in the centre, cut off or with zeros around it. */
  @Test
  public void setAlphaChannelCentresTheAlphaImage() {
    check("ImageData(AlphaChannel(SetAlphaChannel(Image(ConstantArray(0.5, {2, 5})), "
        + "Image({{1., 0.5, 0.25}}))))", //
        "{{0.0,0.0,0.0,0.0,0.0},\n {0.0,1.0,0.5,0.25,0.0}}");
    check("ImageData(AlphaChannel(SetAlphaChannel(Image({{0.5, 0.5}}), "
        + "Image({{0.25, 0.5, 0.75, 1.}}))))", //
        "{{0.5,0.75}}");
    check("ImageDimensions(SetAlphaChannel(Graphics(Circle()), Image(ConstantArray(1., {3, 4}))))", //
        "{4,3}");
  }
}
